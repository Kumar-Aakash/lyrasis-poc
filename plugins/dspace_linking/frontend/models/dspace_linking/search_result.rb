module DspaceLinking
  # SearchResultItem extraction, exactly as spec A1-2 "SearchResultItem" describes:
  #   uuid <- _embedded.indexableObject.uuid
  #   href <- _links.indexableObject.href (reduced to its /api/... path)
  #   name <- _embedded.indexableObject.name
  #   handle <- _embedded.indexableObject.handle (if present)
  module SearchResult
    def self.from_dspace(obj)
      io = obj.dig('_embedded', 'indexableObject') || {}
      return nil if io['uuid'].nil?
      href = obj.dig('_links', 'indexableObject', 'href') || "/api/core/items/#{io['uuid']}"
      idx = href.index('/api/')
      href = href[idx..-1] if idx
      md = io['metadata'] || {}
      first = ->(k) { (md[k] || []).first && md[k].first['value'] }
      {
        'dspace_item_uuid' => io['uuid'],
        'dspace_item_href' => href,
        'name' => io['name'],
        'handle' => io['handle'],
        'dso_type' => (io['type'] || 'item').to_s,
        'date' => first.call('dc.date.issued') || first.call('dc.date'),
        'author' => first.call('dc.contributor.author') || first.call('dc.creator')
      }
    end
  end
end
