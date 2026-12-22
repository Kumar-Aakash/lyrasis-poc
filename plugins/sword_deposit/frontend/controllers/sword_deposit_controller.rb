# Endpoints behind the "Upload File Version" button. The browser never sees the SWORD
# credentials: it sends the file here and gets back the public item URL.
class SwordDepositController < ApplicationController
  set_access_control 'update_digital_object_record' => [:status, :deposit]

  HOST_REF = %r{\A/repositories/(\d+)/(archival_objects|resources)/\d+\z}.freeze

  # Whether the button is live, and the collections to offer (ES01, BS-01 validation).
  def status
    cfg = sd_config
    return render(:json => disabled('not_configured')) unless cfg.enabled?
    cols = SwordDeposit::Runtime.collections(cfg)
    render :json => {
      :enabled => true,
      :collections => cols.map(&:to_h_json),
      :default_collection_href => cfg['default_collection_href'],
      :accepted_formats => cfg.accepted_formats,
      :accept => accept_attribute(cfg),
      :max_file_size_mb => cfg['max_file_size_mb'].to_i
    }
  rescue SwordDeposit::AuthError
    render :json => disabled('auth_failed')
  rescue SwordDeposit::Error, NotImplementedError => e
    Rails.logger.error("[sword_deposit] service document: #{e.class}: #{e.message}")
    render :json => disabled('unavailable')
  end

  # POST multipart: file, host_ref, collection_href. Mode A: no ArchivesSpace write.
  def deposit
    host_ref = params[:host_ref].to_s
    m = HOST_REF.match(host_ref)
    if m.nil? || m[1].to_i != session[:repo_id].to_i
      return fail_with(:bad_request, 'bad_host', 400)
    end
    upload = params[:file]
    return fail_with(:no_file, 'no_file', 400) unless upload.respond_to?(:read)

    cfg = sd_config
    record = SwordDeposit::Runtime.host_record(host_ref)
    result = SwordDeposit::Runtime.service(cfg).deposit_entry(
      filename: upload.original_filename, content_type: upload.content_type, bytes: upload.read,
      host_record: record, collection_href: params[:collection_href], user: session[:user]
    )
    render :json => result.merge('status' => 'ok')
  rescue SwordDeposit::NotConfigured
    fail_with(:not_configured, 'not_configured', 409)
  rescue SwordDeposit::ValidationError => e
    fail_with(e.code, validation_key(e.code), 422, :max => cfg && cfg['max_file_size_mb'])
  rescue SwordDeposit::AuthError
    fail_with(:auth_failed, 'auth_failed', 502)
  rescue SwordDeposit::DepositError => e
    fail_with(:deposit_failed, 'deposit_failed', 502, :status => e.status, :retry => true)
  rescue SwordDeposit::UnavailableError
    fail_with(:unavailable, 'unavailable', 502, :retry => true)
  end

  private

  def sd_config
    @sd_config ||= SwordDeposit::Runtime.config_for(session[:repo_id])
  end

  def disabled(reason)
    { :enabled => false, :reason => reason, :message => I18n.t("plugins.sword_deposit.messages.#{reason}") }
  end

  def fail_with(code, key, http_status, opts = {})
    retry_ok = opts.delete(:retry) || false
    render :status => http_status, :json => {
      'status' => 'error', 'code' => code.to_s, 'retry' => retry_ok,
      'error' => I18n.t("plugins.sword_deposit.messages.#{key}", **opts)
    }
  end

  def validation_key(code)
    %w[missing_title too_large unsupported_format collection_required bad_collection no_file].include?(code.to_s) ? code.to_s : 'bad_request'
  end

  # The file picker's accept attribute, from accepted_formats (spec A3-4, Mode A).
  def accept_attribute(cfg)
    exts = SwordDeposit::SwordDepositService::MIME_BY_EXT.select { |_, mime| cfg.accepted_formats.include?(mime) }.keys
    (cfg.accepted_formats + exts).join(',')
  end
end
