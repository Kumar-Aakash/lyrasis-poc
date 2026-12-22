# Lyrasis CST Interoperability Phase II: proof of concept

> **Unofficial pre-bid prototype by TechTose Software Solutions, prepared for the Lyrasis CST
> Interoperability Phase II RFP. Fictional data. Not affiliated with or endorsed by Lyrasis,
> ArchivesSpace, DSpace or VIVO.** Everything runs on your own machine in Docker; no public
> ArchivesSpace, DSpace or VIVO server is ever called.

This repository shows how we would approach the three packages in the RFP, built against the
official ArchivesSpace 4.2.1 and DSpace 9.5 Docker images. One fictional collection, the
**Professor Meera Rao papers**, goes through all three:

| Package | TechSpec | What the prototype does | Code |
|---|---|---|---|
| **A** | A1-2 v0.8, bidirectional linking | From an ArchivesSpace record, search DSpace, link items to the record's children (typeahead, collection search, drag and drop with a keyboard alternative) and save. ArchivesSpace gets a Digital Object pointing at the DSpace item; DSpace gets the ArchivesSpace URL back in `dc.identifier.uri`. | [`plugins/dspace_linking/`](plugins/dspace_linking/) (ArchivesSpace plugin, Ruby) |
| **B** | A3-4 v0.12, SWORD deposit from ArchivesSpace (Mode A) | On the Create Digital Object form, **Upload File Version** deposits one file to DSpace by SWORD 2.0 and fills in the Identifier and File Version with the new DSpace item URL. | [`plugins/sword_deposit/`](plugins/sword_deposit/) (ArchivesSpace plugin, Ruby) |
| **C** | V1 v0.6, Epic 0, VIVO SWORD deposit | A Java client, in VIVO's package naming, reads the DSpace Service Document, deposits a VIVO-style publication (title, authors, date, DOI, PDF) by SWORD 2.0 and prints the "Website" triples VIVO would store. Runs from the command line or from a button on the POC console. | [`c-vivo-spike/`](c-vivo-spike/) (Java 11, Maven, JUnit 5) |

Every automated test and live check is named after its TechSpec scenario ID (for example
`ES-06 keeps ArchivesSpace link when DSpace PATCH fails`), and every scenario the prototype
does not cover is marked NOT IN POC with the reason.

![How the pieces fit: ArchivesSpace with the three POC plugins, DSpace 9.5, the Package C Java client and the POC console, all on one machine](docs/architecture.png)

## See it without running it

- **Explainer video** (2:32, with voiceover and captions): [docs/videos/00-poc-explainer.mp4](docs/videos/00-poc-explainer.mp4).
  The whole POC in one short overview: Packages A, B and C, the live test results and the
  upstream contributions.

  [![POC explainer video: Packages A, B and C on one collection, one machine](docs/videos/00-poc-explainer-poster.png)](docs/videos/00-poc-explainer.mp4)

- **Demo videos** (about 9 minutes in total, no voiceover): [docs/videos/](docs/videos/README.md).
  With five minutes to spare, watch
  [06 Package A](docs/videos/06-package-a-linking.mp4),
  [07 Package B](docs/videos/07-package-b-sword-deposit.mp4) and
  [08 Package C](docs/videos/08-package-c-vivo-deposit.mp4).
- **Screenshots** of every step, in demo order: [docs/screenshots/](docs/screenshots/README.md).
- **Walkthrough script** (about 15 minutes): [docs/demo-script.md](docs/demo-script.md).
- **Scenario-by-scenario coverage** of all three TechSpecs:
  [docs/scenario-coverage.md](docs/scenario-coverage.md).
- **Gap notes**: what we observed where a TechSpec leaves a question open (for example G-15,
  G-27, and DSpace 9.5 refusing multipart SWORD deposits): [docs/gap-notes/](docs/gap-notes/).

## Quick start

Prerequisites: Docker with Compose v2, `make`, `curl`, Python 3.9+, Ruby 3.x (the seed script;
add the `rspec` gem for the offline tests), and Java 11+ with Maven 3.8+ for Package C on the
command line. `docker-compose.yml` gives ArchivesSpace a 2 GB Java heap and DSpace 1.5 GB, plus
their databases and Solr, so give Docker plenty of memory. The first start downloads the
images and takes several minutes.

```bash
git clone https://github.com/Kumar-Aakash/lyrasis-poc.git
cd lyrasis-poc
make env      # writes .env with random local passwords (gitignored)
make up       # starts DSpace 9.5 and ArchivesSpace 4.2.1, waits until both answer
make seed     # loads the fictional Rao papers into both (safe to run again)
make ui       # DSpace Angular UI on :4000 and the POC console on :4300
make verify   # runs every live acceptance check for A, B and C
```

Then open:

- **POC console:** http://localhost:4300, a one-page guide with the latest check results and a
  button that runs Package C
- **ArchivesSpace staff UI:** http://localhost:8081, log in as `admin` / `admin`
  (ArchivesSpace's own first-start default, local only); the Rao resource is at
  http://localhost:8081/resources/1
- **DSpace Angular UI:** http://localhost:4000 (the DSpace admin email and password are in
  your `.env`)

`make help` lists every target. `make reset` removes all demo data (it asks first).
Per-package steps, ports and accounts are in [docs/running.md](docs/running.md).

## How to verify it

| Command | What it proves | Needs |
|---|---|---|
| `make test` | Offline tests: Package A RSpec (26 examples), Package B RSpec (21), Package C JUnit 5 (30), against in-memory fakes and a stub SWORD server | Ruby with rspec, Java and Maven; no Docker |
| `make verify` | Live checks against the running stack: A 9, B 7, C 9. They drive the real ArchivesSpace staff UI over HTTP, deposit into the real DSpace, check both sides over REST, then remove what they made | `make up seed` |
| `make contrast` | WCAG 2.2 AA contrast for every colour pair the UI uses | Python |

`make verify` rewrites `docs/scorecard.json`, which the console shows. On the build machine
every offline test and every live check passed (latest live run: 22 Dec 2026), and a fresh
clone with empty data went from `make env` to all checks passing in 4 minutes 10 seconds with
the Docker images already downloaded (18 Dec 2026). Times on your machine will differ. Details, and what is not tested
automatically, are in [docs/testing.md](docs/testing.md).

## What it covers, and what it does not

| | Covered by tests and live checks | Seen working in a browser, no automated test yet | Not in the POC |
|---|---|---|---|
| **A** (A1-2) | BS-02, BS-03, BS-09, BS-10, ES-01, ES-02, ES-04 to ES-07; server side of BS-04, BS-07 and ES-03; the G-27 language-code rule | BS-05, BS-06, BS-08, ES-08, and the browser side of BS-04, BS-07 and ES-03 | BS-01 admin screen (settings are in `config.rb`) |
| **B** (A3-4) | BS04 single-file deposit, ES01 to ES04; BS-01 Service Document validation | The button filling in the form; the disabled-button message (ES01) | BS-01 admin screen; batch and folder modes (BS02, BS03, BS05, ES05) |
| **C** (V1) | Epic 0 with both the JDK client and JavaClient2.0; BS01 Service Document; BS02 file checks and mapping; BS03 deposit (PDF with Dublin Core, and METS ZIP); ES01 to ES04 | | VIVO admin screen and deposit dialog; ES06, ES07 (G-06); writing the Website into VIVO (G-15: the triples are printed, not stored) |

The full table, with where each scenario is tested, is in
[docs/scenario-coverage.md](docs/scenario-coverage.md).

**Known limits of this prototype.** The browser JavaScript in the two ArchivesSpace plugins was
driven by hand-written browser scripts and seen working (see the screenshots and videos), but
has no repeatable automated test. Screen reader testing, 400% zoom and browsers other than
Chromium have not been checked. Package C has no VIVO instance: the client stands in for the
VIVO deposit dialog. DSpace Angular runs as shipped, without a theme.

## What the full build would add

Following the RFP's deliverables and the gaps listed above:

- **Package A:** settle with the community whether the linking ships as a plugin (as here) or
  in the ArchivesSpace core, add the BS-01 settings screen with a safe place for the DSpace
  credentials, resolve G-27 (ISO 639-1 to 639-2 conversion) and the open question of records
  with more than 200 children.
- **Package B:** all three deposit modes, including batch and folder deposits with their
  report (BS02, BS03, BS05, ES05), and the settings screen.
- **Package C:** the work inside VIVO and Vitro themselves: the admin settings, the deposit
  dialog, duplicate handling (G-06) and writing the Website back (G-15), plus a dependency check
  of JavaClient2.0 against a real VIVO build (see
  [docs/sword-client-decision.md](docs/sword-client-decision.md)).
- **Across all three:** unit and integration tests in each project's own test stack, including
  automated browser tests for the new screens; WCAG 2.2 AA and security review; development in
  public repositories under the Lyrasis-designated GitHub organization, with pull requests that
  follow each project's contribution guidelines, and documentation for community review.

## Design decisions

- **Stacks kept as the communities run them.** ArchivesSpace plugins in Ruby with the standard
  plugin layout and plain RSpec (like the bundled `lcnaf` plugin), no new gems. Package C is
  Java 11 with Maven and JUnit 5, in VIVO's package name (`org.vivoweb.webapp.sword`), so it can
  move into VIVO's `api` module. DSpace and DSpace Angular are the official 9.5 images,
  unchanged.
- **SWORD 2.0 behind an adapter interface** in both the Ruby plugin and the Java client, as the
  TechSpecs ask. The 3.0 adapter is a placeholder that refuses, so 3.0 can be added later
  without touching the callers.
- **No new runtime dependencies for Package C by default.** The default SWORD client uses only
  the JDK; JavaClient2.0, the library the spec names, is an optional build profile because it
  brings in end-of-life libraries. Both passed the same live deposit.
- **Settings in `config.rb`, not admin screens,** for both ArchivesSpace plugins in this
  prototype, because an admin screen needs a safe place to keep the DSpace password. See the
  BS-01 gap notes.
- **A light, familiar look.** Colour tokens taken from the DSpace Angular and VIVO themes, a
  focus ring and a "Unofficial prototype · fictional data" badge; nothing is rebranded. See
  [docs/design.md](docs/design.md).
- **Secrets only in `.env`** (gitignored, written by `make env`). No password is printed or
  logged, and every port is bound to `127.0.0.1`.

## Repository layout

```
docker-compose.yml         the whole local stack (ports bound to 127.0.0.1)
Makefile                   every command (make help)
plugins/dspace_linking/    Package A ArchivesSpace plugin, with spec/
plugins/sword_deposit/     Package B ArchivesSpace plugin, with spec/
plugins/lyrasis_poc_theme/ look and feel for the ArchivesSpace staff UI
c-vivo-spike/              Package C Java client (BSD-3-Clause)
console/                   POC console (static HTML, CSS and JavaScript on nginx)
infra/                     ArchivesSpace config.rb and the DSpace seed (structure and items)
scripts/                   seeding, live checks, sample files, contrast check
sample-data/               fictional PDF and METS ZIP used for deposits
docs/                      architecture, videos, screenshots, demo script, running and
                           testing notes, scenario coverage, gap notes, design notes
```

The TechSpec PDFs are Lyrasis's documents and are not republished here.

## Licence

As the RFP asks, the code uses the licence of the project it targets: the Educational
Community License 2.0 (ArchivesSpace's licence) for the repository and the ArchivesSpace
plugins ([LICENSE](LICENSE)), and the BSD 3-Clause License (VIVO's licence) for
[`c-vivo-spike/`](c-vivo-spike/LICENSE). Copyright and third-party notes are in
[NOTICE](NOTICE).
