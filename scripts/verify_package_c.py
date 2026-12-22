#!/usr/bin/env python3
# SPDX-License-Identifier: ECL-2.0
"""Package C live acceptance run (TechSpec V1 v0.6, Epic 0 spike) against the LOCAL DSpace 9.5.

Runs the c-vivo-spike command-line client the way a VIVO deposit dialog would call it:
Service Document, PDF deposit with Dublin Core from a fictional VIVO publication, METS ZIP
deposit, and the error scenarios. Then repeats the deposit with JavaClient2.0 and tries the
spec's multipart sample. Removes every item it made unless --keep is given.
Needs: make up seed, and the spike built with `make build-c`. Standard library only."""
import os, re, subprocess, sys, tempfile, zipfile
sys.path.insert(0, os.path.dirname(__file__))
from dspace_rest import DSpaceREST
from checks import Checks

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SPIKE = os.path.join(ROOT, 'c-vivo-spike')
JAR = os.path.join(SPIKE, 'target', 'c-vivo-spike.jar')
PDF = os.path.join(ROOT, 'sample-data', 'rao-tidal-marsh-2024.pdf')
METS = os.path.join(ROOT, 'sample-data', 'rao-tidal-marsh-mets.zip')
COLLECTION = 'http://localhost:8080/server/swordv2/collection/123456789/2'
PUB = 'http://localhost:8083/vivo/individual/n1001'
TITLE = 'Tidal marsh field notes, 1971-1979: a reading'
KEEP = '--keep' in sys.argv

env = os.environ
if not os.path.exists(JAR):
    sys.exit('Build the spike first: make build-c')
if not os.path.exists(PDF):
    subprocess.run([sys.executable, os.path.join(ROOT, 'scripts', 'make_sample_files.py')], check=True)
ds = DSpaceREST().login(env['DSPACE_ADMIN_EMAIL'], env['DSPACE_ADMIN_PASSWORD'])
c = Checks('C', 'TechSpec V1 v0.6 (VIVO SWORD deposit, Epic 0 spike)')
made = []            # DSpace item uuids to remove at the end
HAS_JC2 = os.path.isdir(os.path.join(SPIKE, 'target', 'lib')) and any(
    f.startswith('sword2-client') for f in os.listdir(os.path.join(SPIKE, 'target', 'lib')))

def spike(*args, extra_env=None, main=None):
    e = {k: v for k, v in env.items()}
    e.update(extra_env or {})
    if main:
        cp = JAR + os.pathsep + os.path.join(SPIKE, 'target', 'lib', '*')
        cmd = ['java', '-cp', cp, main] + list(args)
    else:
        cmd = ['java', '-jar', JAR] + list(args)
    p = subprocess.run(cmd, capture_output=True, text=True, env=e, timeout=180)
    out = '\n'.join(l for l in (p.stdout + p.stderr).splitlines() if not l.startswith('Picked up JAVA_TOOL_OPTIONS'))
    return p.returncode, out

def field(out, name):
    m = re.search(rf'^{name}=(.*)$', out, re.M)
    return m.group(1).strip() if m else ''

def item_total():
    st, page = ds.call('GET', '/api/core/items?size=1')
    return page['page']['totalElements']

def item_by_url(url):
    handle = url.split('/handle/')[1]
    st, item = ds.call('GET', f'/api/pid/find?id={handle}')
    assert st == 200 and isinstance(item, dict) and item.get('type') == 'item', f'DSpace has no item for {url} (HTTP {st})'
    made.append(item['uuid'])
    md = {k: [v['value'] for v in vs] for k, vs in item['metadata'].items()}
    return item, md

def original_files(uuid):
    st, b = ds.call('GET', f'/api/core/items/{uuid}/bundles')
    names = []
    for bu in b['_embedded']['bundles']:
        if bu['name'] == 'ORIGINAL':
            st, bs = ds.call('GET', f"/api/core/bundles/{bu['uuid']}/bitstreams")
            names += [x['name'] for x in bs['_embedded']['bitstreams']]
    return names

PDF_ARGS = ['deposit', '--file', PDF, '--publication-uri', PUB, '--title', TITLE,
            '--author', 'Rao, Meera (fictional)', '--author', 'Okafor, Daniel (fictional)',
            '--date', '2024-03-15', '--date-precision', 'year-month', '--doi', '10.99999/fictional.2024.001',
            '--abstract', 'A fictional paper used to test SWORD deposit.', '--type', 'bibo:AcademicArticle',
            '--collection', COLLECTION, '--user', 'researcher-demo']

def bs01():
    code, out = spike('service-document')
    assert code == 0, out
    hrefs = re.findall(r'http://localhost:8080/server/swordv2/collection/\S+', out)
    assert len(hrefs) == 2, out
    assert 'METSDSpaceSIP' in out
    return f'Service Document read; {len(hrefs)} collections listed with accept and packaging'

def bs03_pdf():
    before = item_total()
    code, out = spike(*PDF_ARGS)
    assert code == 0, out
    url = field(out, 'item')
    assert re.match(r'^http://localhost:4000/handle/123456789/\d+$', url), out
    item, md = item_by_url(url)
    assert md['dc.title'] == [TITLE], md.get('dc.title')
    assert md.get('dc.contributor.author') == ['Rao, Meera (fictional)', 'Okafor, Daniel (fictional)'], md.get('dc.contributor.author')
    assert md.get('dc.date') == ['2024-03'], md.get('dc.date')
    assert 'https://doi.org/10.99999/fictional.2024.001' in md.get('dc.identifier', []), md.get('dc.identifier')
    assert md.get('dc.description') == ['A fictional paper used to test SWORD deposit.'], md.get('dc.description')
    assert md.get('dc.type') == ['Article'], md.get('dc.type')
    assert original_files(item['uuid']) == ['rao-tidal-marsh-2024.pdf'], original_files(item['uuid'])
    assert f'vcard:url "{url}"^^xsd:anyURI' in out and 'rdfs:label "Campus Repository (demo)"' in out, out
    assert 'status="deposited"' in out and 'user="researcher-demo"' in out and f'item="{url}"' in out, 'audit line missing'
    assert item_total() == before + 1
    return f'{url}: title, 2 authors, date 2024-03, DOI, abstract, type and the PDF are in DSpace; Website triples printed; audit line logged'

def bs03_mets():
    code, out = spike('deposit', '--file', METS, '--publication-uri', PUB, '--collection', COLLECTION)
    assert code == 0, out
    url = field(out, 'item')
    item, md = item_by_url(url)
    assert md['dc.title'] == [TITLE + ' (METS package)'], md.get('dc.title')
    assert 'rao-tidal-marsh-2024.pdf' in original_files(item['uuid'])
    return f'{url}: DSpace read the title from the METS MODS, not from VIVO; PDF unpacked into ORIGINAL'

def es01():
    code, out = spike('service-document', extra_env={'SWORD_ENABLED': 'false'})
    assert code == 3, out
    assert 'SWORD deposit is not available' in out
    return 'switched-off endpoint refuses before any request (exit 3)'

def es02():
    before = item_total()
    with tempfile.TemporaryDirectory() as d:
        bad = os.path.join(d, 'not-mets.zip')
        with zipfile.ZipFile(bad, 'w') as z:
            z.writestr('readme.txt', 'Fictional. This ZIP has no mets.xml.')
        code, out = spike('deposit', '--file', bad, '--publication-uri', PUB, '--collection', COLLECTION)
    assert code == 6, out
    m = re.search(r'The repository refused the deposit \(HTTP (\d+)\)', out)
    assert m, out
    assert 'status="ir-error"' in out and f'http={m.group(1)}' in out, 'audit line missing'
    assert item_total() == before, 'a failed deposit left an item behind'
    return f'ZIP without mets.xml: DSpace answered HTTP {m.group(1)}; message shown, body kept in the audit line, no item left'

def es03():
    wrong = 'wrong-password-for-es03'
    code, out = spike('service-document', extra_env={'SWORD_PASSWORD': wrong})
    assert code == 5, out
    assert 'Cannot authenticate to repository \u2014 contact administrator' in out, out
    assert wrong not in out and env['DSPACE_SERVICE_PASSWORD'] not in out
    return 'wrong password: exact spec message; neither password appears in the output or log'

def es04():
    with tempfile.TemporaryDirectory() as d:
        exe = os.path.join(d, 'setup.pdf')
        open(exe, 'wb').write(b'MZ\x90\x00 fictional, not a real program')
        code, out = spike('deposit', '--file', exe, '--publication-uri', PUB, '--collection', COLLECTION)
    assert code == 4, out
    assert 'Accepted types: application/pdf, application/zip' in out, out
    return 'file named .pdf but starting MZ is refused by content, accepted types named'

def epic0_jc2():
    assert HAS_JC2, 'JavaClient2.0 jars missing; build with: make build-c'
    code, out = spike(*PDF_ARGS, extra_env={'SWORD_CLIENT': 'javaclient2'})
    assert code == 0, out
    assert 'sword-2.0/javaclient2-0.9.3' in out
    url = field(out, 'item')
    item, md = item_by_url(url)
    assert md['dc.title'] == [TITLE], md.get('dc.title')
    assert md.get('dc.contributor.author') == ['Rao, Meera (fictional)', 'Okafor, Daniel (fictional)']
    return f'JavaClient2.0 0.9.3 three-step deposit works: {url}'

def epic0_multipart():
    assert HAS_JC2, 'JavaClient2.0 jars missing; build with: make build-c'
    before = item_total()
    code, out = spike(COLLECTION, PDF, TITLE + ' (multipart probe)',
                      main='org.vivoweb.webapp.sword.sword.JavaClient2Probe')
    m = re.search(r'multipart=(\w+)(.*)', out)
    assert m, out
    if m.group(1) == 'accepted':
        url = re.search(r'item=(\S+)', out).group(1)
        if url.startswith('http'):
            item_by_url(url)
        raise AssertionError('DSpace accepted the multipart deposit; update the gap note')
    assert 'http=405' in m.group(2), out
    assert item_total() == before
    return 'spec sample (EntryPart + file in one multipart POST) refused by DSpace 9.5 with HTTP 405'

try:
    c.run('BS01', 'Service Document read and collections listed', bs01)
    c.run('BS03', 'PDF deposit with Dublin Core from the publication; Website triples printed', bs03_pdf)
    c.run('BS03', 'METS ZIP deposit passed through unmodified', bs03_mets)
    c.run('ES01', 'disabled endpoint offers no deposit', es01)
    c.run('ES02', 'IR error shown with status; full body in audit log', es02)
    c.run('ES03', 'authentication failure message; no password logged', es03)
    c.run('ES04', 'unsupported upload refused with accepted types', es04)
    c.run('Epic 0', 'JavaClient2.0 deposit against the local DSpace', epic0_jc2)
    c.run('Epic 0', 'JavaClient2.0 multipart sample from the spec', epic0_multipart)
finally:
    if not KEEP:
        for uuid in made:
            st, _ = ds.call('DELETE', f'/api/core/items/{uuid}')
            print(f'cleanup: removed DSpace item {uuid} (HTTP {st})')
sys.exit(c.save())
