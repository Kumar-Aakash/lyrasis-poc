module SwordDeposit
  # The protocol boundary. Everything above this class is protocol-neutral, so a
  # SWORD 3.0 client can be added later without touching the service or the UI.
  class SwordProtocolAdapter
    # Returns an Array of Collection.
    def service_document
      raise NotImplementedError
    end

    # collection_href: a Collection IRI from service_document.
    # package: a DepositPackage. Returns a DepositResult.
    def deposit(collection_href, package)
      raise NotImplementedError
    end

    # Optional in v0.1 (spec): In-Progress polling.
    def status(edit_iri)
      raise NotImplementedError
    end
  end
end
