# Scenario coverage

Every scenario in the three TechSpecs, with what the prototype does about it. Tests and live
checks are named after these scenario IDs, so each row can be traced to the code.


"Pass" means a passing test or live check exists and was run on the build machine.
"UI only" means the scenario lives in browser JavaScript that no automated test runs yet (it was seen working in headless Chromium, see the screenshots).

### Package A: TechSpec A1-2 v0.8

| Scenario | Status | Where |
|---|---|---|
| BS-01 Administrator configures the DSpace integration | NOT IN POC (settings in `config.rb`) | [gap note](gap-notes/A12-BS-01-config.md) |
| BS-02 Open DSpace Linking on a Resource or AO | Pass | verify-a (first 200 children: [gap note](gap-notes/A12-children-paging.md)) |
| BS-03 Save with no provisional links is a no-op | Pass | RSpec, verify-a |
| BS-04 Typeahead search from a child input | Pass (server side); dropdown UI only | RSpec, verify-a |
| BS-05 Select a typeahead result | UI only | |
| BS-06 Clear a provisional link | UI only | |
| BS-07 Search within a required Collection | Pass (server side); panel UI only | RSpec, verify-a |
| BS-08 Drag and drop a result onto a child input | UI only (keyboard path: Link to menu) | |
| BS-09 Save: find-or-create Digital Objects, link children, write back | Pass | RSpec, verify-a |
| BS-10 First DSpace call bootstraps auth | Pass | RSpec |
| ES-01 DSpace auth failure | Pass | RSpec |
| ES-02 Search returns 0 results | Pass | RSpec, verify-a |
| ES-03 Collection search without a Collection | Pass (server refuses); UI message UI only | verify-a |
| ES-04 Child AO fetch fails (404) | Pass | RSpec |
| ES-05 Digital Object create fails | Pass | RSpec |
| ES-06 DSpace PATCH fails after ArchivesSpace success | Pass | RSpec, verify-a |
| ES-07 Same DSpace item on several children | Pass | RSpec, verify-a |
| ES-08 Drag onto an input that already has a link | UI only | |
| G-27 language codes | 3-letter codes copied, others skipped | RSpec, [gap note](gap-notes/A12-G-27-language-codes.md) |

### Package B: TechSpec A3-4 v0.12 (Mode A, single file)

| Scenario | Status | Where |
|---|---|---|
| BS-01 Administrator configures a SWORD endpoint | Partial: Service Document validation passes; settings in `config.rb` | verify-b, [gap note](gap-notes/A34-BS-01-config.md) |
| BS02 Batch of files to many records | NOT IN POC | |
| BS03 Batch of files to one record | NOT IN POC | |
| BS04 Deposit a single file | Pass (button fills the form: UI only) | RSpec, verify-b |
| BS05 Batch deposit with URIs and report | NOT IN POC | |
| ES01 SWORD not configured | Pass (server side); disabled button UI only | RSpec |
| ES02 Endpoint HTTP or SWORD error | Pass | RSpec, verify-b |
| ES03 Auth failure | Pass | RSpec, verify-b |
| ES04 Missing required metadata | Pass | RSpec, verify-b |
| ES05 Deposit worked but ArchivesSpace save failed (batch) | NOT IN POC | |

DSpace 9.5 refuses the one-request multipart deposit, so B uses three requests:
[gap note](gap-notes/A34-two-step-deposit.md).

### Package C: TechSpec V1 v0.6, Epic 0

| Scenario | Status | Where |
|---|---|---|
| Epic 0 manual Service Document read and deposit | Pass, with the JDK client and with JavaClient2.0 | verify-c |
| BS01 Configure a SWORD endpoint | Pass for reading and listing the Service Document; VIVO admin screen NOT IN POC | JUnit, verify-c |
| BS02 Select a publication to deposit | Pass for file checks and mapping; VIVO dialog NOT IN POC | JUnit |
| BS03 Deposit to a SWORD v2 server | Pass (PDF with Dublin Core, and METS ZIP) | JUnit, verify-c; also from the console button (JUnit) |
| ES01 Feature disabled | Pass | JUnit, verify-c |
| ES02 IR HTTP or SWORD error | Pass | JUnit, verify-c |
| ES03 Auth failure | Pass | JUnit, verify-c; also from the console button (JUnit) |
| ES04 MIME or packaging rejected | Pass | JUnit, verify-c |
| ES06 Publication already in IR (G-06) | NOT IN POC | |
| ES07 Other deposit failure (G-06) | NOT IN POC | |
| Writing the Website into VIVO (G-15) | NOT IN POC: triples printed only | [gap note](gap-notes/V1-G-15-website-triples.md) |

The spec's JavaClient2.0 multipart sample is refused by DSpace 9.5 (HTTP 405):
[gap note](gap-notes/V1-multipart-refused.md). Which client to use:
[sword-client-decision.md](sword-client-decision.md).
