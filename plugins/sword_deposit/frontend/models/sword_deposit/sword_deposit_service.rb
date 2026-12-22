module SwordDeposit
  # Mode A: deposit one file for one host record and return what the browser needs to
  # fill the Create Digital Object form. It writes nothing to ArchivesSpace; the Digital
  # Object is created by the native "Create and Link" (spec A3-4, A-11).
  class SwordDepositService
    MIME_BY_EXT = {
      '.pdf' => 'application/pdf', '.jpg' => 'image/jpeg', '.jpeg' => 'image/jpeg',
      '.png' => 'image/png', '.tif' => 'image/tiff', '.tiff' => 'image/tiff',
      '.zip' => 'application/zip', '.txt' => 'text/plain'
    }.freeze

    def initialize(config, adapter: nil, audit: nil, logger: nil)
      @config = config
      @logger = logger
      @adapter = adapter
      @audit = audit || AuditLog.new(logger: logger, path: config['audit_log_path'])
    end

    def adapter
      @adapter ||= SwordAdapterFactory.for(@config, logger: @logger)
    end

    # Collections for the collection picker; also validates the Service Document (BS-01).
    def collections
      raise NotConfigured, 'SWORD deposit is not configured' unless @config.enabled?
      adapter.service_document
    end

    # filename, content_type, bytes: the uploaded file.
    # host_record: Resource/AO JSON with linked_agents and subjects resolved.
    # user: staff username, for the audit log.
    def deposit_entry(filename:, content_type:, bytes:, host_record:, collection_href: nil, user: nil)
      raise NotConfigured, 'SWORD deposit is not configured' unless @config.enabled?
      event = { 'user' => user, 'host_ref' => host_record['uri'], 'filename' => filename.to_s,
                'size' => bytes.to_s.bytesize }
      package = nil
      begin
        type = check_file!(filename, content_type, bytes)
        dc = @config['send_metadata'] ? HostRecordDcMapper.from(host_record, as_public_base_url: @config['as_public_base_url']) : {}
        if @config['send_metadata'] && dc['dc:title'].to_s.empty?
          # ES04: block before any SWORD call.
          raise ValidationError.new(:missing_title, 'host record has no title for dc:title')
        end
        href = choose_collection!(collection_href)
        event['collection'] = href
        package = DepositPackage.new(filename: filename, content_type: type, bytes: bytes, dc_fields: dc)
        result = adapter.deposit(href, package)
        event.merge!('result' => result.status, 'item_url' => result.item_url, 'edit_iri' => result.edit_iri)
        @audit.record(event)
        unless result.ok?
          raise DepositError.new(202, 'Deposit accepted into a review workflow; no public URL yet')
        end
        { 'file_uri' => result.item_url, 'identifier' => result.item_url, 'item_url' => result.item_url,
          'filename' => package.filename, 'title' => dc['dc:title'] }
      rescue DepositError => e
        @audit.record(event.merge('result' => 'error', 'http_status' => e.status, 'response_body' => e.body)) unless event.key?('result')
        raise
      rescue Error => e
        @audit.record(event.merge('result' => 'error', 'error' => e.class.name.split('::').last, 'detail' => e.message))
        raise
      ensure
        package&.dispose
      end
    end

    private

    def check_file!(filename, content_type, bytes)
      raise ValidationError.new(:no_file, 'no file was sent') if bytes.nil? || bytes.empty?
      if bytes.bytesize > @config.max_bytes
        raise ValidationError.new(:too_large, "file is larger than #{@config['max_file_size_mb']} MB")
      end
      accepted = @config.accepted_formats
      type = content_type.to_s.split(';').first.to_s.strip.downcase
      type = MIME_BY_EXT[File.extname(filename.to_s).downcase].to_s unless accepted.include?(type)
      raise ValidationError.new(:unsupported_format, 'file type is not accepted') unless accepted.include?(type)
      type
    end

    def choose_collection!(href)
      href = href.to_s.strip
      href = @config['default_collection_href'].to_s if href.empty?
      if href.empty?
        cols = adapter.service_document
        raise ValidationError.new(:collection_required, 'choose a collection') unless cols.size == 1
        href = cols.first.href
      end
      raise ValidationError.new(:bad_collection, 'collection is not on the configured SWORD server') unless @config.own_collection_iri?(href)
      href
    end
  end
end
