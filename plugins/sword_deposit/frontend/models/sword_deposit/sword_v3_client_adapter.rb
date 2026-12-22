module SwordDeposit
  # Placeholder so the factory and config can name 3.0 today (spec A3-4 "SWORD v3
  # forward compatibility"). DSpace supports SWORD 2.0 only.
  class SwordV3ClientAdapter < SwordProtocolAdapter
    def initialize(_config, **_opts); end

    def service_document
      raise NotImplementedError, 'SWORD 3.0 is not implemented in this version'
    end

    def deposit(_collection_href, _package)
      raise NotImplementedError, 'SWORD 3.0 is not implemented in this version'
    end

    def status(_edit_iri)
      raise NotImplementedError, 'SWORD 3.0 is not implemented in this version'
    end
  end
end
