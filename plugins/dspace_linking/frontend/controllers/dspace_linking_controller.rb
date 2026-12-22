# JSON proxy from the staff interface to DSpace search, so the browser never sees the
# service account or its token (spec A1-2 Mode A typeahead and Mode B search).
class DspaceLinkingController < ApplicationController
  set_access_control 'update_resource_record' => [:search, :collections]

  def search
    q = params[:q].to_s.strip
    scope = params[:scope].to_s.strip
    if params[:mode] == 'collection' && scope.empty?
      # ES-03: Mode B search without a collection makes no DSpace call.
      return render(:json => { :error => I18n.t('plugins.dspace_linking.messages.collection_required') }, :status => 422)
    end
    return render(:json => { :results => [] }) if q.empty?
    results = client.search_items(q, scope: scope.empty? ? nil : scope)
    render :json => { :results => results }
  rescue DspaceLinking::Error => e
    dspace_error(e)
  end

  def collections
    render :json => { :collections => client.collections }
  rescue DspaceLinking::Error => e
    dspace_error(e)
  end

  private

  def dl_config
    @dl_config ||= DspaceLinking::Runtime.config_for(session[:repo_id])
  end

  def client
    raise DspaceLinking::Error, 'DSpace linking is not enabled' unless dl_config.enabled?
    DspaceLinking::Runtime.client(session[:session], dl_config)
  end

  def dspace_error(e)
    Rails.logger.error("[dspace_linking] #{e.class}: #{e.message}")
    key = e.is_a?(DspaceLinking::AuthError) ? 'auth_failed' : 'dspace_unavailable'
    render :json => { :error => I18n.t("plugins.dspace_linking.messages.#{key}") }, :status => 502
  end
end
