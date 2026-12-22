require 'set'

module DspaceLinking
  # ResolveDigitalObjects + LinkEntry + LinkBatch from spec A1-2 v0.8 "Algorithms".
  #
  # rows: Array of { 'as_ref' => '/repositories/2/archival_objects/5',
  #                  'dspace_item_href' => '/api/core/items/<uuid>' }
  # aspace: gateway with get_record, save_record, find_digital_object, create_digital_object
  # dspace: DspaceClient
  #
  # Fail-forward (ES-06): a failed DSpace PATCH never undoes the ArchivesSpace writes;
  # it is logged as ERROR and returned as a warning for the Save flash message.
  class LinkBatch
    def self.call(**kw)
      new(**kw).call
    end

    def initialize(repo_id:, host_ref:, rows:, dspace:, aspace:, config:, logger: nil)
      @repo_id = repo_id.to_i
      @host_ref = host_ref
      @rows = Array(rows).reject { |r| r.nil? || blank?(r['as_ref']) || blank?(r['dspace_item_href']) }
      @dspace = dspace
      @aspace = aspace
      @config = config
      @logger = logger
    end

    def call
      return report([]) if @rows.empty? # BS-03 / Flow 3: no AS or DSpace writes

      # Phase 0: read every distinct DSpace item first, so an auth failure (ES-01)
      # stops the batch before ArchivesSpace is touched.
      items = {}
      item_errors = {}
      @rows.map { |r| @dspace.item_path(r['dspace_item_href']) }.uniq.each do |path|
        begin
          item, etag = @dspace.get_item(path)
          items[path] = { 'item' => item, 'etag' => etag, 'uri' => @dspace.public_item_uri(item) }
          item_errors[path] = 'DSpace item has no handle, so it has no public URI' if items[path]['uri'].nil?
        rescue AuthError, UnavailableError => e
          log(:error, "LinkBatch aborted before any ArchivesSpace write: #{e.message}")
          return report([], aborted: e.message)
        rescue HttpError => e
          item_errors[path] = "DSpace item could not be read (HTTP #{e.status})"
        end
      end

      uri_to_do = resolve_digital_objects(items, item_errors)

      results = @rows.map { |row| link_entry(row, items, item_errors, uri_to_do) }
      patch_dspace(results, items)
      report(results)
    end

    private

    # ResolveDigitalObjects: one find-or-create per distinct DSpace public URI (ES-07).
    def resolve_digital_objects(items, item_errors)
      uri_to_do = {}
      by_uri = Hash.new { |h, k| h[k] = [] }
      @rows.each do |r|
        path = @dspace.item_path(r['dspace_item_href'])
        next if item_errors[path]
        by_uri[items[path]['uri']] << [r, items[path]]
      end
      by_uri.each do |ds_uri, members|
        begin
          existing = @aspace.find_digital_object(@repo_id, ds_uri)
          if existing
            uri_to_do[ds_uri] = { 'ref' => existing, 'created' => false } # link-only, no refresh
          else
            uri_to_do[ds_uri] = { 'ref' => create_do(ds_uri, members), 'created' => true }
          end
        rescue AspaceWriteError, AspaceNotFound => e
          log(:error, "Digital Object for #{ds_uri} could not be created: #{e.message}")
          uri_to_do[ds_uri] = { 'error' => "Digital Object could not be created: #{e.message}" }
        end
      end
      uri_to_do
    end

    def create_do(ds_uri, members)
      row, info = members.first
      title = first_value(info['item'], 'dc.title') || info['item']['name']
      if blank?(title)
        ao = (@aspace.get_record(row['as_ref']) rescue nil)
        title = ao && (ao['display_string'] || ao['title'])
      end
      title = ds_uri if blank?(title)
      publish = !!@config['publish_digital_objects']
      record = {
        'jsonmodel_type' => 'digital_object',
        'title' => title,
        'digital_object_id' => ds_uri,
        'publish' => publish,
        'file_versions' => [{
          'jsonmodel_type' => 'file_version', 'file_uri' => ds_uri, 'publish' => publish,
          'xlink_actuate_attribute' => 'onRequest', 'xlink_show_attribute' => 'new'
        }]
      }
      langs = (info['item'].dig('metadata', 'dc.language.iso') || info['item'].dig('metadata', 'dc.language') || [])
              .map { |v| v['value'].to_s.downcase }.select { |l| l =~ /\A[a-z]{3}\z/ }
      unless langs.empty? # 2-letter codes skipped on purpose: see gap note G-27
        record['lang_materials'] = langs.map do |l|
          { 'jsonmodel_type' => 'lang_material',
            'language_and_script' => { 'jsonmodel_type' => 'language_and_script', 'language' => l } }
        end
      end
      @aspace.create_digital_object(@repo_id, record)
    end

    # LinkEntry: attach the resolved Digital Object as an instance on the child AO.
    def link_entry(row, items, item_errors, uri_to_do)
      path = @dspace.item_path(row['dspace_item_href'])
      result = {
        'as_ref' => row['as_ref'], 'dspace_item_href' => path,
        'dspace_item_uuid' => path.split('/').last, 'status' => 'failed',
        'warnings' => [], 'errors' => []
      }
      if item_errors[path]
        result['errors'] << item_errors[path]
        return result
      end
      ds_uri = items[path]['uri']
      resolved = uri_to_do[ds_uri]
      if resolved.nil? || resolved['error']
        result['errors'] << (resolved ? resolved['error'] : 'Digital Object was not resolved') # ES-05
        return result
      end
      result['digital_object_ref'] = resolved['ref']
      result['do_was_created'] = resolved['created']
      result['dspace_uri_written'] = ds_uri

      begin
        ao = @aspace.get_record(row['as_ref'])
      rescue AspaceNotFound
        result['errors'] << "Archival object #{row['as_ref']} was not found" # ES-04
        return result
      end
      already = Array(ao['instances']).any? { |i| i.dig('digital_object', 'ref') == resolved['ref'] }
      unless already
        ao['instances'] = Array(ao['instances']) + [{
          'jsonmodel_type' => 'instance', 'instance_type' => 'digital_object',
          'digital_object' => { 'ref' => resolved['ref'] }
        }]
        begin
          @aspace.save_record(row['as_ref'], ao)
        rescue AspaceWriteError, AspaceNotFound => e
          result['errors'] << "Instance link could not be saved: #{e.message}"
          return result
        end
      end
      result['as_uri_written'] = as_public_uri(@config['as_uri_source'] == 'archival_object' ? row['as_ref'] : resolved['ref'])
      result['status'] = 'linked'
      result
    end

    # One PATCH per distinct (DSpace item, AS URI). Fail-forward on error (ES-06).
    def patch_dspace(results, items)
      done = {}
      results.select { |r| r['status'] == 'linked' }.each do |r|
        key = [r['dspace_item_href'], r['as_uri_written']]
        if done.key?(key)
          r['warnings'].concat(done[key]) unless done[key].empty?
          next
        end
        info = items[r['dspace_item_href']]
        field = @config['as_uri_field']
        present = (info['item'].dig('metadata', field) || []).any? { |v| v['value'] == r['as_uri_written'] }
        warnings = []
        unless present
          begin
            @dspace.add_metadata_value(r['dspace_item_href'], field, r['as_uri_written'])
          rescue AuthError, UnavailableError, HttpError => e
            msg = "DSpace was not updated for item #{r['dspace_item_uuid']} (#{e.message}). " \
                  "The ArchivesSpace link to #{r['digital_object_ref']} was kept; add #{r['as_uri_written']} " \
                  "to #{field} in DSpace by hand."
            log(:error, "DSpace PATCH failed for #{r['dspace_item_href']} (AS #{r['digital_object_ref']}, " \
                        "#{r['as_ref']}): #{e.message}")
            warnings << msg
          end
        end
        done[key] = warnings
        r['warnings'].concat(warnings)
      end
    end

    def report(results, aborted: nil)
      {
        'repository_id' => @repo_id, 'host_ref' => @host_ref,
        'total' => results.length,
        'succeeded' => results.count { |r| r['status'] == 'linked' },
        'failed' => results.count { |r| r['status'] != 'linked' },
        'aborted' => aborted,
        'results' => results
      }
    end

    def as_public_uri(ref)
      base = @config['as_public_base_url'].to_s.sub(%r{/+\z}, '')
      base + ref
    end

    def first_value(item, key)
      v = (item.dig('metadata', key) || []).first
      v && v['value']
    end

    def log(level, msg)
      @logger.send(level, "[dspace_linking] #{msg}") if @logger
    end

    def blank?(v)
      v.nil? || v.to_s.strip.empty?
    end
  end
end
