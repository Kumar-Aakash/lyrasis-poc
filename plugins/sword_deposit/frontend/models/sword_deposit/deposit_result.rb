module SwordDeposit
  # What a deposit returns (spec A3-4 "Plugin layout"). item_url is the public item
  # URL that goes into the Digital Object Identifier and the File Version file_uri.
  DepositResult = Struct.new(:item_url, :edit_iri, :in_progress, :status, keyword_init: true) do
    def ok?
      status == 'ok'
    end
  end

  # One collection from the Service Document.
  Collection = Struct.new(:href, :title, :accept_packaging, keyword_init: true) do
    def to_h_json
      { 'href' => href, 'title' => title }
    end
  end
end
