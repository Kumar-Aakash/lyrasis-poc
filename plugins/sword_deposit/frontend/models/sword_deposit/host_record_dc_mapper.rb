module SwordDeposit
  # Builds the minimal Dublin Core set from an ArchivesSpace Resource or Archival Object
  # (spec A3-4 "AS -> Dublin Core mapping"). A pure function over the record JSON, read
  # with resolve[]=linked_agents and resolve[]=subjects. Absent values are omitted, never
  # sent as empty elements. Multi-valued fields give repeated elements.
  #
  #   title                     -> dc:title
  #   linked agents, role=creator -> dc:creator
  #   dates                     -> dc:date
  #   Scope and Contents note   -> dc:description
  #   subjects                  -> dc:subject
  #   public (PUI) URI          -> dc:identifier
  module HostRecordDcMapper
    def self.from(record, as_public_base_url: nil)
      dc = {}
      put(dc, 'dc:title', text(record['title']))
      put(dc, 'dc:creator', Array(record['linked_agents']).select { |a| a['role'] == 'creator' }.map { |a| agent_name(a) })
      put(dc, 'dc:date', Array(record['dates']).map { |d| date_string(d) })
      put(dc, 'dc:description', Array(record['notes']).select { |n| n['type'] == 'scopecontent' }.map { |n| note_text(n) })
      put(dc, 'dc:subject', Array(record['subjects']).map { |s| (s['_resolved'] || {})['title'] })
      if as_public_base_url && record['uri']
        put(dc, 'dc:identifier', as_public_base_url.to_s.chomp('/') + record['uri'])
      end
      dc
    end

    def self.put(dc, key, values)
      vals = Array(values).map { |v| v.to_s.strip }.reject(&:empty?).uniq
      return if vals.empty?
      dc[key] = key == 'dc:title' ? vals.first : vals
    end

    # ArchivesSpace titles and notes may hold EAD mixed content such as <emph>.
    def self.text(v)
      v.to_s.gsub(/<[^>]*>/, '').gsub(/\s+/, ' ').strip
    end

    def self.agent_name(link)
      r = link['_resolved'] || {}
      text(r['title'] || (r['display_name'] || {})['sort_name'])
    end

    def self.date_string(d)
      return text(d['expression']) unless d['expression'].to_s.strip.empty?
      [d['begin'], d['end']].compact.reject { |x| x.to_s.empty? }.uniq.join('/')
    end

    def self.note_text(note)
      parts = Array(note['content']) + Array(note['subnotes']).map { |s| s['content'] }
      text(parts.compact.join(' '))
    end
  end
end
