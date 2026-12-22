#!/usr/bin/env python3
"""Package B live acceptance run (TechSpec A3-4 v0.12, Mode A) against the LOCAL Docker
stack: ArchivesSpace 4.2.1 staff UI + DSpace 9.5 SWORD 2.0 and REST.

It sends the same requests the browser sends: the file to /plugins/sword_deposit/deposit,
then the Create Digital Object form with the returned URL, then the Archival Object save
with the new instance ("Create and Link"). The browser-side JavaScript that fills the
form is not run here. Leaves no test data behind unless --keep is given.
Needs: make up seed. Standard library only."""
import json, os, re, sys, time
sys.path.insert(0, os.path.dirname(__file__))
from aspace_ui import StaffUI, BackendAPI, multipart, FormGrabber
from dspace_rest import DSpaceREST
from checks import Checks

env = os.environ
KEEP = '--keep' in sys.argv
ui = StaffUI().login(env.get('ASPACE_ADMIN_USER', 'admin'), env.get('ASPACE_ADMIN_PASSWORD', 'admin'), 2)
api = BackendAPI().login(env.get('ASPACE_ADMIN_USER', 'admin'), env.get('ASPACE_ADMIN_PASSWORD', 'admin'))
ds = DSpaceREST().login(env['DSPACE_ADMIN_EMAIL'], env['DSPACE_ADMIN_PASSWORD'])
c = Checks('B', 'TechSpec A3-4 v0.12 (SWORD deposit, Mode A)')
PUI = 'http://localhost:8082'
SWORD = 'http://localhost:8080/server/swordv2/collection/'
cleanup = []          # (kind, ref) undone at the end unless --keep
state = {}

def ao_id(title):
    for n in api.get('/repositories/2/resources/1/tree/waypoint', {'offset': 0}):
        if n['title'] == title:
            return n['uri']
        if n['child_count']:
            for k in api.get('/repositories/2/resources/1/tree/waypoint', {'offset': 0, 'parent_node': n['uri']}):
                if k['title'] == title:
                    return k['uri']
    raise AssertionError(f'archival object "{title}" not found; run make seed')

HOST = ao_id('Coastal wetlands photographs')
HOST_TITLE = 'Coastal wetlands photographs'

def item_total():
    st, page = ds.call('GET', '/api/core/items?size=1')
    return page['page']['totalElements']

def deposit(host_ref, collection_href, name='wetlands-survey-sheet.txt', data=b'Fictional survey sheet, plot 7.\n'):
    body, ctype = multipart({'host_ref': host_ref, 'collection_href': collection_href},
                            {'file': (name, 'text/plain', data)})
    st, text = ui.post_raw('/plugins/sword_deposit/deposit', body, ctype,
                           {'X-Requested-With': 'XMLHttpRequest', 'X-CSRF-Token': ui.csrf(ui.get('/')), 'Accept': 'application/json'})
    return st, json.loads(text)

def status():
    return json.loads(ui.get('/plugins/sword_deposit/status'))

def bs01():
    s = status()
    assert s['enabled'] is True, f'status was {s}'
    titles = [x['title'] for x in s['collections']]
    # DSpace does not promise an order for the collections in the Service Document.
    assert sorted(titles) == ['Correspondence and Writings', 'Photographs and Field Media'], titles
    assert 'text/plain' in s['accept'] and '.pdf' in s['accept'], s['accept']
    state['photos'] = next(x['href'] for x in s['collections'] if x['title'].startswith('Photographs'))
    return f"Service Document read with the service account: {len(titles)} collections; picker accept=\"{s['accept']}\""

def bs04_wiring():
    # Archival Objects are edited inside the Resource page, so the plugin loads there.
    page = ui.get('/resources/1/edit', {'Accept': 'text/html'})
    m = re.search(r'<script type="application/json" id="sword-deposit-config">(.*?)</script>', page, re.S)
    assert m, 'edit page lacks the plugin config block'
    cfg = json.loads(m.group(1).replace('<\\/', '</'))
    assert cfg['i18n']['button'] == 'Upload File Version', cfg['i18n']['button']
    js = ui.get('/assets/sword_deposit.js')
    assert 'section[data-object-name="file_version"]' in js and 'linker-container' in js
    ao_form = ui.get(f"/archival_objects/{HOST.rsplit('/', 1)[1]}/edit?inline=true")
    assert f'data-update-monitor-record-uri="{HOST}"' in ao_form, 'AO form lacks the record URI the script reads'
    new_do = ui.get('/digital_objects/new?inline=true')
    assert 'data-object-name="file_version"' in new_do, 'Create Digital Object form has no File Versions section'
    # A-21: the script only looks inside a modal's linker, never at the standalone screen.
    assert "querySelectorAll('.modal')" in js and '.linker-container section' in js
    return 'host edit page loads the plugin; the inline Create Digital Object form has the File Versions section the script targets'

def bs04_deposit():
    before = item_total()
    st, r = deposit(HOST, state['photos'])
    assert st == 200 and r['status'] == 'ok', f'HTTP {st}: {r}'
    assert re.match(r'^http://localhost:4000/handle/123456789/\d+$', r['file_uri']), r['file_uri']
    assert r['identifier'] == r['file_uri']
    handle = r['file_uri'].split('/handle/')[1]
    st, found = ds.call('GET', f'/api/pid/find?id={handle}')
    item = found if isinstance(found, dict) and found.get('type') == 'item' else None
    if item is None:
        st, res = ds.call('GET', f'/api/discover/search/objects?dsoType=item&query=handle:"{handle}"')
        item = res['_embedded']['searchResult']['_embedded']['objects'][0]['_embedded']['indexableObject']
    md = {k: [v['value'] for v in vs] for k, vs in item['metadata'].items()}
    cleanup.append(('dspace_item', item['uuid']))
    assert md['dc.title'] == [HOST_TITLE], md.get('dc.title')
    assert f'{PUI}{HOST}' in md.get('dc.identifier', []), md.get('dc.identifier')
    assert md.get('dc.contributor.author') == ['Rao, Meera (fictional)'], md.get('dc.contributor.author')
    assert item_total() == before + 1
    st, b = ds.call('GET', f"/api/core/items/{item['uuid']}/bundles")
    names = []
    for bu in b['_embedded']['bundles']:
        if bu['name'] == 'ORIGINAL':
            st, bs = ds.call('GET', f"/api/core/bundles/{bu['uuid']}/bitstreams")
            names = [x['name'] for x in bs['_embedded']['bitstreams']]
    assert names == ['wetlands-survey-sheet.txt'], names
    state['uri'] = r['file_uri']
    return f"deposited to Photographs and Field Media; DSpace item {r['file_uri']} has dc.title, dc.contributor.author and dc.identifier = the ArchivesSpace PUI URL"

def bs04_create_and_link():
    url = state['uri']
    html, g = ui.form('/digital_objects/new?inline=true', 'new_digital_object')
    fields = [f for f in g.fields if not f[0].startswith('digital_object[file_versions]')]
    fields = [f for f in fields if f[0] not in ('digital_object[title]', 'digital_object[digital_object_id]')]
    fields += [('digital_object[title]', 'Coastal wetlands survey sheet (fictional)'),
               ('digital_object[digital_object_id]', url),
               ('digital_object[file_versions][0][jsonmodel_type]', 'file_version'),
               ('digital_object[file_versions][0][file_uri]', url),
               ('digital_object[file_versions][0][publish]', '1'),
               ('inline', 'true')]
    st, body = ui.post(g.action, fields, {'X-Requested-With': 'XMLHttpRequest', 'X-CSRF-Token': ui.csrf(ui.get('/'))})
    assert st == 200 and body.lstrip().startswith('{'), f'create returned HTTP {st}: {body[:200]}'
    do = json.loads(body)
    cleanup.append(('do', do['uri']))
    ao = api.get(HOST)
    n = len(ao.get('instances', []))
    hid = HOST.rsplit('/', 1)[1]
    extra = {f'archival_object[instances][{n}][jsonmodel_type]': 'instance',
             f'archival_object[instances][{n}][instance_type]': 'digital_object',
             f'archival_object[instances][{n}][digital_object][ref]': do['uri']}
    st, body = ui.submit(f'/archival_objects/{hid}/edit?inline=true', 'archival_object_form', extra)
    assert st == 200, f'AO save returned HTTP {st}'
    cleanup.append(('instance', (HOST, do['uri'])))
    ao = api.get(HOST)
    refs = [i['digital_object']['ref'] for i in ao.get('instances', []) if i.get('digital_object')]
    assert do['uri'] in refs, f'AO instances {refs}'
    rec = api.get(do['uri'])
    assert rec['digital_object_id'] == url, rec['digital_object_id']
    assert [fv['file_uri'] for fv in rec['file_versions']] == [url]
    assert rec['file_versions'][0].get('publish') is True
    return f"Digital Object {do['uri']} has Identifier and File Version = {url}, linked to Coastal wetlands photographs"

def es02():
    before = item_total()
    st, r = deposit(HOST, SWORD + '123456789/999')
    assert st == 502 and r['code'] == 'deposit_failed' and r['retry'] is True, f'HTTP {st}: {r}'
    assert 'HTTP 404' in r['error'], r['error']
    assert item_total() == before, 'an item was created'
    return f'DSpace said 404; user sees: "{r["error"]}"; retry offered; no item created'

def es03():
    href, eid = ds.eperson_uri(env['DSPACE_SERVICE_USER'])
    before = item_total()
    st, _ = ds.call('PATCH', f'/api/eperson/epersons/{eid}', [{'op': 'replace', 'path': '/canLogIn', 'value': False}])
    assert st == 200, f'could not switch off the service account (HTTP {st})'
    try:
        st, r = deposit(HOST, state['photos'])
    finally:
        ds.call('PATCH', f'/api/eperson/epersons/{eid}', [{'op': 'replace', 'path': '/canLogIn', 'value': True}])
    expected = 'Authentication failed. Your SWORD credentials may be expired or incorrect. Contact your administrator.'
    assert st == 502 and r['code'] == 'auth_failed' and r['error'] == expected, f'HTTP {st}: {r}'
    assert item_total() == before
    import subprocess
    logs = subprocess.run(['docker', 'compose', 'logs', '--since', '10m', 'archivesspace'],
                          capture_output=True, text=True).stdout
    assert env['DSPACE_SERVICE_PASSWORD'] not in logs, 'service password found in the ArchivesSpace log'
    return 'service account switched off in DSpace; user sees the spec message; password not in the ArchivesSpace log (last 10 min)'

def es04():
    st, made = api.send('POST', '/repositories/2/archival_objects', {
        'jsonmodel_type': 'archival_object', 'level': 'file', 'resource': {'ref': '/repositories/2/resources/1'},
        'dates': [{'jsonmodel_type': 'date', 'date_type': 'single', 'label': 'creation', 'expression': '1975 (fictional)'}]})
    assert st == 200, f'could not create the untitled test record: {made}'
    temp = made['uri']
    before = item_total()
    try:
        st, r = deposit(temp, state['photos'])
    finally:
        api.send('DELETE', temp)
    assert st == 422 and r['code'] == 'missing_title', f'HTTP {st}: {r}'
    assert item_total() == before
    return f'untitled record blocked before any SWORD call: "{r["error"]}"'

def undo():
    for kind, ref in reversed(cleanup):
        if kind == 'instance':
            host, do_uri = ref
            ao = api.get(host)
            ao['instances'] = [i for i in ao.get('instances', []) if (i.get('digital_object') or {}).get('ref') != do_uri]
            api.send('POST', host, ao)
        elif kind == 'do':
            api.send('DELETE', ref)
        elif kind == 'dspace_item':
            ds.call('DELETE', f'/api/core/items/{ref}')

c.run('BS01', 'Service Document validated with the configured account (config.rb, see gap note)', bs01)
c.run('BS04', 'Upload File Version is wired into the Create Digital Object form opened from an AO', bs04_wiring)
ok = c.run('BS04', 'Deposits one file by SWORD 2.0 and returns the public item URL', bs04_deposit)
if ok:
    c.run('BS04', 'Create and Link saves the Digital Object with Identifier and File Version', bs04_create_and_link)
c.run('ES02', 'Endpoint HTTP error: plain message, retry offered, nothing created', es02)
c.run('ES03', 'Auth failure: spec message, no deposit, password never logged', es03)
c.run('ES04', 'Host record without a title is blocked before deposit', es04)
if not KEEP:
    undo()
sys.exit(c.save())
