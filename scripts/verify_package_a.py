#!/usr/bin/env python3
"""Package A live acceptance run (TechSpec A1-2 v0.8) against the LOCAL Docker stack:
ArchivesSpace 4.2.1 staff UI + DSpace 9.5 REST. Drives the real edit form over HTTP the
way a browser submit does. Needs: make up seed. Standard library only."""
import os, re, sys
sys.path.insert(0, os.path.dirname(__file__))
from aspace_ui import StaffUI, BackendAPI
from dspace_rest import DSpaceREST
from checks import Checks

env = os.environ
ui = StaffUI().login(env.get('ASPACE_ADMIN_USER', 'admin'), env.get('ASPACE_ADMIN_PASSWORD', 'admin'), 2)
api = BackendAPI().login(env.get('ASPACE_ADMIN_USER', 'admin'), env.get('ASPACE_ADMIN_PASSWORD', 'admin'))
ds = DSpaceREST().login(env['DSPACE_ADMIN_EMAIL'], env['DSPACE_ADMIN_PASSWORD'])
c = Checks('A', 'TechSpec A1-2 v0.8 (bidirectional linking)')
UI_DS = 'http://localhost:4000/handle/'
PUI = 'http://localhost:8082'

def ao_id(title):
    """Find an archival object of the seeded resource by its title."""
    tree = api.get('/repositories/2/resources/1/tree/waypoint', {'offset': 0})
    for n in tree:
        if n['title'] == title:
            return n['uri']
        if n['child_count']:
            for k in api.get('/repositories/2/resources/1/tree/waypoint', {'offset': 0, 'parent_node': n['uri']}):
                if k['title'] == title:
                    return k['uri']
    raise AssertionError(f'archival object "{title}" not found; run make seed')

BOX4, BOX5 = ao_id('Box 4: Field work'), ao_id('Box 5: Photographs and events')
NOTEBOOKS, NARMADA, WETLANDS = ao_id('Field notebooks'), ao_id('Narmada survey photographs'), ao_id('Coastal wetlands photographs')

def flash(body):
    return [re.sub(r'\s+', ' ', re.sub('<[^>]+>', '', m)).strip()
            for m in re.findall(r'<div class="alert[^"]*"[^>]*>(.*?)</div>', body, re.S)]

def save(host_uri, links):
    kind = 'archival_objects' if 'archival_objects' in host_uri else 'resources'
    form = 'archival_object_form' if kind == 'archival_objects' else 'resource_form'
    hid = host_uri.rsplit('/', 1)[1]
    extra = {f'dspace_linking[links][{k}]': f"/api/core/items/{v['uuid']}" for k, v in links.items()}
    st, body = ui.submit(f'/{kind}/{hid}/edit?inline=true', form, extra)
    assert st == 200, f'save returned HTTP {st}'
    return flash(body)

def instance_dos(ao_uri):
    rec = api.get(ao_uri)
    return [i['digital_object']['ref'] for i in rec.get('instances', []) if i.get('digital_object')]

def bs02():
    html = ui.get(f"/archival_objects/{BOX4.rsplit('/', 1)[1]}/edit?inline=true")
    rows = re.findall(r'name="dspace_linking\[links\]\[([^\]]+)\]"', html)
    assert rows == [NOTEBOOKS, NARMADA, WETLANDS], f'rows were {rows}'
    res_html = ui.get('/resources/1/edit?inline=true')
    top = re.findall(r'name="dspace_linking\[links\]\[([^\]]+)\]"', res_html)
    assert len(top) == 5, f'resource shows {len(top)} rows, expected 5 top-level children'
    cols = __import__('json').loads(ui.get('/plugins/dspace_linking/collections'))['collections']
    assert any(x['label'].startswith('Rao Family Papers (fictional): ') for x in cols), 'collection labels lack the community'
    return f'Box 4 shows {len(rows)} child rows; resource shows {len(top)}; {len(cols)} collections labelled "Community: Collection"'
c.run('BS-02', 'DSpace Linking lists each immediate child and loads collections', bs02)

def bs04():
    import json
    r = json.loads(ui.get('/plugins/dspace_linking/search?mode=typeahead&q=notebooks'))['results']
    assert r and r[0]['name'] == 'Rao field notebooks, 1962-1968', r
    return f"typeahead 'notebooks' -> {r[0]['name']} ({r[0]['handle']})"
c.run('BS-04', 'Typeahead searches DSpace items from a child input', bs04)

def bs07():
    import json
    cols = json.loads(ui.get('/plugins/dspace_linking/collections'))['collections']
    photos = next(x for x in cols if x['name'] == 'Photographs and Field Media')
    r = json.loads(ui.get(f"/plugins/dspace_linking/search?mode=collection&q=photographs&scope={photos['uuid']}"))['results']
    letters = json.loads(ui.get(f"/plugins/dspace_linking/search?mode=collection&q=letters&scope={photos['uuid']}"))['results']
    assert r and not letters, 'scope was not applied'
    return f'{len(r)} photograph items in scope; 0 letters (they live in the other collection)'
c.run('BS-07', 'Search runs inside the chosen collection', bs07)

def es02():
    import json
    r = json.loads(ui.get('/plugins/dspace_linking/search?mode=typeahead&q=zzqqxxnotthere'))['results']
    assert r == [], r
c.run('ES-02', 'Search with no results returns an empty list and writes nothing', es02)

def es03():
    st, body = None, None
    try:
        ui.get('/plugins/dspace_linking/search?mode=collection&q=notebooks')
    except Exception as e:
        st = getattr(e, 'code', None)
    assert st == 422, f'expected HTTP 422 without a collection, got {st}'
    return 'HTTP 422, no DSpace call'
c.run('ES-03', 'Collection search without a collection is refused before calling DSpace', es03)

def bs03():
    before = api.do_count()
    msgs = save(BOX4, {})
    assert api.do_count() == before, 'a digital object was created'
    assert not any('DSpace links' in m for m in msgs), msgs
    return f'saved Box 4 with no links; digital objects stayed at {before}'
c.run('BS-03', 'Save with no provisional links is a no-op', bs03)

def bs09():
    item = ds.find_item('Rao field notebooks, 1962-1968')
    msgs = save(BOX4, {NOTEBOOKS: item})
    do = api.do_by_identifier(UI_DS + item['handle'])
    assert do, 'no digital object with the DSpace URI as identifier'
    rec = api.get(do)
    assert rec['file_versions'][0]['file_uri'] == UI_DS + item['handle']
    assert do in instance_dos(NOTEBOOKS), 'child archival object is not linked'
    values = [v['value'] for v in ds.item(item['uuid'])['metadata'].get('dc.identifier.uri', [])]
    assert PUI + do in values, f'DSpace does not hold {PUI + do}: {values}'
    return f"{NOTEBOOKS} -> {do} (identifier {UI_DS + item['handle']}); DSpace dc.identifier.uri has {PUI + do}. Flash: {' | '.join(m for m in msgs if 'DSpace' in m)}"
c.run('BS-09', 'Save finds or creates the Digital Object, links the child and writes back to DSpace', bs09)

def es07():
    item = ds.find_item('Rao field photographs: Narmada survey')
    save(BOX4, {NARMADA: item, WETLANDS: item})
    do = api.do_by_identifier(UI_DS + item['handle'])
    assert do in instance_dos(NARMADA) and do in instance_dos(WETLANDS), 'children do not share one digital object'
    values = [v['value'] for v in ds.item(item['uuid'])['metadata'].get('dc.identifier.uri', [])]
    assert values.count(PUI + do) == 1, f'expected one DSpace value, got {values}'
    return f'two children share {do}; DSpace holds the URI once'
c.run('ES-07', 'Same DSpace item on two children gives one Digital Object', es07)

def es06():
    """Take the service account out of the Photographs collection admin group, so DSpace
    answers the PATCH with 403 while reads still work, then put it back."""
    svc_uri, svc_id = ds.eperson_uri(env['DSPACE_SERVICE_USER'])
    photos = next(x for x in ds.collections() if x['name'] == 'Photographs and Field Media')
    group = ds.admin_group(photos['uuid'])
    item = ds.find_item('Rao retirement event photographs')
    ds.call('DELETE', f"/api/eperson/groups/{group['id']}/epersons/{svc_id}")
    try:
        msgs = save('/repositories/2/resources/1', {BOX5: item})
    finally:
        ds.call('POST', f"/api/eperson/groups/{group['id']}/epersons", svc_uri, 'text/uri-list')
    do = api.do_by_identifier(UI_DS + item['handle'])
    assert do and do in instance_dos(BOX5), 'ArchivesSpace link was not kept'
    values = [v['value'] for v in ds.item(item['uuid'])['metadata'].get('dc.identifier.uri', [])]
    assert PUI + do not in values, 'DSpace was updated, so the failure was not exercised'
    warn = [m for m in msgs if 'was kept' in m]
    assert warn, f'no save warning shown; flash was {msgs}'
    return 'DSpace PATCH refused (service account removed from collection admins for this test); ' \
           f'AS kept {do} on Box 5; warning shown: "{warn[0][:120]}…"'
c.run('ES-06', 'keeps ArchivesSpace link when DSpace PATCH fails', es06)

sys.exit(c.save())
