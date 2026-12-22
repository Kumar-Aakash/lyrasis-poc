module DspaceLinking
  # Glue that only makes sense inside the ArchivesSpace staff interface.
  module Runtime
    @repo_codes = {}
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

    def self.client(session_key, config)
      ClientPool.instance.client_for(session_key, config, logger: logger)
    end

    # Immediate children of a Resource (top-level AOs) or of an AO (its child AOs),
    # read from the tree waypoint the staff interface itself uses. First 200 only;
    # see docs/gap-notes/A12-children-paging.md.
    def self.children_of(record)
      uri = record['uri'].to_s
      if record['jsonmodel_type'] == 'resource'
        JSONModel::HTTP.get_json("#{uri}/tree/waypoint", 'offset' => 0)
      else
        resource = record['resource'] && record['resource']['ref']
        return [] if resource.nil?
        JSONModel::HTTP.get_json("#{resource}/tree/waypoint", 'offset' => 0, 'parent_node' => uri)
      end.to_a
    rescue StandardError => e
      logger&.error("[dspace_linking] could not read children of #{uri}: #{e.class}")
      []
    end
  end
end
