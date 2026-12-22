# Package C spike: deposit a VIVO publication to DSpace by SWORD 2.0

Unofficial pre-bid prototype by TechTose. Fictional data. Not affiliated with or endorsed by
Lyrasis, ArchivesSpace, DSpace or VIVO. Licence: BSD-3-Clause (see `LICENSE`).

This is Epic 0 of TechSpec V1 v0.6: a manual Service Document read and deposit against a test
repository. There is no VIVO here. A command-line program stands in for the VIVO deposit
dialog and takes the publication's fields as flags. The Java package
(`org.vivoweb.webapp.sword`) and class names follow the spec, so the code can move into VIVO's
`api` module later.

## Build and test

Needs Java 11 or later and Maven 3.8 or later.

```bash
mvn -Pjavaclient2 package    # compiles, runs the JUnit tests, copies JavaClient2.0 jars to target/lib
mvn test                     # tests only, no JavaClient2.0
```

The JUnit tests run against a small in-process stub server, not DSpace. Each is named after
its V1 scenario (BS01, BS02, BS03, ES01 to ES04). `ConsoleButtonTest` checks the console
button's runner the same way.

## Run against the local DSpace

Start the stack first (`make up seed` from the repo root). Then, from the repo root:

```bash
set -a; . ./.env; set +a
java -jar c-vivo-spike/target/c-vivo-spike.jar service-document
java -jar c-vivo-spike/target/c-vivo-spike.jar deposit \
  --file sample-data/rao-tidal-marsh-2024.pdf \
  --publication-uri http://localhost:8083/vivo/individual/n1001 \
  --title "Tidal marsh field notes, 1971-1979: a reading" \
  --author "Rao, Meera (fictional)" --author "Okafor, Daniel (fictional)" \
  --date 2024-03-15 --date-precision year-month \
  --doi 10.99999/fictional.2024.001 --type bibo:AcademicArticle \
  --collection http://localhost:8080/server/swordv2/collection/123456789/2
```

It prints the DSpace item URL and the Website triples VIVO would add (a candidate; Gap G-15).
`SWORD_CLIENT=javaclient2` runs the same deposit through JavaClient2.0. The program refuses any
repository that is not on localhost.

Or run everything, with checks and clean-up: `make verify-c`.

## Run from the POC console

`ConsoleServer` (in `cli/`) puts the same deposit behind `POST /deposit` for the console's
"Send the paper to DSpace" button. It calls `SpikeMain` with one fixed fictional paper, then
reads the new item back from DSpace REST and returns JSON. JDK only (`com.sun.net.httpserver`).
The browser sends no input, and a request must carry `X-POC-Console: 1`, so other sites cannot
trigger it. The `Dockerfile` here builds it with Maven (tests included) and `make ui` starts it
as the `c-runner` service. Extra variables: `CONSOLE_FORWARD` (in Docker, `dspace:8080`, so the
client reaches DSpace at localhost:8080 as on the host), `CONSOLE_DEMO_FILE`, `CONSOLE_DEMO_COLLECTION`,
`DSPACE_REST_URL`, `CONSOLE_RUNNER_PORT` (default 8090). This is a demo aid, not part of
TechSpec V1.

| Variable | Default |
|---|---|
| `SWORD_SERVICE_DOCUMENT_URL` | `http://localhost:8080/server/swordv2/servicedocument` |
| `SWORD_USERNAME`, `SWORD_PASSWORD` | fall back to `DSPACE_SERVICE_USER`, `DSPACE_SERVICE_PASSWORD` |
| `SWORD_CLIENT` | `jdk` (or `javaclient2`) |
| `SWORD_WEBSITE_LINK_TEXT` | `Campus Repository (demo)` |
| `SWORD_DEFAULT_COLLECTION` | none |
| `SWORD_ENABLED` | `true` |

## Mapping (PDF deposits)

| VIVO | Sent as | DSpace field |
|---|---|---|
| `bibo:title`, else `rdfs:label` | `dcterms:title` | `dc.title` |
| author labels | `dcterms:creator` | `dc.contributor.author` |
| date, cut to its Vitro precision | `dcterms:date` | `dc.date` |
| `bibo:doi` | `dcterms:identifier` as `https://doi.org/...` | `dc.identifier` |
| `bibo:abstract` | `dcterms:description` | `dc.description` |
| `rdf:type` | `dcterms:type` (simple label) | `dc.type` |

A METS ZIP is sent as is with packaging `http://purl.org/net/sword/package/METSDSpaceSIP`;
DSpace reads the metadata from the package.

## Not in this spike

- The VIVO servlet, admin screen, endpoint store and Freemarker templates.
- Writing the Website into VIVO (the triples are printed for review; Gap G-15).
- ES06 and ES07 (Gap G-06): NOT IN POC.

See `../docs/sword-client-decision.md` and `../docs/gap-notes/V1-*.md`.
