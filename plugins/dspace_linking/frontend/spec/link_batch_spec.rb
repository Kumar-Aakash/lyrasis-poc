require_relative 'spec_helper'

# Acceptance tests for TechSpec A1-2 v0.8 "Save and bidirectional link" and the
# API-level error scenarios. Each example starts with its spec scenario ID.
describe 'DspaceLinking::LinkBatch' do
  U1 = '11111111-1111-1111-1111-111111111111'.freeze
  U2 = '22222222-2222-2222-2222-222222222222'.freeze
  AO5 = '/repositories/2/archival_objects/5'.freeze
  AO6 = '/repositories/2/archival_objects/6'.freeze

  let(:log) { StringIO.new }
  let(:logger) { Logger.new(log) }
  let(:dspace) { SpecSupport::FakeDspace.new(U1 => item(U1, 'Rao field notebooks, 1962-1968', '123456789/14'),
                                             U2 => item(U2, 'Rao maps and survey sketches', '123456789/18')) }
  let(:aspace) do
    SpecSupport::FakeAspace.new(AO5 => { 'uri' => AO5, 'title' => 'Field notebooks', 'instances' => [] },
                                AO6 => { 'uri' => AO6, 'title' => 'Narmada survey photographs', 'instances' => [] })
  end

  def run(rows, cfg = config)
    DspaceLinking::LinkBatch.call(repo_id: 2, host_ref: '/repositories/2/archival_objects/4', rows: rows,
                                  dspace: dspace, aspace: aspace, config: cfg, logger: logger)
  end

  def row(ao, uuid)
    { 'as_ref' => ao, 'dspace_item_href' => "/api/core/items/#{uuid}" }
  end

  it 'BS-03 save with no provisional links makes no ArchivesSpace or DSpace writes' do
    report = run([])
    expect(report['total']).to eq(0)
    expect(aspace.writes).to eq(0)
    expect(dspace.reads).to be_empty
    expect(dspace.patches).to be_empty
  end

  it 'BS-09 creates a Digital Object with Identifier and File Version both set to the DSpace public URI' do
    report = run([row(AO5, U1)])
    uri, rec = aspace.created.first
    expect(rec['digital_object_id']).to eq('http://localhost:4000/handle/123456789/14')
    expect(rec['file_versions'].first['file_uri']).to eq('http://localhost:4000/handle/123456789/14')
    expect(rec['title']).to eq('Rao field notebooks, 1962-1968')
    expect(aspace.records[AO5]['instances'].first['digital_object']['ref']).to eq(uri)
    expect(report['results'].first).to include('status' => 'linked', 'do_was_created' => true)
  end

  it 'G-27 copies 3-letter dc.language.iso codes and skips 2-letter ones' do
    dspace.items[U1]['metadata']['dc.language.iso'] = [{ 'value' => 'en' }, { 'value' => 'HIN' }]
    run([row(AO5, U1)])
    _uri, rec = aspace.created.first
    expect(rec['lang_materials'].map { |l| l['language_and_script']['language'] }).to eq(['hin'])
  end

  it 'G-27 creates the Digital Object without a language when only 2-letter codes exist' do
    dspace.items[U1]['metadata']['dc.language.iso'] = [{ 'value' => 'en' }]
    report = run([row(AO5, U1)])
    _uri, rec = aspace.created.first
    expect(rec).not_to have_key('lang_materials')
    expect(report['results'].first).to include('status' => 'linked')
  end

  it 'BS-09 writes the ArchivesSpace public Digital Object URI to the configured DSpace field' do
    run([row(AO5, U1)])
    path, field, value = dspace.patches.first
    expect(path).to eq("/api/core/items/#{U1}")
    expect(field).to eq('dc.identifier.uri')
    expect(value).to match(%r{\Ahttp://localhost:8082/repositories/2/digital_objects/\d+\z})
  end

  it 'BS-09 reuses an existing Digital Object link-only, without refreshing title or File Versions' do
    aspace.instance_variable_get(:@existing)['http://localhost:4000/handle/123456789/14'] = '/repositories/2/digital_objects/7'
    report = run([row(AO5, U1)])
    expect(aspace.created).to be_empty
    expect(aspace.saved.map(&:first)).to eq([AO5])
    expect(report['results'].first).to include('digital_object_ref' => '/repositories/2/digital_objects/7', 'do_was_created' => false)
  end

  it 'BS-09 with as_uri_source archival_object writes each child archival object URI' do
    run([row(AO5, U1), row(AO6, U1)], config('as_uri_source' => 'archival_object'))
    expect(dspace.patches.map(&:last)).to eq(["http://localhost:8082#{AO5}", "http://localhost:8082#{AO6}"])
  end

  it 'BS-09 skips the DSpace PATCH when the item already holds that ArchivesSpace URI' do
    first = run([row(AO5, U1)])
    written = first['results'].first['as_uri_written']
    dspace.instance_variable_get(:@items)[U1]['metadata']['dc.identifier.uri'] = [{ 'value' => written }]
    dspace.patches.clear
    run([row(AO5, U1)])
    expect(dspace.patches).to be_empty
  end

  it 'ES-01 DSpace auth failure aborts LinkBatch with no ArchivesSpace mutations' do
    dspace.read_error = DspaceLinking::AuthError.new('DSpace rejected the service account')
    report = run([row(AO5, U1), row(AO6, U2)])
    expect(report['aborted']).to match(/rejected/)
    expect(aspace.writes).to eq(0)
    expect(dspace.patches).to be_empty
  end

  it 'ES-04 a missing child archival object (404) is skipped and recorded for that entry' do
    report = run([row('/repositories/2/archival_objects/999', U2), row(AO5, U1)])
    missing, ok = report['results']
    expect(missing['status']).to eq('failed')
    expect(missing['errors'].join).to match(/not found/)
    expect(ok['status']).to eq('linked')
  end

  it 'ES-05 a failed Digital Object create skips the instance links and the DSpace PATCH for that URI' do
    aspace.create_error = true
    report = run([row(AO5, U1), row(AO6, U1)])
    expect(report['failed']).to eq(2)
    expect(aspace.saved).to be_empty
    expect(dspace.patches).to be_empty
    expect(report['results'].first['errors'].join).to match(/could not be created/)
  end

  it 'ES-06 keeps the ArchivesSpace link when DSpace PATCH fails' do
    dspace.patch_error = DspaceLinking::HttpError.new(403, 'Forbidden', 'DSpace PATCH answered HTTP 403')
    report = run([row(AO5, U1)])
    r = report['results'].first
    expect(r['status']).to eq('linked')
    expect(aspace.created.length).to eq(1)
    expect(aspace.records[AO5]['instances'].length).to eq(1) # no rollback
    expect(r['warnings'].join).to match(/was kept/)
    expect(log.string).to match(/ERROR.*DSpace PATCH failed/)
  end

  it 'ES-06 surfaces the PATCH failure as a save warning through the existing flash keys' do
    dspace.patch_error = DspaceLinking::HttpError.new(403, 'Forbidden', 'DSpace PATCH answered HTTP 403')
    report = run([row(AO5, U1)])
    t = ->(key, **o) { "#{key} #{o.inspect}" }
    msgs = DspaceLinking::FlashReport.messages(report, t)
    expect(msgs.keys).to contain_exactly(:info, :warning)
    expect(msgs[:warning]).to match(/was kept/)
  end

  it 'ES-07 the same DSpace item on two children gives one Digital Object and two instance links' do
    report = run([row(AO5, U1), row(AO6, U1)])
    expect(aspace.created.length).to eq(1)
    do_uri = aspace.created.first.first
    expect(aspace.records[AO5]['instances'].first['digital_object']['ref']).to eq(do_uri)
    expect(aspace.records[AO6]['instances'].first['digital_object']['ref']).to eq(do_uri)
    expect(dspace.patches.length).to eq(1)
    expect(report['succeeded']).to eq(2)
  end

  it 'does not add a second identical instance when the link already exists' do
    run([row(AO5, U1)])
    run([row(AO5, U1)])
    expect(aspace.records[AO5]['instances'].length).to eq(1)
  end
end
