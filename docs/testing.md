# Tests, live checks and measurements

## Tests and acceptance checks

| Command | What runs | Needs |
|---|---|---|
| `make test-a` | Package A RSpec, 26 examples, against in-memory fakes of DSpace and ArchivesSpace | Ruby + rspec |
| `make test-b` | Package B RSpec, 21 examples, same approach | Ruby + rspec |
| `make test-c` | Package C JUnit 5, 30 tests, against a stub SWORD server started inside the test | Java + Maven |
| `make verify-a` | 9 live checks: drives the real ArchivesSpace staff UI over HTTP and checks DSpace over REST | `make up seed` |
| `make verify-b` | 7 live checks: real deposits to the local DSpace, then removes what it made | `make up seed` |
| `make verify-c` | 9 live checks: runs the Java client against the local DSpace, then removes what it made | `make up seed`, Java |
| `make contrast` | WCAG 2.2 contrast check for every colour pair the UI uses (24 pairs) | Python |

Every test and check is named after its spec scenario ID first (for example
`ES-06 keeps ArchivesSpace link when DSpace PATCH fails`). The verify scripts write
`docs/scorecard.json`.

**What is not tested automatically.** The browser JavaScript in the two ArchivesSpace
plugins has no automated test: the typeahead dropdown, selecting and clearing a link, drag
and drop with its keyboard alternative, and the Upload File Version button filling in the
form. The live checks send the same HTTP requests that JavaScript sends, so the server side
is covered. On 19 Dec 2026 every one of these was driven by hand-written Playwright scripts
in headless Chromium against the local stack, and worked; the screens are in
[the screenshots](screenshots/README.md). That run found and fixed three bugs (see
below). It is still not a repeatable test, so those scenarios stay "UI only" in the tables.

Bugs found by looking at the screens in a real browser, all fixed:

- The Collection box in the DSpace Linking section was marked `required`, so the browser
  refused to save any archival object until a collection was chosen, even with nothing to
  link. It is now required only for the search button.
- "Upload File Version" also triggered ArchivesSpace's own "add a row" handler, leaving an
  empty required File Version row that blocked Create and Link.
- On a record with no children, the search panel showed with nothing to link to. It is now
  hidden there.

## Measured on the build machine

Measured on 18 Dec 2026 on the build machine (Linux x86_64, Docker), with the rows marked
22 Dec measured again after the Package C console button was added. Times on your machine
will differ.

| What | Result |
|---|---|
| Offline tests | A 26/26, B 21/21, C 30/30 pass (C on 22 Dec) |
| Live checks (`make verify`) | A 9/9, B 7/7, C 9/9 pass; the whole run took 33 s, with Maven's downloads already cached |
| Fresh clone, empty data: `make env up seed ui verify` (Docker images already downloaded) | 4 min 10 s, every check passed |
| `make restart-aspace` (ArchivesSpace back after a plugin change) | 53 to 55 s |
| Package C jar | 70,990 bytes, no runtime dependencies (JDK `java.net.http`) |
| JavaClient2.0 0.9.3 with its dependencies | 43 jars, 19,856 KB on disk |
| Contrast (22 Dec) | 24 of 24 colour pairs meet WCAG 2.2 AA |
| Console accessibility scan (axe-core in jsdom, contrast rule off) | 0 violations |
| Console with a Package C result shown (22 Dec, axe-core 4.14.1 in headless Chromium, WCAG A/AA and best practice) | 0 violations |
| Package C console button, deposit time inside the runner (22 Dec, 3 presses in a row) | 0.9 to 1.2 s; the first press after the runner starts was slower (3.6 to 4.6 s seen) |

Per-check timings are in `docs/scorecard.json` and on the console.
