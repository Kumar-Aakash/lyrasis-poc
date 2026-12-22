module DspaceLinking
  # Reads AppConfig[:dspace_linking] (see infra/archivesspace/config/config.rb).
  #
  # The spec (A1-2 v0.8, BS-01) asks for per-repository settings edited under
  # System > Manage Repositories. This POC reads the same keys from config.rb, keyed by
  # repository code with '*' as the fallback. See docs/gap-notes/A12-BS-01-config.md.
  class Config
    DEFAULTS = {
      'enabled' => false,
      'display_name' => 'DSpace',
      'base_url' => nil,             # how ArchivesSpace reaches DSpace, e.g. http://dspace:8080/server
      'public_server_url' => nil,    # how DSpace describes itself in links, e.g. http://localhost:8080/server
      'ui_url' => nil,               # DSpace Angular UI; public item URI = ui_url + /handle/ + handle
      'service_user' => nil,
      'service_password' => nil,
      'as_uri_field' => 'dc.identifier.uri',
      'as_uri_source' => 'digital_object',  # or 'archival_object'
      'default_scope' => nil,
      'as_public_base_url' => nil,
      'max_results' => 10,
      'debounce_ms' => 300,
      'publish_digital_objects' => false,
      'open_timeout' => 5,
      'read_timeout' => 30
    }.freeze

    attr_reader :values

    def self.for_repository(repo_code, app_config = nil)
      app_config ||= defined?(AppConfig) && AppConfig.has_key?(:dspace_linking) ? AppConfig[:dspace_linking] : {}
      app_config ||= {}
      chosen = app_config[repo_code.to_s] || app_config['*'] || {}
      new(chosen)
    end

    def initialize(values)
      @values = DEFAULTS.merge(stringify(values || {}))
      unless %w[digital_object archival_object].include?(@values['as_uri_source'])
        raise ArgumentError, "as_uri_source must be digital_object or archival_object"
      end
    end

    def [](key)
      @values[key.to_s]
    end

    def enabled?
      !!@values['enabled'] && !blank?(@values['base_url']) && !blank?(@values['service_user'])
    end

    def public_server_url
      blank?(@values['public_server_url']) ? @values['base_url'] : @values['public_server_url']
    end

    # Values safe to show in a page or a log: never the password.
    def to_safe_h
      @values.reject { |k, _| k == 'service_password' }
    end

    private

    def blank?(v)
      v.nil? || v.to_s.strip.empty?
    end

    def stringify(h)
      h.each_with_object({}) { |(k, v), out| out[k.to_s] = v }
    end
  end
end
