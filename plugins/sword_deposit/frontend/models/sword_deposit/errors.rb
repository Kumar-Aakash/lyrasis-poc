module SwordDeposit
  class Error < StandardError; end

  # ES01: no endpoint or credentials configured for this repository.
  class NotConfigured < Error; end

  # ES03: the endpoint answered 401 or 403.
  class AuthError < Error
    attr_reader :status
    def initialize(status)
      @status = status
      super("SWORD endpoint refused the credentials (HTTP #{status})")
    end
  end

  # ES02: the endpoint answered another 4xx or 5xx. body is the full SWORD
  # Error Document, kept for the audit log only.
  class DepositError < Error
    attr_reader :status, :body
    def initialize(status, body)
      @status = status
      @body = body.to_s
      super("SWORD endpoint answered HTTP #{status}")
    end
  end

  # The endpoint could not be reached (DNS, refused, timeout).
  class UnavailableError < Error; end

  # ES04 and request checks: the deposit is blocked before any SWORD call.
  class ValidationError < Error
    attr_reader :code
    def initialize(code, message)
      @code = code
      super(message)
    end
  end
end
