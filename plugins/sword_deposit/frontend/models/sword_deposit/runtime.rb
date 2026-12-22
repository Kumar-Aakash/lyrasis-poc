module SwordDeposit
  # Glue that only makes sense inside the ArchivesSpace staff interface.
  module Runtime
    CACHE_SECONDS = 300
    @repo_codes = {}
    @collections = {}
    @mutex = Mutex.new

    def self.config_for(repo_id)
      code = @mutex.synchronize do
        @repo_codes[repo_id.to_i] ||= (JSONModel::HTTP.get_json("/repositories/#{repo_id}")['repo_code'] rescue '*')
      end
      Config.for_repository(code)
    end

    def self.logger
      defined?(Rails) ? Rails.logger : nil
    end

    def self.service(config)
      SwordDepositService.new(config, logger: logger)
    end

    # The Service Document is read at most every 5 minutes per endpoint.
    def self.collections(config)
      key = config['service_document_url']
      hit = @mutex.synchronize { @collections[key] }
      return hit[:cols] if hit && Time.now - hit[:at] < CACHE_SECONDS
      cols = service(config).collections
      @mutex.synchronize { @collections[key] = { cols: cols, at: Time.now } }
      cols
    end

    # Resource or AO with what HostRecordDcMapper needs.
    def self.host_record(host_ref)
      JSONModel::HTTP.get_json(host_ref, 'resolve[]' => %w[linked_agents subjects])
    end
  end
end
