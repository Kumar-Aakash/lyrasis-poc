require 'uri'

module SwordDeposit
  # Reads AppConfig[:sword_deposit] (infra/archivesspace/config/config.rb), keyed by
  # repository code with '*' as the fallback.
  #
  # The spec (A3-4 v0.12, BS-01) has an administrator enter these values in the staff
  # interface and validate the Service Document there. The POC reads them from config.rb
  # and validates the Service Document on GET /plugins/sword_deposit/status.
  # See docs/gap-notes/A34-BS-01-config.md.
  class Config
    DEFAULTS = {
      'enabled' => false,
      'protocol_version' => '2.0',
      'service_document_url' => nil,
      'public_server_url' => nil,     # how DSpace writes its own links (dspace.server.url)
      'internal_server_url' => nil,   # how ArchivesSpace reaches the same server
      'username' => nil,
      'password' => nil,
      'default_collection_href' => nil,
      'accepted_formats' => %w[application/pdf],
      'max_file_size_mb' => 50,
      'timeout_seconds' => 60,
      'send_metadata' => true,
      'as_public_base_url' => nil,    # PUI base, for dc:identifier
      'audit_log_path' => nil         # optional file; the Rails log is always used
    }.freeze

    def self.for_repository(repo_code, app_config = nil)
      app_config ||= defined?(AppConfig) && AppConfig.has_key?(:sword_deposit) ? AppConfig[:sword_deposit] : {}
      app_config ||= {}
      new(app_config[repo_code.to_s] || app_config['*'] || {})
    end

    def initialize(values)
      @values = DEFAULTS.merge((values || {}).each_with_object({}) { |(k, v), h| h[k.to_s] = v })
    end

    def [](key)
      @values[key.to_s]
    end

    # ES01: enabled only when switched on and an endpoint and username are present.
    def enabled?
      !!@values['enabled'] && present?(@values['service_document_url']) && present?(@values['username'])
    end

    def max_bytes
      @values['max_file_size_mb'].to_i * 1024 * 1024
    end

    def accepted_formats
      Array(@values['accepted_formats']).map(&:to_s)
    end

    # Links in DSpace responses use public_server_url; from inside Docker they must be
    # rewritten to internal_server_url before they can be followed.
    def internal_url(url)
      pub = @values['public_server_url'].to_s
      int = @values['internal_server_url'].to_s
      return url.to_s if pub.empty? || int.empty? || !url.to_s.start_with?(pub)
      int + url.to_s[pub.length..-1]
    end

    # DSpace's SWORD server only recognises IRIs on its own configured host, so a request
    # sent to internal_server_url still carries the public Host header.
    def host_header_for(url)
      pub = @values['public_server_url'].to_s
      int = @values['internal_server_url'].to_s
      return nil if pub.empty? || int.empty? || pub == int
      return nil unless url.to_s.start_with?(pub) || url.to_s.start_with?(int)
      u = URI(pub)
      u.port == u.default_port ? u.host : "#{u.host}:#{u.port}"
    end

    # A collection IRI is accepted only on this SWORD server, so the endpoint can never
    # be pointed at another host from the browser.
    def own_collection_iri?(href)
      h = href.to_s
      return false unless h.include?('/swordv2/collection/') && !h.include?('..')
      [@values['public_server_url'], @values['internal_server_url'], @values['service_document_url']]
        .compact.map { |u| u.to_s.sub(%r{/swordv2/.*\z}, '') }.reject(&:empty?)
        .any? { |base| h.start_with?(base + '/') }
    end

    # Never includes the password.
    def to_safe_h
      @values.reject { |k, _| k == 'password' }
    end

    private

    def present?(v)
      !v.nil? && !v.to_s.strip.empty?
    end
  end
end
