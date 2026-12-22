require 'net/http'
require 'uri'

module SwordDeposit
  # Minimal HTTP transport on Ruby's standard library. Tests swap in a fake with the
  # same #call signature, so no network is needed to run the specs.
  class NetHttpTransport
    Response = Struct.new(:status, :headers, :body) do
      def header(name)
        headers[name.to_s.downcase]
      end

      def ok?
        status >= 200 && status < 300
      end
    end

    def initialize(open_timeout: 5, read_timeout: 30)
      @open_timeout = open_timeout
      @read_timeout = read_timeout
    end

    # headers: Hash of request headers; body: String or nil.
    # Returns Response with lower-cased header names. Multiple Set-Cookie values are
    # kept as an Array under 'set-cookie'.
    def call(method, url, headers = {}, body = nil)
      uri = URI(url)
      klass = Net::HTTP.const_get(method.to_s.capitalize)
      req = klass.new(uri)
      headers.each { |k, v| req[k] = v }
      req.body = body if body
      http = Net::HTTP.new(uri.host, uri.port)
      http.use_ssl = uri.scheme == 'https'
      http.open_timeout = @open_timeout
      http.read_timeout = @read_timeout
      res = http.request(req)
      hdrs = {}
      res.each_header { |k, v| hdrs[k.downcase] = v }
      hdrs['set-cookie'] = res.get_fields('set-cookie') if res.get_fields('set-cookie')
      Response.new(res.code.to_i, hdrs, res.body.to_s)
    rescue SocketError, SystemCallError, Net::OpenTimeout, Net::ReadTimeout, IOError => e
      raise UnavailableError, "SWORD endpoint could not be reached (#{e.class})"
    end
  end
end
