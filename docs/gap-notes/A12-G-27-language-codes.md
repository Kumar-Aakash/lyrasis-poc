# A1-2 G-27: DSpace language codes copied only when they are already 3 letters

**Spec (A1-2 v0.8):** the mapping table maps `dc.language` to the new Digital Object's
`lang_materials[].language_and_script.language` as optional, "map ISO codes (G-27)". Gap
G-27 says the code to validate incoming language codes and convert them to the current
ArchivesSpace model will not be included in the spec and stays an implementation gap.

**What the POC does:** `LinkBatch` in
`plugins/dspace_linking/frontend/models/dspace_linking/link_batch.rb` reads
`dc.language.iso` (then `dc.language`), lower-cases each value and copies it only when it
is exactly three letters a-z. Anything else (for example the 2-letter `en` that DSpace
submission forms usually store, or `en_US`) is skipped, and the Digital Object is still
created without a language.

**Why:** ArchivesSpace's language field is a controlled list of ISO 639-2 (3-letter)
codes. Sending a value that is not on the list fails validation and would block the whole
link, which is worse than leaving the optional language out. Converting ISO 639-1 to
639-2 needs a lookup table and a rule for codes with two 639-2 forms (bibliographic vs
terminology, e.g. `fre`/`fra`), which is exactly what G-27 leaves open.

**Observed in the demo data:** all 20 seeded DSpace items carry `dc.language.iso = en`
(the 2-letter form), so in the live run every Digital Object is created without a language.

**Tests:** two `G-27 ...` examples in `plugins/dspace_linking/frontend/spec/link_batch_spec.rb` cover the copy and skip rule.

**Suggested for the real build:** a 639-1 to 639-2/B table, plus a warning line in the
link report when a code is skipped, so staff can see that a language was dropped.
