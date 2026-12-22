# Plain RSpec, like the lcnaf plugin's frontend specs: the models are loaded without
# Rails, and DSpace/ArchivesSpace are replaced by in-memory fakes, so no network is used.
require 'rspec'
require 'json'
require 'logger'
require 'stringio'

MODELS = File.expand_path('../models/dspace_linking', __dir__)
%w[errors config net_http_transport search_result dspace_client link_batch flash_report client_pool]
  .each { |f| require File.join(MODELS, f) }

module SpecSupport
  BASE = 'http://dspace:8080/server'.freeze

  def config(extra = {})
    DspaceLinking::Config.new({
      'enabled' => true, 'base_url' => BASE, 'public_server_url' => 'http://localhost:8080/server',
      'ui_url' => 'http://localhost:4000', 'service_user' => 'svc@example.test', 'service_password' => 'not-a-real-secret',
      'as_public_base_url' => 'http://localhost:8082', 'max_results' => 10
    }.merge(extra))
  end

  # Records every request and answers from a routing table of lambdas.
  class FakeTransport
    attr_reader :calls
    def initialize(&router)
      @router = router
      @calls = []
    end

    def call(method, url, headers = {}, body = nil)
      @calls << { method: method, url: url, headers: headers, body: body }
      status, hdrs, resp = @router.call(method, url, headers, body)
      DspaceLinking::NetHttpTransport::Response.new(status, (hdrs || {}).transform_keys(&:downcase), resp.is_a?(String) ? resp : JSON.generate(resp))
    end
  end

  # DSpace double for LinkBatch: items keyed by uuid.
  class FakeDspace
    attr_reader :patches, :reads, :items
    attr_accessor :patch_error, :read_error

    def initialize(items)
      @items = items
      @patches = []
      @reads = []
    end

    def item_path(href)
      s = href.to_s
      s =~ /\A[0-9a-f-]{36}\z/ ? "/api/core/items/#{s}" : s[s.index('/api/')..-1]
    end

    def get_item(path)
      @reads << path
      raise read_error if read_error
      uuid = path.split('/').last
      item = @items.fetch(uuid) { raise DspaceLinking::HttpError.new(404, '') }
      [item, 'W/"1"']
    end

    def public_item_uri(item)
      item['handle'] ? "http://localhost:4000/handle/#{item['handle']}" : nil
    end

    def add_metadata_value(path, field, value, etag: nil)
      raise patch_error if patch_error
      @patches << [path, field, value]
      true
    end
  end

  # ArchivesSpace double for LinkBatch.
  class FakeAspace
    attr_reader :records, :created, :saved
    attr_accessor :create_error

    def initialize(records = {}, existing_dos = {})
      @records = records
      @existing = existing_dos
      @created = []
      @saved = []
      @next = 100
    end

    def get_record(uri)
      r = @records[uri] or raise DspaceLinking::AspaceNotFound, uri
      JSON.parse(JSON.generate(r))
    end

    def save_record(uri, rec)
      @saved << [uri, rec]
      @records[uri] = rec
    end

    def find_digital_object(_repo, identifier)
      @existing[identifier]
    end

    def create_digital_object(repo, rec)
      raise DspaceLinking::AspaceWriteError, 'HTTP 400 {"title":["Property is required"]}' if create_error
      uri = "/repositories/#{repo}/digital_objects/#{@next += 1}"
      @created << [uri, rec]
      @existing[rec['digital_object_id']] = uri
      uri
    end

    def writes
      @created.length + @saved.length
    end
  end

  def item(uuid, title, handle)
    { 'uuid' => uuid, 'name' => title, 'handle' => handle,
      'metadata' => { 'dc.title' => [{ 'value' => title }] } }
  end
end

RSpec.configure { |c| c.include SpecSupport }
