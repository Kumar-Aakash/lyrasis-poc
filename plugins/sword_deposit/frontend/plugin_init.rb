# SWORD Deposit (spec A3-4 v0.12), Mode A: "Upload File Version" in the Create Digital
# Object form opened from a Resource or Archival Object. One file, SWORD 2.0.
# Unofficial pre-bid prototype by TechTose. Fictional data. Not affiliated with or
# endorsed by Lyrasis, ArchivesSpace, DSpace or VIVO.
models = File.join(File.dirname(__FILE__), 'models', 'sword_deposit')
%w[errors config net_http_transport deposit_result xml_reader sword_protocol_adapter sword_v2_client_adapter
   sword_v3_client_adapter sword_adapter_factory host_record_dc_mapper deposit_package audit_log
   sword_deposit_service runtime].each { |f| require File.join(models, f) }

ArchivesSpace::Application.extend_aspace_routes(File.join(File.dirname(__FILE__), 'routes.rb'))
