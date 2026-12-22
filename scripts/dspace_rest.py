#!/usr/bin/env python3
"""Tiny client for the LOCAL DSpace REST API (standard library only).
Refuses any host other than localhost. Never prints passwords or tokens."""
import http.cookiejar, json, os, sys, urllib.error, urllib.parse, urllib.request

class DSpaceREST:
    def __init__(self, base=None):
        self.base = base or os.environ.get('DSPACE_LOCAL_SERVER', 'http://localhost:8080/server')
        if not self.base.startswith(('http://localhost', 'http://127.0.0.1')):
            sys.exit('Refusing to talk to a non-local DSpace: ' + self.base)
        self.op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
        self.csrf = self.jwt = None

    def call(self, method, path, body=None, ctype='application/json'):
        url = path if path.startswith('http') else self.base + path
        data = None
        if body is not None:
            data = body.encode() if isinstance(body, str) else json.dumps(body).encode()
        req = urllib.request.Request(url, data=data, method=method)
        if data is not None:
            req.add_header('Content-Type', ctype)
        if self.csrf:
            req.add_header('X-XSRF-TOKEN', self.csrf)
        if self.jwt:
            req.add_header('Authorization', self.jwt)
        try:
            resp = self.op.open(req)
        except urllib.error.HTTPError as e:
            resp = e
        if resp.headers.get('DSPACE-XSRF-TOKEN'):
            self.csrf = resp.headers['DSPACE-XSRF-TOKEN']
        if resp.headers.get('Authorization'):
            self.jwt = resp.headers['Authorization']
        raw = resp.read()
        return resp.status, (json.loads(raw) if raw and raw[:1] in b'{[' else raw)

    def login(self, user, password):
        self.call('GET', '/api/security/csrf')
        st, _ = self.call('POST', '/api/authn/login', urllib.parse.urlencode({'user': user, 'password': password}),
                          'application/x-www-form-urlencoded')
        if st != 200:
            sys.exit(f'DSpace login failed for {user}: HTTP {st}')
        return self

    def item(self, uuid):
        st, body = self.call('GET', f'/api/core/items/{uuid}')
        return body if st == 200 else None

    def find_item(self, title):
        q = urllib.parse.quote(f'"{title}"')
        st, body = self.call('GET', f'/api/discover/search/objects?dsoType=item&query={q}&size=5')
        for o in body['_embedded']['searchResult']['_embedded']['objects']:
            io = o['_embedded']['indexableObject']
            if io['name'] == title:
                return io
        return None

    def eperson_uri(self, email):
        st, res = self.call('GET', '/api/eperson/epersons/search/byEmail?email=' + urllib.parse.quote(email))
        if st != 200:
            sys.exit(f'account {email} not found (HTTP {st}); run the DSpace seed first')
        return res['_links']['self']['href'], res['id']

    def collections(self):
        st, cols = self.call('GET', '/api/core/collections?size=100')
        return cols['_embedded']['collections']

    def admin_group(self, collection_uuid, create=True):
        st, g = self.call('GET', f'/api/core/collections/{collection_uuid}/adminGroup')
        if st != 200 and create:
            st, g = self.call('POST', f'/api/core/collections/{collection_uuid}/adminGroup', {})
        return g if st in (200, 201) else None
