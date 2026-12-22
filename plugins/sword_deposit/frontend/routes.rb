ArchivesSpace::Application.routes.draw do
  [AppConfig[:frontend_proxy_prefix], AppConfig[:frontend_prefix]].uniq.each do |prefix|
    scope prefix do
      match('/plugins/sword_deposit/status' => 'sword_deposit#status', :via => [:get])
      match('/plugins/sword_deposit/deposit' => 'sword_deposit#deposit', :via => [:post])
    end
  end
end
