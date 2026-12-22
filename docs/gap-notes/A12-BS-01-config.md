# A1-2 BS-01: DSpace integration settings live in config.rb, not an admin screen

**Spec (A1-2 v0.8, BS-01):** an administrator opens System > Manage Repositories, picks a
repository, fills in a "DSpace Integration Settings" field group and saves. The DSpace
Linking section then appears on Resource and Archival Object edit views for that repository.

**What the POC does:** the same keys (base URL, public server URL, UI URL, service account,
which ArchivesSpace URI to write back and into which DSpace field, result limit, debounce)
are read from `AppConfig[:dspace_linking]` in `infra/archivesspace/config/config.rb`,
keyed by repository code with `'*'` as the fallback. The service account password comes
from `.env`. If `enabled` is false or the keys are missing, the DSpace Linking section is
not drawn.

**Why:** a repository settings screen has to store a DSpace password somewhere.
ArchivesSpace has no secret store for plugins, and putting the password in a repository
record would expose it to anyone who can read that record over the API. That is a design
decision for the real build (and for Lyrasis), not something to guess in a prototype.
Package B has the same gap: see `A34-BS-01-config.md`.

**Coverage:** BS-01 is marked NOT IN POC. The per-repository lookup itself is exercised by
`plugins/dspace_linking/frontend/spec` (config keyed by repo code, `'*'` fallback).
