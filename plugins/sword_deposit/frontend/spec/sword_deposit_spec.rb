require_relative 'spec_helper'

# Names start with the scenario ID from TechSpec A3-4 v0.12.
describe 'SWORD Deposit, Mode A' do
  describe 'BS04 staff user deposits a single file' do
    it 'BS04 deposits one file in three SWORD 2.0 requests and returns the public item URL' do
      t = fake_server
      r = deposit(service_for(t))
      expect(t.calls.map { |c| c[:method] }).to eq(%i[post post post])
      expect(r['file_uri']).to eq('http://localhost:4000/handle/123456789/24')
      expect(r['identifier']).to eq(r['file_uri'])
      expect(r['filename']).to eq('notebook_scan.pdf')
    end

    it 'BS04 sends the host record Dublin Core in an Atom entry, then the file to the EM-IRI' do
      t = fake_server
      deposit(service_for(t))
      entry, media, done = t.calls
      expect(entry[:headers]['In-Progress']).to eq('true')
      expect(entry[:body]).to include('<dcterms:title>Field notebooks (fictional)</dcterms:title>')
      expect(entry[:body]).to include('<dcterms:creator>Rao, Meera (fictional)</dcterms:creator>')
      expect(entry[:body]).not_to include('Not a creator')
      expect(entry[:body]).to include('<dcterms:identifier>http://localhost:8082/repositories/2/archival_objects/5</dcterms:identifier>')
      expect(media[:url]).to end_with('/edit-media/11111111-2222-3333-4444-555555555555')
      expect(media[:headers]['Packaging']).to eq('http://purl.org/net/sword/package/Binary')
      expect(media[:headers]['Content-Disposition']).to eq('attachment; filename=notebook_scan.pdf')
      expect(media[:headers]['Content-MD5']).to match(/\A\h{32}\z/)
      expect(media[:body]).to eq('%PDF-1.4 fake')
      expect(done[:headers]['In-Progress']).to eq('false')
    end

    it 'BS04 follows DSpace links from inside Docker by rewriting the public server URL' do
      t = fake_server
      deposit(service_for(t))
      expect(t.calls.map { |c| c[:url] }).to all(start_with(SwordSpecSupport::INT))
      # DSpace rejects IRIs that are not on its own host (BadUrl), so the Host header stays public.
      expect(t.calls.map { |c| c[:headers]['Host'] }).to all(eq('localhost:8080'))
    end

    it 'BS04 maps the host record to the minimal Dublin Core set and omits absent values' do
      dc = SwordDeposit::HostRecordDcMapper.from(host_record, as_public_base_url: 'http://localhost:8082/')
      expect(dc).to eq(
        'dc:title' => 'Field notebooks (fictional)', 'dc:creator' => ['Rao, Meera (fictional)'],
        'dc:date' => ['1962-1968', '1970/1971'], 'dc:description' => ['Notebooks from survey trips.'],
        'dc:subject' => ['River ecology (fictional demo)'],
        'dc:identifier' => ['http://localhost:8082/repositories/2/archival_objects/5']
      )
      bare = SwordDeposit::HostRecordDcMapper.from({ 'title' => 'Box 1', 'uri' => '/repositories/2/resources/1' })
      expect(bare).to eq('dc:title' => 'Box 1')
    end

    it 'BS04 uses the only collection when there is one and no default' do
      t = fake_server(hrefs: [SwordSpecSupport::COL3])
      deposit(service_for(t), collection_href: '')
      expect(t.calls[1][:url]).to end_with('/swordv2/collection/123456789/3')
    end

    it 'BS04 asks for a collection when there are several and no default' do
      t = fake_server
      expect { deposit(service_for(t), collection_href: '') }
        .to raise_error(SwordDeposit::ValidationError) { |e| expect(e.code).to eq(:collection_required) }
      expect(t.calls.map { |c| c[:method] }).to eq([:get])
    end

    it 'BS04 refuses a collection on any other server, with no request sent' do
      t = fake_server
      expect { deposit(service_for(t), collection_href: 'http://elsewhere.example/swordv2/collection/1') }
        .to raise_error(SwordDeposit::ValidationError) { |e| expect(e.code).to eq(:bad_collection) }
      expect(t.calls).to be_empty
    end

    it 'BS04 checks size and type before sending and falls back to the file extension' do
      t = fake_server
      svc = service_for(t)
      expect { deposit(svc, bytes: 'x' * (1024 * 1024 + 1)) }.to raise_error(SwordDeposit::ValidationError, /larger/)
      expect { deposit(svc, filename: 'a.exe', content_type: 'application/x-msdownload') }
        .to raise_error(SwordDeposit::ValidationError) { |e| expect(e.code).to eq(:unsupported_format) }
      expect(t.calls).to be_empty
      deposit(svc, filename: 'scan.pdf', content_type: 'application/octet-stream')
      expect(t.calls[1][:headers]['Content-Type']).to eq('application/pdf')
    end

    it 'BS04 lists collections from the Service Document' do
      t = fake_server
      cols = service_for(t).collections
      expect(t.calls.first[:headers]['Host']).to eq('localhost:8080')
      expect(cols.map(&:title)).to eq(['Collection 1', 'Collection 2'])
      expect(cols.first.href).to eq(SwordSpecSupport::COL2)
    end

    it 'BS04 with metadata off sends the file alone to the Collection IRI' do
      t = fake_server
      r = deposit(service_for(t, sd_config('send_metadata' => false)), host_record: host_record('title' => nil))
      expect(t.calls.size).to eq(1)
      expect(t.calls.first[:headers]['In-Progress']).to eq('false')
      expect(r['file_uri']).to eq('http://localhost:4000/handle/123456789/24')
    end
  end

  describe 'ES01 SWORD not configured' do
    it 'ES01 refuses to deposit or list collections when the repository is not configured' do
      t = fake_server
      [sd_config('enabled' => false), sd_config('service_document_url' => nil), sd_config('username' => '')].each do |cfg|
        svc = service_for(t, cfg)
        expect { deposit(svc) }.to raise_error(SwordDeposit::NotConfigured)
        expect { svc.collections }.to raise_error(SwordDeposit::NotConfigured)
      end
      expect(t.calls).to be_empty
    end
  end

  describe 'ES02 endpoint HTTP 4xx/5xx' do
    it 'ES02 reports the HTTP status, logs the full SWORD error body and returns no file_uri' do
      body = '<sword:error xmlns:sword="http://purl.org/net/sword/">No such collection</sword:error>'
      log = StringIO.new
      t = fake_server(entry: [404, {}, body])
      expect { deposit(service_for(t, sd_config, log)) }
        .to raise_error(SwordDeposit::DepositError) { |e| expect(e.status).to eq(404) }
      expect(log.string).to include('No such collection').and include('"http_status":404').and include('archivist')
    end

    it 'ES02 deletes the half-made item when the file upload fails' do
      t = fake_server(media: [500, {}, 'disk full'])
      expect { deposit(service_for(t)) }.to raise_error(SwordDeposit::DepositError)
      expect(t.calls.last[:method]).to eq(:delete)
      expect(t.calls.last[:url]).to end_with('/swordv2/edit/11111111-2222-3333-4444-555555555555')
    end

    it 'ES02 treats a deposit with no public URL yet (review workflow) as not finished' do
      t = fake_server(complete: [200, {}, receipt_xml('x', 'http://localhost:4000/workspaceitems/9/edit')])
      expect { deposit(service_for(t)) }.to raise_error(SwordDeposit::DepositError, /HTTP 202/)
    end

    it 'ES02 maps an unreachable endpoint to UnavailableError' do
      t = SwordSpecSupport::FakeTransport.new { raise SwordDeposit::UnavailableError, 'down' }
      expect { deposit(service_for(t)) }.to raise_error(SwordDeposit::UnavailableError)
    end
  end

  describe 'ES03 authentication failure' do
    [401, 403].each do |code|
      it "ES03 stops at HTTP #{code} and never logs the password" do
        log = StringIO.new
        t = fake_server(entry: [code, {}, 'denied'])
        expect { deposit(service_for(t, sd_config, log)) }
          .to raise_error(SwordDeposit::AuthError) { |e| expect(e.status).to eq(code) }
        expect(t.calls.size).to eq(1)
        expect(log.string).not_to include(SwordSpecSupport::SECRET)
        expect(log.string).not_to include('Authorization')
        expect(log.string).to include('AuthError')
      end
    end

    it 'ES03 keeps the password out of the safe config view' do
      expect(sd_config.to_safe_h.values.join).not_to include(SwordSpecSupport::SECRET)
    end
  end

  describe 'ES04 missing required metadata' do
    it 'ES04 blocks a host record with no title before any SWORD request' do
      t = fake_server
      [nil, '', '  ', '<emph></emph>'].each do |title|
        expect { deposit(service_for(t), host_record: host_record('title' => title)) }
          .to raise_error(SwordDeposit::ValidationError) { |e| expect(e.code).to eq(:missing_title) }
      end
      expect(t.calls).to be_empty
    end
  end

  describe 'adapter interface (SWORD 2.0 now, 3.0 later)' do
    it 'picks the 2.0 client by default and has a 3.0 placeholder' do
      expect(SwordDeposit::SwordAdapterFactory.for(sd_config)).to be_a(SwordDeposit::SwordV2ClientAdapter)
      v3 = SwordDeposit::SwordAdapterFactory.for(sd_config('protocol_version' => '3.0'))
      expect(v3).to be_a(SwordDeposit::SwordProtocolAdapter)
      expect { v3.service_document }.to raise_error(NotImplementedError)
      expect { SwordDeposit::SwordAdapterFactory.for(sd_config('protocol_version' => '9')) }.to raise_error(ArgumentError)
    end

    it 'keeps file names plain for the Content-Disposition header' do
      expect(SwordDeposit::DepositPackage.safe_filename('C:\\scans\\Box 1 "draft".pdf')).to eq('Box_1_draft_.pdf')
      expect(SwordDeposit::DepositPackage.safe_filename('../../etc/passwd')).to eq('passwd')
      expect(SwordDeposit::DepositPackage.safe_filename('')).to eq('upload.bin')
    end
  end
end
