#!/usr/bin/env python3
"""Make the ArchivesSpace service account a collection admin of every collection in the
LOCAL DSpace. Least privilege: collection admin (not site admin) is enough to deposit by
SWORD and to PATCH items in those collections. Safe to run twice."""
import os, sys
sys.path.insert(0, os.path.dirname(__file__))
from dspace_rest import DSpaceREST

ds = DSpaceREST().login(os.environ['DSPACE_ADMIN_EMAIL'], os.environ['DSPACE_ADMIN_PASSWORD'])
svc_uri, _ = ds.eperson_uri(os.environ['DSPACE_SERVICE_USER'])
for c in ds.collections():
    g = ds.admin_group(c['uuid'])
    if not g:
        sys.exit(f"could not get the admin group for {c['name']}")
    st, _ = ds.call('POST', f"/api/eperson/groups/{g['id']}/epersons", svc_uri, 'text/uri-list')
    print(f"{c['name']}: service account is collection admin (HTTP {st})")
