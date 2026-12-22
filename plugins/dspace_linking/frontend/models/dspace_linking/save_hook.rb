module DspaceLinking
  # Runs LinkBatch when a Resource or Archival Object is saved with provisional
  # DSpace links. Wraps handle_crud's :on_valid so it runs only after ArchivesSpace
  # has saved the host record, and before the edit form is rendered again, so the
  # result shows in the usual save flash (no new warning UI, spec ES-06).
  module SaveHook
    HOSTS = { 'archival_objects' => 'archival_object', 'resources' => 'resource' }.freeze

    def handle_crud(opts)
      type = HOSTS[controller_name]
      rows = type && action_name == 'update' ? DspaceLinking::SaveHook.rows_from(params) : []
      if rows.empty? # BS-03: nothing provisional, nothing to do
        return super(opts)
      end
      original = opts[:on_valid]
      opts = opts.merge(:on_valid => lambda do |id|
        DspaceLinking::SaveHook.run(self, type, id, rows)
        original.call(id)
      end)
      super(opts)
    end

    # params[:dspace_linking][:links] => { "<ao uri>" => "/api/core/items/<uuid>" }
    def self.rows_from(params)
      links = params[:dspace_linking] && params[:dspace_linking][:links]
      return [] if links.nil?
      links = links.to_unsafe_h if links.respond_to?(:to_unsafe_h)
      links.map do |as_ref, href|
        next if href.to_s.strip.empty?
        next unless as_ref.to_s =~ %r{\A/repositories/\d+/archival_objects/\d+\z}
        next unless href.to_s =~ %r{\A/api/core/items/[0-9a-fA-F-]{36}\z}
        { 'as_ref' => as_ref.to_s, 'dspace_item_href' => href.to_s }
      end.compact
    end

    def self.run(controller, type, id, rows)
      repo_id = controller.session[:repo_id]
      config = Runtime.config_for(repo_id)
      return unless config.enabled?
      host_ref = "/repositories/#{repo_id}/#{type}s/#{id}"
      rows = rows.select { |r| r['as_ref'].start_with?("/repositories/#{repo_id}/") }
      report = LinkBatch.call(
        repo_id: repo_id, host_ref: host_ref, rows: rows,
        dspace: Runtime.client(controller.session[:session], config),
        aspace: AspaceGateway.new, config: config, logger: Runtime.logger
      )
      Runtime.logger&.info("[dspace_linking] #{host_ref}: #{report['succeeded']}/#{report['total']} linked")
      t = ->(key, **o) { I18n.t(key, **o) }
      FlashReport.messages(report, t).each { |k, v| controller.flash.now[k] = v }
    rescue StandardError => e
      # Never fail or undo the host-record save because of this plugin.
      Runtime.logger&.error("[dspace_linking] save hook failed: #{e.class}: #{e.message}")
      controller.flash.now[:warning] = I18n.t('plugins.dspace_linking.messages.aborted', reason: e.class.name)
    end
  end
end
