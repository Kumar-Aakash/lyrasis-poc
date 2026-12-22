# V1: DSpace 9.5 refuses the multipart deposit the spec's sample sends

Observed on this machine on 2026-12-18 against the local `dspace/dspace:dspace-9.5` container,
by `scripts/verify_package_c.py` (check "Epic 0 JavaClient2.0 multipart sample from the spec").

## What the spec assumes

TechSpec V1 v0.6, "SWORD v2 package construction", builds one JavaClient2.0 `Deposit` with the
PDF stream and an `EntryPart` holding Dublin Core. JavaClient2.0 sends that as a single
RFC 2387 `multipart/related` POST to the Collection IRI.

## What happened

- DSpace 9.5 answered **HTTP 405** with the message "This server does not support RFC2387
  Multipart uploads, to be removed in SWORD v2.1". No item was created.
- Its Service Document still lists each collection with only
  `<accept alternate="multipart-related">*/*</accept>` and no plain `<accept>`. Read strictly,
  that says the collection takes multipart only, which is the one form it refuses.
  JavaClient2.0 reads the empty single-part list as "Atom entries only".
- The three-step SWORD 2.0 flow works with both clients: Atom entry with `dcterms:*` and
  `In-Progress: true`, then the file to the edit-media IRI, then an empty POST to the edit IRI
  with `In-Progress: false`. That is what both adapters in `c-vivo-spike/` do.

## What the spike does about it

- Both adapters treat the plain and multipart `accept` lists as one list when checking ES04,
  so DSpace collections are not wrongly refused.
- If a step after the first fails, the adapter deletes the half-made item (unit test
  "ES02 a failure after the entry step deletes the half-made item").

## Question for Lyrasis

Should the VIVO feature target the three-step flow (works on DSpace 9.5 today), or keep the
multipart sample and treat DSpace multipart support as a prerequisite? The spike assumes the
former.
