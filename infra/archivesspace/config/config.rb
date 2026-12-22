# ArchivesSpace 4.2.1 config for the LOCAL proof of concept only.
# Every secret comes from the environment (see .env, created by `make env`); nothing is hard-coded.

db_password = ENV.fetch('ASPACE_DB_PASSWORD')
AppConfig[:db_url] = "jdbc:mysql://aspacedb:3306/archivesspace?useUnicode=true&characterEncoding=UTF-8&user=as&password=#{db_password}&useSSL=false&allowPublicKeyRetrieval=true"
AppConfig[:solr_url] = 'http://aspacesolr:8983/solr/archivesspace'

AppConfig[:frontend_proxy_url] = 'http://localhost:8081'
AppConfig[:public_proxy_url]   = 'http://localhost:8082'
AppConfig[:backend_proxy_url]  = 'http://localhost:8089'

AppConfig[:plugins] = ['local', 'lcnaf', 'lyrasis_poc_theme', 'dspace_linking', 'sword_deposit']

# -------------------------------------------------------------------------
# Package A: DSpace Linking (TechSpec A1-2 v0.8, "Configuration (minimum)").
# The spec stores this per repository through a new admin screen (BS-01).
# For the POC it is read here and keyed by repository code; "*" = any repository.
# -------------------------------------------------------------------------
AppConfig[:dspace_linking] = {
  '*' => {
    'enabled'            => true,
    'display_name'       => 'Rao Demo DSpace',
    'base_url'           => ENV.fetch('DSPACE_BASE_URL', 'http://dspace:8080/server'),
    # How DSpace describes itself in its own links (dspace.server.url). Links that start with
    # this are rewritten to base_url, so the plugin can follow HAL links from inside Docker.
    'public_server_url'  => ENV.fetch('DSPACE_PUBLIC_SERVER_URL', 'http://localhost:8080/server'),
    'ui_url'             => ENV.fetch('DSPACE_UI_URL', 'http://localhost:4000'),
    'service_user'       => ENV['DSPACE_SERVICE_USER'],
    'service_password'   => ENV['DSPACE_SERVICE_PASSWORD'],
    'as_uri_field'       => 'dc.identifier.uri',
    'as_uri_source'      => 'digital_object',     # or 'archival_object'
    'max_results'        => 10,
    'debounce_ms'        => 300,
    'as_public_base_url' => 'http://localhost:8082',
    'publish_digital_objects' => true,
  }
}

# -------------------------------------------------------------------------
# Package B: SWORD deposit (TechSpec A3-4 v0.12). POC: Mode A, one file.
# -------------------------------------------------------------------------
AppConfig[:sword_deposit] = {
  '*' => {
    'enabled'                => true,
    'protocol_version'       => '2.0',
    'service_document_url'   => ENV.fetch('SWORD_SERVICE_DOCUMENT_URL', 'http://dspace:8080/server/swordv2/servicedocument'),
    'public_server_url'      => ENV.fetch('DSPACE_PUBLIC_SERVER_URL', 'http://localhost:8080/server'),
    'internal_server_url'    => ENV.fetch('DSPACE_BASE_URL', 'http://dspace:8080/server'),
    'username'               => ENV['DSPACE_SERVICE_USER'],
    'password'               => ENV['DSPACE_SERVICE_PASSWORD'],
    'default_collection_href'=> nil,               # nil = first collection in the Service Document
    'accepted_formats'       => %w[application/pdf image/jpeg image/png image/tiff application/zip text/plain],
    'max_file_size_mb'       => 50,
    'timeout_seconds'        => 60,
    'send_metadata'          => true,
    'as_public_base_url'     => 'http://localhost:8082',   # PUI base, sent as dc:identifier
  }
}
