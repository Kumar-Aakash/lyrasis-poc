require 'json'
require 'time'

module SwordDeposit
  # One JSON line per deposit attempt: who, which record, which file, the result and,
  # on failure, the endpoint's full response body (spec ES02). Never the password or
  # an Authorization header.
  class AuditLog
    def initialize(logger: nil, path: nil)
      @logger = logger
      @path = path
      @mutex = Mutex.new
    end

    def record(event)
      line = JSON.generate({ 'at' => Time.now.utc.iso8601 }.merge(event))
      @logger&.info("[sword_deposit][audit] #{line}")
      return if @path.to_s.empty?
      @mutex.synchronize { File.open(@path, 'a') { |f| f.puts(line) } }
    rescue StandardError => e
      @logger&.error("[sword_deposit] audit log write failed: #{e.class}")
    end
  end
end
