#!/usr/bin/env python3
"""Drives the LOCAL ArchivesSpace staff interface over HTTP the way a browser form
submit does (standard library only). Used by verify_package_a.py and
verify_package_b.py. Refuses any host other than localhost."""
import http.cookiejar, re, sys, urllib.parse, urllib.request
from html.parser import HTMLParser

class FormGrabber(HTMLParser):
    """Collects the successful controls of one <form id=...> like a browser would."""
    def __init__(self, form_id):
        super().__init__(convert_charrefs=True)
        self.form_id, self.depth, self.inside = form_id, 0, False
        self.fields, self.action = [], None
        self._select = self._textarea = None
        self._opt = None

    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        if tag == 'form':
            if not self.inside and a.get('id') == self.form_id:
                self.inside, self.action = True, a.get('action')
            return
        if not self.inside:
            return
        name = a.get('name')
        if tag == 'input' and name and 'disabled' not in a:
            t = (a.get('type') or 'text').lower()
            if t in ('submit', 'button', 'image', 'file', 'reset'):
                return
            if t in ('checkbox', 'radio') and 'checked' not in a:
                return
            self.fields.append([name, a.get('value', 'on' if t in ('checkbox', 'radio') else '')])
        elif tag == 'select' and name and 'disabled' not in a:
            self._select = {'name': name, 'chosen': None, 'first': None}
        elif tag == 'option' and self._select is not None:
            val = a.get('value')
            self._opt = {'value': val, 'text': '', 'selected': 'selected' in a}
        elif tag == 'textarea' and name and 'disabled' not in a:
            self._textarea = [name, '']

    def handle_data(self, data):
        if self._opt is not None:
            self._opt['text'] += data
        if self._textarea is not None:
            self._textarea[1] += data

    def handle_endtag(self, tag):
        if not self.inside:
            return
        if tag == 'option' and self._opt is not None and self._select is not None:
            v = self._opt['value'] if self._opt['value'] is not None else self._opt['text'].strip()
            if self._select['first'] is None:
                self._select['first'] = v
            if self._opt['selected']:
                self._select['chosen'] = v
            self._opt = None
        elif tag == 'select' and self._select is not None:
            v = self._select['chosen'] if self._select['chosen'] is not None else self._select['first']
            if v is not None:
                self.fields.append([self._select['name'], v])
            self._select = None
        elif tag == 'textarea' and self._textarea is not None:
            self.fields.append(self._textarea)
            self._textarea = None
        elif tag == 'form':
            self.inside = False


class StaffUI:
    def __init__(self, base='http://localhost:8081'):
        if not re.match(r'^http://(localhost|127\.0\.0\.1)(:\d+)?$', base):
            sys.exit('Refusing to drive a non-local ArchivesSpace: ' + base)
        self.base = base
        self.jar = http.cookiejar.CookieJar()
        self.op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))

    def get(self, path, headers=None):
        req = urllib.request.Request(self.base + path, headers=headers or {})
        with self.op.open(req) as r:
            return r.read().decode('utf-8', 'replace')

    def post(self, path, fields, headers=None):
        if isinstance(fields, list):
            fields = [tuple(f) for f in fields]
        data = urllib.parse.urlencode(fields).encode()
        req = urllib.request.Request(self.base + path, data=data, headers=headers or {})
        try:
            with self.op.open(req) as r:
                return r.status, r.read().decode('utf-8', 'replace')
        except urllib.error.HTTPError as e:
            return e.code, e.read().decode('utf-8', 'replace')

    def post_raw(self, path, data, ctype, headers=None):
        hdrs = dict(headers or {}, **{'Content-Type': ctype})
        req = urllib.request.Request(self.base + path, data=data, headers=hdrs)
        try:
            with self.op.open(req) as r:
                return r.status, r.read().decode('utf-8', 'replace')
        except urllib.error.HTTPError as e:
            return e.code, e.read().decode('utf-8', 'replace')

    def csrf(self, html):
        m = re.search(r'name="csrf-token" content="([^"]*)"', html) or \
            re.search(r'name="authenticity_token" value="([^"]*)"', html)
        return m.group(1) if m else ''

    def login(self, user, password, repo_id):
        home = self.get('/')
        self.post('/login', {'authenticity_token': self.csrf(home), 'username': user, 'password': password})
        home = self.get('/')
        self.post('/repositories/select', {'authenticity_token': self.csrf(home), 'id': str(repo_id)})
        return self

    def form(self, path, form_id):
        html = self.get(path)
        g = FormGrabber(form_id)
        g.feed(html)
        if not g.action:
            raise RuntimeError(f'form {form_id} not found at {path}')
        return html, g

    def submit(self, path, form_id, extra=None, drop_prefix=None):
        """Load the inline edit form at path, apply extra fields, POST it as AJAX."""
        html, g = self.form(path, form_id)
        fields = [f for f in g.fields if not (drop_prefix and f[0].startswith(drop_prefix))]
        fields = [f for f in fields if f[0] not in (extra or {})]
        fields += list((extra or {}).items())
        return self.post(g.action, fields, {'X-Requested-With': 'XMLHttpRequest', 'X-CSRF-Token': self.csrf(self.get('/'))})


class BackendAPI:
    """LOCAL ArchivesSpace backend API (port 8089), used to check results."""
    def __init__(self, base='http://localhost:8089'):
        if not re.match(r'^http://(localhost|127\.0\.0\.1)(:\d+)?$', base):
            sys.exit('Refusing to talk to a non-local ArchivesSpace: ' + base)
        self.base, self.session = base, None

    def login(self, user, password):
        import json
        data = urllib.parse.urlencode({'password': password}).encode()
        with urllib.request.urlopen(self.base + f'/users/{urllib.parse.quote(user)}/login', data) as r:
            self.session = json.loads(r.read())['session']
        return self

    def get(self, path, params=None):
        import json
        url = self.base + path + ('?' + urllib.parse.urlencode(params, doseq=True) if params else '')
        req = urllib.request.Request(url, headers={'X-ArchivesSpace-Session': self.session})
        try:
            with urllib.request.urlopen(req) as r:
                return json.loads(r.read())
        except urllib.error.HTTPError as e:
            if e.code == 404:
                return None
            raise

    def do_by_identifier(self, identifier, repo=2):
        res = self.get(f'/repositories/{repo}/find_by_id/digital_objects', {'digital_object_id[]': identifier})
        refs = (res or {}).get('digital_objects', [])
        return refs[0]['ref'] if refs else None

    def do_count(self, repo=2):
        return len(self.get(f'/repositories/{repo}/digital_objects', {'all_ids': 'true'}) or [])

    def send(self, method, path, body=None):
        """POST/DELETE to the LOCAL backend; used for test set-up and clean-up only."""
        import json
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(self.base + path, data=data, method=method,
                                     headers={'X-ArchivesSpace-Session': self.session, 'Content-Type': 'application/json'})
        try:
            with urllib.request.urlopen(req) as r:
                return r.status, json.loads(r.read() or b'{}')
        except urllib.error.HTTPError as e:
            return e.code, e.read().decode('utf-8', 'replace')


def multipart(fields, files):
    """Encode form fields and files as multipart/form-data, like a browser FormData."""
    import uuid
    boundary = 'lp' + uuid.uuid4().hex
    out = []
    for k, v in fields.items():
        out.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n'.encode())
    for k, (name, ctype, data) in files.items():
        out.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{k}"; filename="{name}"\r\n'
                   f'Content-Type: {ctype}\r\n\r\n'.encode() + data + b'\r\n')
    out.append(f'--{boundary}--\r\n'.encode())
    return b''.join(out), f'multipart/form-data; boundary={boundary}'
