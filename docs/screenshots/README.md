# Screens in demo order

Real screenshots of the running POC, taken on 19 Dec 2026 with headless Chromium
(Playwright 1.49.1 Docker image) against the local Docker stack, on fresh demo data
(`make reset`, then `make up seed ui`). Viewport 1440 x 900. Nothing is a mockup. The order
follows `docs/demo-script.md`. Fictional data only.

| # | Screen | What it shows |
|---|--------|---------------|
| 01 | `01-console-home.png` | POC console at :4300: the three demo steps and links to each system. |
| 02 | `02-archivesspace-login-themed.png` | ArchivesSpace 4.2.1 login with the POC theme: stripe, primary blue, "Unofficial prototype · fictional data" badge. |
| 03 | `03-a-linking-section.png` | Package A: the DSpace Linking section on Box 4, one row per child, nothing saved yet. |
| 04 | `04-a-search-as-you-type.png` | Typing "notebooks" in the Field notebooks row lists matching DSpace items. |
| 05 | `05-a-first-link-chosen.png` | The chosen item shows as a token with a clear button. |
| 06 | `06-a-collection-search.png` | Collection search: "Photographs and Field Media", query "Narmada", one result with its "Link to" menu. |
| 07 | `07-a-drag-and-drop.png` | The result dragged onto the Narmada row (a real HTML drag in Chromium). |
| 08 | `08-a-keyboard-path.png` | Keyboard path: the result's "Link to" menu plus Link fills the Coastal wetlands row without dragging. It was cleared again before saving, to follow the demo script. |
| 09 | `09-a-saved.png` | After Save: "DSpace links: 2 of 2 saved, 2 new digital object(s)." The tree shows the Digital Object column. |
| 10 | `10-a-archivesspace-instance.png` | ArchivesSpace: Narmada survey photographs now has a Digital Object instance. |
| 11 | `11-a-dspace-write-back.png` | DSpace Angular: the Narmada item's `dc.identifier.uri` now also holds the ArchivesSpace public URL of the Digital Object. |
| 12 | `12-b-upload-file-version-button.png` | Package B: Create Digital Object from Coastal wetlands photographs. "Upload File Version" sits beside "Add File Version", with the collection picker. |
| 13 | `13-b-identifier-filled.png` | After the SWORD 2.0 deposit the Identifier holds the new DSpace item URL. |
| 14 | `14-b-file-version-filled.png` | The File Version row holds the same URL, with Publish ticked, and the success message. |
| 15 | `15-b-title-typed.png` | The user types a Title (the spec leaves it to the user, see `docs/gap-notes/A34-mode-a-title.md`). |
| 16 | `16-b-created-and-linked.png` | After Create and Link the new Digital Object is linked in Instances. |
| 17 | `17-b-saved.png` | The archival object saved. |
| 18 | `18-b-dspace-item.png` | DSpace: the deposited item with title, creator, date and description from the archival object, and the PDF. |
| 19 | `19-c-java-client-output.png` | Package C: terminal output of the Java client (Service Document, deposit, candidate VIVO "Website" triples, Gap G-15). Rendered from the captured text; one JVM start-up line about the recording machine's network settings is left out. |
| 20 | `20-c-dspace-item.png` | DSpace: the deposited article with both authors, date cut to 2024-03, DOI as a link, type Article, and the PDF. |
| 21 | `21-console-results.png` | Console after `make verify`: A 9 of 9, B 7 of 7, C 9 of 9 live checks passed, each named after its spec scenario. |
| 22 | `22-c-console-button.png` | Added 22 Dec 2026: the console's "Try Package C" button after one press. The Java client deposited the paper; the page shows what DSpace stored and links to the new item. |

How they were made: the Playwright scripts drove the real UI (log in, type, drag, choose a
file, save). They are not in the repo and are not automated tests.
