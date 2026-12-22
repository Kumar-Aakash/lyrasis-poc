require 'base64'
require 'digest/md5'

module SwordDeposit
  # SWORD 2.0 on Ruby's standard library (spec A3-4 recommends a thin native Net::HTTP
  # client over sword2ruby, which looks unmaintained).
  #
  # With metadata on, a deposit is three requests, checked against DSpace 9.5:
  #   1. POST an Atom entry with the Dublin Core to the Collection IRI (In-Progress: true)
  #   2. POST the file to the item's EM-IRI (edit-media)
  #   3. POST to the Edit-IRI with In-Progress: false to finish the deposit
  # DSpace stores a plain binary POST without the Atom metadata, so the spec's
  # "binary + Atom/DC" pair is sent this way. See docs/gap-notes/A34-two-step-deposit.md.
  # If step 2 or 3 fails, the half-made item is deleted so no empty item is left behind.
  #
  # With metadata off, the file alone is POSTed to the Collection IRI (one request).
  class SwordV2ClientAdapter < SwordProtocolAdapter
    NS = {
      'atom' => 'http://www.w3.org/2005/Atom',
      'dcterms' => 'http://purl.org/dc/terms/'
    }.freeze
    BINARY = 'http://purl.org/net/sword/package/Binary'.freeze

    # dc:* keys from HostRecordDcMapper -> dcterms elements DSpace maps to dc.*
    DC_ELEMENTS = %w[title creator date description subject identifier].freeze

    attr_reader :config

    def initialize(config, transport: nil, logger: nil)
      @config = config
      @logger = logger
      @transport = transport || NetHttpTransport.new(open_timeout: 5, read_timeout: config['timeout_seconds'].to_i)
    end

    def service_document
      res = request(:get, @config['service_document_url'], {})
      XmlReader.collections(res.body).map { |c| Collection.new(**c) }
    end

    def deposit(collection_href, package)
      return deposit_binary_only(collection_href, package) if package.dc_fields.empty?

      created = request(:post, collection_href,
                        'Content-Type' => 'application/atom+xml;type=entry',
                        'In-Progress' => 'true',
                        'Slug' => package.slug) { atom_entry(package.dc_fields) }
      receipt = parse_receipt(created.body)
      edit_iri = created.header('location') || receipt[:edit]
      raise DepositError.new(created.status, 'Deposit receipt had no Edit-IRI') if edit_iri.to_s.empty?

      begin
        em_iri = receipt[:edit_media] or raise DepositError.new(created.status, 'Deposit receipt had no EM-IRI')
        request(:post, em_iri, media_headers(package).merge('In-Progress' => 'true')) { package.bytes }
        done = request(:post, edit_iri, 'In-Progress' => 'false', 'Content-Length' => '0') { '' }
        result_from(parse_receipt(done.body), edit_iri)
      rescue Error => e
        cleanup(edit_iri)
        raise e
      end
    end

    def status(edit_iri)
      res = request(:get, edit_iri, {})
      result_from(parse_receipt(res.body), edit_iri)
    end

    private

    def deposit_binary_only(collection_href, package)
      res = request(:post, collection_href, media_headers(package).merge('In-Progress' => 'false')) { package.bytes }
      receipt = parse_receipt(res.body)
      result_from(receipt, res.header('location') || receipt[:edit])
    end

    def media_headers(package)
      {
        'Content-Type' => package.content_type,
        'Content-Disposition' => "attachment; filename=#{package.filename}",
        'Content-MD5' => Digest::MD5.hexdigest(package.bytes),
        'Packaging' => BINARY
      }
    end

    def result_from(receipt, edit_iri)
      item_url = receipt[:alternate].to_s
      # A finished DSpace deposit points at the public item (/handle/...). If the
      # collection has a review workflow, there is no public URL yet.
      public = item_url.include?('/handle/') || item_url.include?('/items/')
      DepositResult.new(item_url: public ? item_url : nil, edit_iri: edit_iri,
                        in_progress: !public, status: public ? 'ok' : 'in_workflow')
    end

    def parse_receipt(xml)
      XmlReader.links(xml)
    end

    def atom_entry(dc)
      parts = ['<?xml version="1.0" encoding="UTF-8"?>',
               %(<entry xmlns="#{NS['atom']}" xmlns:dcterms="#{NS['dcterms']}">),
               "<title>#{esc(Array(dc['dc:title']).first)}</title>",
               "<updated>#{Time.now.utc.strftime('%Y-%m-%dT%H:%M:%SZ')}</updated>"]
      DC_ELEMENTS.each do |el|
        Array(dc["dc:#{el}"]).each { |v| parts << "<dcterms:#{el}>#{esc(v)}</dcterms:#{el}>" }
      end
      parts << '</entry>'
      parts.join("\n")
    end

    def esc(v)
      v.to_s.gsub('&', '&amp;').gsub('<', '&lt;').gsub('>', '&gt;').gsub('"', '&quot;')
    end

    def cleanup(edit_iri)
      request(:delete, edit_iri, {})
      @logger&.warn("[sword_deposit] removed unfinished deposit #{edit_iri}")
    rescue Error => e
      # Logged with the Edit-IRI so an administrator can remove it by hand.
      @logger&.error("[sword_deposit] could not remove unfinished deposit #{edit_iri}: #{e.class}")
    end

    def request(method, url, headers)
      body = block_given? ? yield : nil
      hdrs = headers.merge('Authorization' => basic_auth)
      host = @config.host_header_for(url)
      hdrs['Host'] = host if host
      res = @transport.call(method, @config.internal_url(url), hdrs, body)
      return res if res.ok?
      raise AuthError, res.status if [401, 403].include?(res.status)
      raise DepositError.new(res.status, res.body)
    end

    def basic_auth
      'Basic ' + Base64.strict_encode64("#{@config['username']}:#{@config['password']}")
    end
  end
end
