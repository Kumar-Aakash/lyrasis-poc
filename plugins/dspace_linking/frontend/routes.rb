ArchivesSpace::Application.routes.draw do
  [AppConfig[:frontend_proxy_prefix], AppConfig[:frontend_prefix]].uniq.each do |prefix|
    scope prefix do
      match('/plugins/dspace_linking/search' => 'dspace_linking#search', :via => [:get])
      match('/plugins/dspace_linking/collections' => 'dspace_linking#collections', :via => [:get])
    end
  end
end
