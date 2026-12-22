require_relative 'spec_helper'

# TechSpec A1-2 v0.8: session bootstrap, token refresh, search extraction.
describe 'DspaceLinking::DspaceClient' do
  def search_body(objects)
    { '_embedded' => { 'searchResult' => { '_embedded' => { 'objects' => objects } } } }
  end

  def hit(uuid, name, handle)
    { '_links' => { 'indexableObject' => { 'href' => "http://localhost:8080/server/api/core/items/#{uuid}" } },
      '_embedded' => { 'indexableObject' => { 'uuid' => uuid, 'name' => name, 'handle' => handle, 'type' => 'item',
                                              'metadata' => { 'dc.date.issued' => [{ 'value' => '1968' }] } } } }
  end

  let(:logins) { [] }
  let(:transport) do
    SpecSupport::FakeTransport.new do |method, url, headers, _body|
      case url
      when %r{/api/security/csrf\z} then [204, { 'DSPACE-XSRF-TOKEN' => 'csrf-1', 'Set-Cookie' => 'DSPACE-XSRF-COOKIE=csrf-1; Path=/server' }, '']
      when %r{/api/authn/login\z}
        logins << headers
        [200, { 'Authorization' => "Bearer jwt-#{logins.length}", 'DSPACE-XSRF-TOKEN' => 'csrf-2' }, '']
      when /search\/objects/
        if url.include?('query=nothing')
          [200, {}, search_body([])]
        else
          [200, { 'DSPACE-XSRF-TOKEN' => 'csrf-3' }, search_body([hit('77a15846-0832-4695-8b7c-d525ac45bf39', 'Rao field notebooks, 1962-1968', '123456789/14')])]
        end
      else [404, {}, '{}']
      end
    end
  end
  let(:client) { DspaceLinking::DspaceClient.new(config, transport: transport) }

  it 'BS-10 first DSpace call in a session gets a CSRF token and logs in before searching' do
    client.search_items('notebooks')
    urls = transport.calls.map { |c| c[:url].sub(SpecSupport::BASE, '') }
    expect(urls[0]).to eq('/api/security/csrf')
    expect(urls[1]).to eq('/api/authn/login')
    expect(urls[2]).to start_with('/api/discover/search/objects?')
    expect(logins.first['X-XSRF-TOKEN']).to eq('csrf-1')
    expect(transport.calls[2][:headers]['Authorization']).to eq('Bearer jwt-1')
  end

  it 'BS-10 later calls reuse the session and send the refreshed DSPACE-XSRF-TOKEN' do
    client.search_items('notebooks')
    client.search_items('letters')
    expect(logins.length).to eq(1)
    expect(transport.calls.last[:headers]['X-XSRF-TOKEN']).to eq('csrf-3')
  end

  it 'BS-04 Mode A searches items with dsoType=item, the typed text and top N' do
    client.search_items('notebooks')
    url = transport.calls.last[:url]
    expect(url).to include('dsoType=item', 'query=notebooks', 'size=10', 'page=0')
    expect(url).not_to include('scope=')
  end

  it 'BS-07 Mode B searches items inside the chosen collection scope' do
    client.search_items('notebooks', scope: 'f9e663bb-5397-446f-a48c-3c2a2d20d2e6')
    expect(transport.calls.last[:url]).to include('scope=f9e663bb-5397-446f-a48c-3c2a2d20d2e6', 'dsoType=item')
  end

  it 'BS-04 extracts SearchResultItem fields and keeps only the /api path of the link' do
    r = client.search_items('notebooks').first
    expect(r).to include('dspace_item_uuid' => '77a15846-0832-4695-8b7c-d525ac45bf39',
                         'dspace_item_href' => '/api/core/items/77a15846-0832-4695-8b7c-d525ac45bf39',
                         'name' => 'Rao field notebooks, 1962-1968', 'handle' => '123456789/14', 'date' => '1968')
  end

  it 'ES-02 a search with no results returns an empty list' do
    expect(client.search_items('nothing')).to eq([])
  end

  it 'ES-01 a 401 that survives one fresh login raises AuthError' do
    t = SpecSupport::FakeTransport.new do |_m, url, _h, _b|
      case url
      when /csrf/ then [204, { 'DSPACE-XSRF-TOKEN' => 'c' }, '']
      when /login/ then [200, { 'Authorization' => 'Bearer old' }, '']
      else [401, {}, '{}']
      end
    end
    c = DspaceLinking::DspaceClient.new(config, transport: t)
    expect { c.search_items('x') }.to raise_error(DspaceLinking::AuthError)
    expect(t.calls.count { |x| x[:url].end_with?('/api/authn/login') }).to eq(2)
  end

  it 'ES-01 a rejected service account login raises AuthError' do
    t = SpecSupport::FakeTransport.new do |_m, url, _h, _b|
      url =~ /csrf/ ? [204, { 'DSPACE-XSRF-TOKEN' => 'c' }, ''] : [401, {}, '{}']
    end
    expect { DspaceLinking::DspaceClient.new(config, transport: t).search_items('x') }.to raise_error(DspaceLinking::AuthError)
  end

  it 'builds the public item URI from the UI base and the handle' do
    expect(client.public_item_uri('handle' => '123456789/14')).to eq('http://localhost:4000/handle/123456789/14')
  end

  it 'never puts the service password in a URL or header' do
    client.search_items('notebooks')
    transport.calls.each do |c|
      expect(c[:url]).not_to include('not-a-real-secret')
      expect(c[:headers].values.join).not_to include('not-a-real-secret')
    end
  end

  it 'rewrites public DSpace links to the internal base URL (split horizon)' do
    expect(client.item_path('http://localhost:8080/server/api/core/items/abc')).to eq('/api/core/items/abc')
  end
end
