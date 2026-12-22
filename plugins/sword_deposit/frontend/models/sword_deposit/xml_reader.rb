module SwordDeposit
  # Reads the two SWORD documents the plugin needs. Inside ArchivesSpace it uses
  # Nokogiri, which the staff interface already bundles; the plain-Ruby specs fall back
  # to REXML from the standard library. No new gem either way.
  module XmlReader
    NS = {
      'atom' => 'http://www.w3.org/2005/Atom',
      'app' => 'http://www.w3.org/2007/app',
      'sword' => 'http://purl.org/net/sword/terms/'
    }.freeze

    begin
      require 'nokogiri'
      ENGINE = :nokogiri
    rescue LoadError
      require 'rexml/document'
      ENGINE = :rexml
    end

    # [{href:, title:, accept_packaging: [..]}] from a Service Document.
    def self.collections(xml)
      if ENGINE == :nokogiri
        doc = Nokogiri::XML(xml.to_s)
        doc.xpath('//app:collection', NS).map do |c|
          { href: c['href'], title: c.at_xpath('atom:title', NS)&.text.to_s.strip,
            accept_packaging: c.xpath('sword:acceptPackaging', NS).map { |p| p.text.strip } }
        end
      else
        doc = REXML::Document.new(xml.to_s)
        REXML::XPath.match(doc, '//app:collection', NS).map do |c|
          { href: c.attributes['href'], title: REXML::XPath.first(c, 'atom:title', NS)&.text.to_s.strip,
            accept_packaging: REXML::XPath.match(c, 'sword:acceptPackaging', NS).map { |p| p.text.to_s.strip } }
        end
      end
    end

    # { rel_with_underscores => href } from a Deposit Receipt (first link per rel).
    def self.links(xml)
      return {} if xml.to_s.strip.empty?
      pairs =
        if ENGINE == :nokogiri
          Nokogiri::XML(xml.to_s).xpath('//atom:link', NS).map { |l| [l['rel'], l['href']] }
        else
          REXML::XPath.match(REXML::Document.new(xml.to_s), '//atom:link', NS)
                      .map { |l| [l.attributes['rel'], l.attributes['href']] }
        end
      pairs.each_with_object({}) { |(rel, href), h| h[rel.to_s.tr('-', '_').to_sym] ||= href }
    rescue StandardError
      {}
    end
  end
end
