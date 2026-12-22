require 'json'
require 'uri'

module DspaceLinking
  # Talks to the DSpace 7+ REST API with the shared service account.
  #
  # Session bootstrap (spec A1-2 BS-10): GET /api/security/csrf, then POST
  # /api/authn/login. Every answer that carries DSPACE-XSRF-TOKEN refreshes the token
  # (Token Refresh Behavior). A 401 triggers one fresh login and one retry; a second
  # 401 raises AuthError (ES-01).
  #
  # Split horizon: inside Docker, ArchivesSpace reaches DSpace at base_url
  # (http://dspace:8080/server) while DSpace writes public_server_url
  # (http://localhost:8080/server) into every link. Links are reduced to their /api/...
  # path and always requested through base_url.
  class DspaceClient
    attr_reader :config

    def initialize(config, transport: nil, logger: nil)
      @config = config
      @transport = transport || NetHttpTransport.new(open_timeout: config['open_timeout'], read_timeout: config['read_timeout'])
      @logger = logger
      @csrf = nil
      @jwt = nil
      @cookies = {}
    end

    def logged_in?
      !@jwt.nil?
    end

    def ensure_session!
      login! unless logged_in?
    end

    def login!
      @jwt = nil
      res = raw(:get, '/api/security/csrf')
      raise HttpError.new(res.status, res.body, 'DSpace CSRF bootstrap failed') unless res.ok? || res.status == 204
      form = URI.encode_www_form('user' => @config['service_user'], 'password' => @config['service_password'])
      res = raw(:post, '/api/authn/login', form, 'Content-Type' => 'application/x-www-form-urlencoded')
      if res.status == 401 || res.status == 403
        raise AuthError, 'DSpace rejected the service account (check service_user and service_password)'
      end
      raise HttpError.new(res.status, res.body, 'DSpace login failed') unless res.ok?
      @jwt = res.header('authorization')
      raise AuthError, 'DSpace login returned no token' if @jwt.nil? || @jwt.empty?
      true
    end

    # --- Search (Mode A and Mode B) --------------------------------------------------

    # Returns an Array of SearchResultItem hashes (spec "SearchResultItem").
    def search_items(query, scope: nil, size: nil, page: 0)
      params = { 'dsoType' => 'item', 'query' => query.to_s, 'page' => page.to_i,
                 'size' => (size || @config['max_results']).to_i }
      scope = @config['default_scope'] if blank?(scope)
      params['scope'] = scope unless blank?(scope)
      json = get_json('/api/discover/search/objects', params)
      objects(json).map { |o| SearchResult.from_dspace(o) }.compact
    end

    # Collections for the Mode B select, each labelled "Community: Collection".
    def collections(size: 100)
      json = get_json('/api/discover/search/objects',
                      'dsoType' => 'collection', 'size' => size.to_i, 'embed' => 'parentCommunity',
                      'sort' => 'dc.title,ASC')
      objects(json).map do |o|
        c = o.dig('_embedded', 'indexableObject') || {}
        community = c.dig('_embedded', 'parentCommunity', 'name')
        { 'uuid' => c['uuid'], 'name' => c['name'], 'community' => community,
          'label' => community ? "#{community}: #{c['name']}" : c['name'].to_s }
      end.reject { |c| c['uuid'].nil? }
    end

    # --- Items --------------------------------------------------------------------------

    # Returns [item_json, etag].
    def get_item(href_or_uuid)
      res = authed(:get, item_path(href_or_uuid))
      raise HttpError.new(res.status, res.body) unless res.ok?
      [JSON.parse(res.body), res.header('etag')]
    end

    # Adds one value to the configured field. Spec: op add, path /metadata/<field>/-.
    def add_metadata_value(href_or_uuid, field, value, etag: nil)
      ops = [{ 'op' => 'add', 'path' => "/metadata/#{field}/-", 'value' => { 'value' => value } }]
      headers = { 'Content-Type' => 'application/json' }
      headers['If-Match'] = etag if etag
      res = authed(:patch, item_path(href_or_uuid), JSON.generate(ops), headers)
      raise HttpError.new(res.status, res.body, "DSpace PATCH answered HTTP #{res.status}") unless res.ok?
      true
    end

    # Public item URI used as the Digital Object identifier: {ui_url}/handle/{handle}.
    def public_item_uri(item)
      handle = item['handle']
      return nil if blank?(handle)
      base = blank?(@config['ui_url']) ? @config.public_server_url : @config['ui_url']
      "#{base.to_s.sub(%r{/+\z}, '')}/handle/#{handle}"
    end

    # "/api/core/items/<uuid>" from any absolute or relative href, or a bare uuid.
    def item_path(href_or_uuid)
      s = href_or_uuid.to_s
      return "/api/core/items/#{s}" if s =~ /\A[0-9a-f-]{36}\z/i
      api_path(s)
    end

    def api_path(href)
      idx = href.index('/api/')
      raise ArgumentError, "Not a DSpace API link: #{href}" if idx.nil?
      href[idx..-1]
    end

    private

    def objects(json)
      json.dig('_embedded', 'searchResult', '_embedded', 'objects') || []
    end

    def get_json(path, params = {})
      query = params.empty? ? '' : '?' + URI.encode_www_form(params)
      res = authed(:get, path + query)
      raise HttpError.new(res.status, res.body) unless res.ok?
      JSON.parse(res.body)
    end

    # Request with JWT; one re-login and retry on 401; one CSRF refresh on a CSRF 403.
    def authed(method, path, body = nil, headers = {})
      ensure_session!
      res = raw(method, path, body, headers)
      if res.status == 401
        log(:info, 'DSpace token expired or rejected; logging in again')
        login!
        res = raw(method, path, body, headers)
        raise AuthError, 'DSpace rejected the service account after a fresh login' if res.status == 401
      elsif res.status == 403 && res.body.to_s =~ /csrf/i
        raw(:get, '/api/security/csrf')
        res = raw(method, path, body, headers)
      end
      res
    end

    def raw(method, path, body = nil, headers = {})
      url = @config['base_url'].to_s.sub(%r{/+\z}, '') + path
      h = { 'Accept' => 'application/json' }.merge(headers)
      h['X-XSRF-TOKEN'] = @csrf if @csrf
      h['Authorization'] = @jwt if @jwt
      h['Cookie'] = @cookies.map { |k, v| "#{k}=#{v}" }.join('; ') unless @cookies.empty?
      res = @transport.call(method, url, h, body)
      remember(res)
      res
    end

    def remember(res)
      token = res.header('dspace-xsrf-token')
      @csrf = token if token && !token.empty?
      Array(res.header('set-cookie')).each do |line|
        pair = line.to_s.split(';').first.to_s
        name, value = pair.split('=', 2)
        @cookies[name.strip] = value.to_s if name && !name.strip.empty?
      end
    end

    def log(level, msg)
      @logger.send(level, "[dspace_linking] #{msg}") if @logger
    end

    def blank?(v)
      v.nil? || v.to_s.strip.empty?
    end
  end
end
