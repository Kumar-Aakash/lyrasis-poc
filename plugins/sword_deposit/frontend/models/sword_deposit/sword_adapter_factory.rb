module SwordDeposit
  module SwordAdapterFactory
    def self.for(config, **opts)
      case config['protocol_version'].to_s
      when '2', '2.0' then SwordV2ClientAdapter.new(config, **opts)
      when '3', '3.0' then SwordV3ClientAdapter.new(config, **opts)
      else raise ArgumentError, "Unknown SWORD protocol_version #{config['protocol_version'].inspect}"
      end
    end
  end
end
