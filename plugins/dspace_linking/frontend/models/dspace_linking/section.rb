module DspaceLinking
  # Renders the "DSpace Linking" section at the end of the Resource and Archival Object
  # edit forms (inside the form, so the provisional links are posted with Save).
  class Section < Plugins::AbstractPluginSection
    def render_edit(view_context, record, form_context)
      repo_id = view_context.session[:repo_id]
      config = Runtime.config_for(repo_id)
      return '' unless config.enabled?
      return '' if record['uri'].to_s.empty? # new, unsaved record: no children yet
      view_context.render_aspace_partial(
        :partial => 'dspace_linking/section',
        :locals => { :record => record, :config => config,
                     :children => Runtime.children_of(record),
                     :section_id => build_section_id(record['jsonmodel_type']) }
      )
    end

    def render_readonly(view_context, record, form_context)
      ''
    end

    def supports?(record, mode)
      mode == :edit && @jsonmodel_types.include?(record['jsonmodel_type'])
    end
  end
end
