# Plain RSpec, like the lcnaf plugin's frontend specs: models load without Rails and the
# SWORD server is an in-memory fake, so no network is used.
require 'rspec'
require 'json'
require 'logger'
require 'stringio'

MODELS = File.expand_path('../models/sword_deposit', __dir__)
%w[errors config net_http_transport deposit_result xml_reader sword_protocol_adapter sword_v2_client_adapter
   sword_v3_client_adapter sword_adapter_factory host_record_dc_mapper deposit_package audit_log
   sword_deposit_service].each { |f| require File.join(MODELS, f) }

module SwordSpecSupport
  PUB = 'http://localhost:8080/server'.freeze
  INT = 'http://dspace:8080/server'.freeze
  SECRET = 'not-a-real-secret-42'.freeze
  COL2 = "#{PUB}/swordv2/collection/123456789/2".freeze
  COL3 = "#{PUB}/swordv2/collection/123456789/3".freeze

  def sd_config(extra = {})
    SwordDeposit::Config.new({
      'enabled' => true, 'protocol_version' => '2.0',
      'service_document_url' => "#{INT}/swordv2/servicedocument",
      'public_server_url' => PUB, 'internal_server_url' => INT,
      'username' => 'svc@example.test', 'password' => SECRET,
      'accepted_formats' => %w[application/pdf text/plain image/jpeg],
      'max_file_size_mb' => 1, 'send_metadata' => true, 'as_public_base_url' => 'http://localhost:8082'
    }.merge(extra))
  end

  class FakeTransport
    attr_reader :calls
    def initialize(&router)
      @router = router
      @calls = []
    end

    def call(method, url, headers = {}, body = nil)
      @calls << { method: method, url: url, headers: headers, body: body }
      status, hdrs, resp = @router.call(method, url, headers, body)
      SwordDeposit::NetHttpTransport::Response.new(status, (hdrs || {}).transform_keys(&:downcase), resp.to_s)
    end
  end

  def service_doc_xml(hrefs = [COL2, COL3])
    cols = hrefs.each_with_index.map do |h, i|
      %(<app:collection href="#{h}"><atom:title>Collection #{i + 1}</atom:title>
        <sword:acceptPackaging>http://purl.org/net/sword/package/Binary</sword:acceptPackaging></app:collection>)
    end.join
    %(<service xmlns="http://www.w3.org/2007/app" xmlns:app="http://www.w3.org/2007/app"
      xmlns:atom="http://www.w3.org/2005/Atom" xmlns:sword="http://purl.org/net/sword/terms/">
      <workspace><atom:title>DSpace</atom:title>#{cols}</workspace></service>)
  end

  def receipt_xml(uuid, alternate)
    %(<entry xmlns="http://www.w3.org/2005/Atom">
      <link rel="edit" href="#{PUB}/swordv2/edit/#{uuid}"/>
      <link rel="edit-media" href="#{PUB}/swordv2/edit-media/#{uuid}"/>
      <link rel="alternate" href="#{alternate}"/></entry>)
  end

  # A DSpace-like SWORD 2.0 server. overrides: { step_symbol => [status, headers, body] }
  def fake_server(overrides = {}, hrefs: [COL2, COL3], **steps)
    overrides = overrides.merge(steps)
    uuid = '11111111-2222-3333-4444-555555555555'
    FakeTransport.new do |method, url, headers, _body|
      step =
        if method == :get && url.end_with?('/servicedocument') then :service_document
        elsif method == :post && url.include?('/swordv2/collection/') && headers['Content-Type'].to_s.start_with?('application/atom+xml') then :entry
        elsif method == :post && url.include?('/swordv2/collection/') then :binary
        elsif method == :post && url.include?('/edit-media/') then :media
        elsif method == :post && url.include?('/swordv2/edit/') then :complete
        elsif method == :delete then :delete
        end
      next overrides[step] if overrides.key?(step)
      case step
      when :service_document then [200, {}, service_doc_xml(hrefs)]
      when :entry then [201, { 'Location' => "#{PUB}/swordv2/edit/#{uuid}" }, receipt_xml(uuid, 'http://localhost:4000/workspaceitems/21/edit')]
      when :media then [201, {}, '']
      when :complete, :binary then [200, {}, receipt_xml(uuid, 'http://localhost:4000/handle/123456789/24')]
      when :delete then [204, {}, '']
      else [500, {}, 'unexpected']
      end
    end
  end

  def host_record(extra = {})
    {
      'jsonmodel_type' => 'archival_object', 'uri' => '/repositories/2/archival_objects/5',
      'title' => 'Field notebooks <emph render="italic">(fictional)</emph>',
      'linked_agents' => [
        { 'role' => 'creator', '_resolved' => { 'title' => 'Rao, Meera (fictional)' } },
        { 'role' => 'subject', '_resolved' => { 'title' => 'Not a creator' } }
      ],
      'dates' => [{ 'expression' => '1962-1968' }, { 'begin' => '1970', 'end' => '1971' }],
      'notes' => [{ 'type' => 'scopecontent', 'subnotes' => [{ 'content' => 'Notebooks from survey trips.' }] },
                  { 'type' => 'bioghist', 'subnotes' => [{ 'content' => 'Not scope.' }] }],
      'subjects' => [{ '_resolved' => { 'title' => 'River ecology (fictional demo)' } }]
    }.merge(extra)
  end

  def service_for(transport, config = sd_config, log_io = StringIO.new)
    logger = Logger.new(log_io)
    adapter = SwordDeposit::SwordV2ClientAdapter.new(config, transport: transport, logger: logger)
    SwordDeposit::SwordDepositService.new(config, adapter: adapter, logger: logger)
  end

  def deposit(svc, **opts)
    svc.deposit_entry(**{ filename: 'notebook scan.pdf', content_type: 'application/pdf', bytes: '%PDF-1.4 fake',
                          host_record: host_record, collection_href: COL2, user: 'archivist' }.merge(opts))
  end
end

RSpec.configure { |c| c.include SwordSpecSupport }
