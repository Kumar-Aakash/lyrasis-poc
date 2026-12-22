# A3-4 BS01: SWORD settings live in config.rb, not an admin screen

**Spec (A3-4 v0.12, BS01):** an administrator enters the SWORD endpoint and credentials in
the staff interface and the plugin validates the Service Document.

**What the POC does:** the same keys are read from `AppConfig[:sword_deposit]` in
`infra/archivesspace/config/config.rb`, keyed by repository code with `'*'` as the fallback.
Credentials come from `.env`. The Service Document is fetched and parsed on
`GET /plugins/sword_deposit/status`, which the "Upload File Version" button calls before
it becomes active. If the call fails, the button stays disabled and says why (ES01).

**Why:** an admin screen needs somewhere safe to store a password (ArchivesSpace has no
secret store for plugins). That is a design decision for the real build, not something
to guess in a prototype.

**Live check:** `BS01` in `scripts/verify_package_b.py` covers only the validation half.
The coverage table marks BS01 as partial.
