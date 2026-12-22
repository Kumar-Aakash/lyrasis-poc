module DspaceLinking
  # Base class for every error this plugin raises on purpose.
  class Error < StandardError; end

  # DSpace refused the service account (HTTP 401 after one fresh login). Spec A1-2 ES-01.
  class AuthError < Error; end

  # DSpace could not be reached at all (connection refused, timeout, DNS).
  class UnavailableError < Error; end

  # Any other non-2xx answer from DSpace.
  class HttpError < Error
    attr_reader :status, :body

    def initialize(status, body, message = nil)
      @status = status.to_i
      @body = body.to_s
      super(message || "DSpace answered HTTP #{@status}")
    end
  end
end

module DspaceLinking
  # ArchivesSpace record missing (HTTP 404). Spec A1-2 ES-04.
  class AspaceNotFound < Error; end

  # ArchivesSpace refused a write (validation 400, conflict, permission). Spec ES-05.
  class AspaceWriteError < Error; end
end
