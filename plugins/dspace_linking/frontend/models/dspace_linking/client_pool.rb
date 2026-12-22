require 'digest'

module DspaceLinking
  # One DspaceClient per ArchivesSpace staff session, kept in server memory only (never
  # in the Rails cookie). The first DSpace call in a session therefore bootstraps CSRF +
  # login (spec A1-2 BS-10); later calls reuse the token and follow DSPACE-XSRF-TOKEN.
  class ClientPool
    MAX = 200

    def self.instance
      @instance ||= new
    end

    def initialize(&factory)
      @factory = factory
      @clients = {}
      @mutex = Mutex.new
    end

    def client_for(session_key, config, logger: nil)
      key = Digest::SHA256.hexdigest("#{session_key}|#{config['base_url']}|#{config['service_user']}")
      @mutex.synchronize do
        if (c = @clients.delete(key))
          @clients[key] = c # move to the end (most recent)
          return c
        end
        @clients.shift while @clients.length >= MAX
        @clients[key] = @factory ? @factory.call(config) : DspaceClient.new(config, logger: logger)
      end
    end

    def size
      @mutex.synchronize { @clients.length }
    end
  end
end
