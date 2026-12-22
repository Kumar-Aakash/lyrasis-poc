# A3-4: how one file and its Dublin Core reach DSpace 9.5 by SWORD 2.0

Observed on this machine against the local `dspace/dspace:dspace-9.5` container.

1. **Metadata needs its own request.** A plain binary POST to the Collection IRI creates an
   item without the Atom/DC the spec wants sent with it. So the adapter sends three
   requests: an Atom entry with `dcterms:*` to the Collection IRI (`In-Progress: true`),
   the file to the returned EM-IRI (`Packaging: .../Binary`, with `Content-MD5`), then an
   empty POST to the Edit-IRI with `In-Progress: false`. If step 2 or 3 fails, the adapter
   DELETEs the Edit-IRI so no empty item is left; if that DELETE fails, the Edit-IRI is in
   the log for an administrator.
   DSpace also advertises `multipart-related` deposit, which would be one request. Tried
   later for Package C: DSpace 9.5 refuses it with HTTP 405 ("This server does not support
   RFC2387 Multipart uploads"). See `V1-multipart-refused.md`.
2. **Mapping DSpace applied:** `dcterms:title` -> `dc.title`, `creator` ->
   `dc.contributor.author`, `date` -> `dc.date`, `description` -> `dc.description`,
   `subject` -> `dc.subject`, `identifier` -> `dc.identifier`, `type` -> `dc.type`. DSpace adds
   `dc.identifier.uri` (the handle URL) itself.
3. **DSpace keeps a copy of the deposit** in a `SWORD` bundle (the Atom XML and the file)
   besides the `ORIGINAL` bundle. That is DSpace's default SWORD setting, not something the
   plugin asks for.
4. **Split horizon.** DSpace answers with links on its public URL (`dspace.server.url`,
   here `http://localhost:8080/server`), which ArchivesSpace cannot reach from inside
   Docker. The adapter rewrites them to `internal_server_url`. DSpace's SWORD server also
   rejects any IRI whose host is not its own (`BadUrl`, HTTP 400), so requests sent to the
   internal address keep the public `Host` header.
5. **Review workflow.** If a collection has a review step, the finished deposit has no
   public URL yet. The plugin then reports that no File Version was added. Not exercised
   live: the seeded collections have no workflow.
