module SwordDeposit
  # One file plus its Dublin Core, ready for the adapter. Bytes are held only for the
  # length of the request (spec A-04: no copy is kept by ArchivesSpace).
  class DepositPackage
    attr_reader :filename, :content_type, :dc_fields

    def initialize(filename:, content_type:, bytes:, dc_fields: {})
      @filename = self.class.safe_filename(filename)
      @content_type = content_type
      @bytes = bytes
      @dc_fields = dc_fields
    end

    def bytes
      @bytes or raise Error, 'package already disposed'
    end

    def size
      @bytes ? @bytes.bytesize : 0
    end

    def slug
      File.basename(@filename, '.*')
    end

    def dispose
      @bytes = nil
    end

    # Keep a plain name: no path, no quotes or separators that could break a header.
    def self.safe_filename(name)
      base = File.basename(name.to_s.tr('\\', '/'))
      base = base.gsub(/[^\w.\-]+/, '_').gsub(/\A[._]+/, '')
      base.empty? ? 'upload.bin' : base[0, 200]
    end
  end
end
