# DSpace Linking (spec A1-2 v0.8): link ArchivesSpace archival objects to DSpace items.
# Unofficial pre-bid prototype by TechTose. Fictional data. Not affiliated with or
# endorsed by Lyrasis, ArchivesSpace, DSpace or VIVO.
models = File.join(File.dirname(__FILE__), 'models', 'dspace_linking')
%w[errors config net_http_transport search_result dspace_client link_batch flash_report
   aspace_gateway client_pool runtime save_hook].each { |f| require File.join(models, f) }

ArchivesSpace::Application.extend_aspace_routes(File.join(File.dirname(__FILE__), 'routes.rb'))

Rails.application.config.after_initialize do
  require File.join(models, 'section')
  Plugins.register_plugin_section(
    DspaceLinking::Section.new('dspace_linking', 'dspace_linking', %w[resource archival_object],
                               :sidebar_label => I18n.t('plugins.dspace_linking.section'))
  )
end

Rails.application.config.to_prepare do
  ApplicationController.prepend(DspaceLinking::SaveHook) unless ApplicationController < DspaceLinking::SaveHook
end
