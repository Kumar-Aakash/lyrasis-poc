# Running the POC

How to run each part of the prototype, what runs where, and how the same plugins would go
onto existing installs. Run the commands from the repository root. For the short version,
see the [README](../README.md#quick-start).

## What runs where

All ports are bound to `127.0.0.1`, so nothing is reachable from other machines.

| Port | Service | Image |
|---|---|---|
| 8080 | DSpace REST API and SWORD v2 server, `http://localhost:8080/server` | `dspace/dspace:dspace-9.5` (+ `postgres:15`, `dspace/dspace-solr`) |
| 4000 | DSpace Angular UI (`make ui`) | `dspace/dspace-angular:dspace-9.5-dist` |
| 8081 | ArchivesSpace staff UI | `archivesspace/archivesspace:4.2.1` (+ `mysql:8.0`, `archivesspace/solr:4.2.1`) |
| 8082 | ArchivesSpace public UI | same container |
| 8089 | ArchivesSpace REST API | same container |
| 4300 | POC console (`make ui`) | built from `console/` (nginx) |

The three ArchivesSpace plugins are mounted read-only from `plugins/`, and the ArchivesSpace
settings come from `infra/archivesspace/config/config.rb`. DSpace's SWORD v2 server is switched
on through environment variables in `docker-compose.yml`. Inside Docker, ArchivesSpace talks
to DSpace at `http://dspace:8080/server`.

Accounts (all created by `make seed`, passwords from `.env`):

| Account | Where | Used for |
|---|---|---|
| `DSPACE_ADMIN_EMAIL` | DSpace site admin | seeding and the verify scripts only |
| `DSPACE_SERVICE_USER` | DSpace, collection admin of the two Rao collections (not site admin) | ArchivesSpace's calls to DSpace (A and B) and the Package C client |
| `admin` | ArchivesSpace admin | you, and the seed and verify scripts |

## Running each part

### Package A: link ArchivesSpace and DSpace records

1. `make up seed`, then log in to http://localhost:8081.
2. Open the resource "Professor Meera Rao papers (fictional)", select **Box 4: Field work** in
   the tree and choose **Edit**.
3. Under Instances, the **DSpace Linking** section lists Box 4's three children. Type in a
   row (for example "notebooks") to search DSpace, or use the **Rao Demo DSpace Search** panel
   with a collection, then drag a result onto a row. Without a mouse, use the result's
   **Link to** menu.
4. **Save.** ArchivesSpace creates (or reuses) a Digital Object whose Identifier and File
   Version point at the DSpace item, links it to the child, and writes the public
   ArchivesSpace Digital Object URL into the item's `dc.identifier.uri` in DSpace.
5. Check both sides: the Digital Object in the staff or public UI, and the item in DSpace
   (http://localhost:4000, or `http://localhost:8080/server/api/core/items/<uuid>`).

Settings: `AppConfig[:dspace_linking]` in `infra/archivesspace/config/config.rb` (keyed by
repository code; see [gap note A12-BS-01](gap-notes/A12-BS-01-config.md)). After editing
a plugin or the config: `make restart-aspace` (about a minute).

### Package B: SWORD 2.0 deposit from ArchivesSpace

1. In the staff UI, edit an archival object (for example **Coastal wetlands photographs**
   under Box 4).
2. Add an Instance of type Digital Object and choose **Create**. The Create Digital Object form
   has an **Upload File Version** button. It stays disabled, with the reason, if SWORD is not
   configured or the Service Document cannot be read.
3. Choose a file (PDF, JPEG, PNG, TIFF, ZIP or plain text, up to 50 MB, as set in
   `config.rb`; for example `sample-data/rao-tidal-marsh-2024.pdf`) and a collection, then **Upload File Version**. The
   plugin sends the record's Dublin Core and then the file to DSpace in three SWORD 2.0
   requests and fills in the Identifier and File Version with the new public item URL.
4. **Create and Link**, then save the archival object.

Settings: `AppConfig[:sword_deposit]` in the same `config.rb`; the Service Document URL is
`SWORD_SERVICE_DOCUMENT_URL` in `docker-compose.yml`.

### Package C: Java SWORD client for VIVO publications

```bash
make build-c                     # mvn -Pjavaclient2 package in c-vivo-spike/
set -a; . ./.env; set +a         # the client reads its account from the environment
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

It prints the DSpace item URL and the candidate Website triples (Gap G-15). There is no VIVO
in this POC: the publication URI is only a label, nothing is sent to port 8083. Add
`SWORD_CLIENT=javaclient2` to run the same deposit through JavaClient2.0. The client refuses
any repository that is not on localhost. More options: [c-vivo-spike/README.md](../c-vivo-spike/README.md).

**Or press a button.** After `make ui`, the console at http://localhost:4300 has a
"Send the paper to DSpace" button under "Try Package C". It runs the same Java client (in the
`c-runner` container) with this same fictional paper, then shows what DSpace stored (title,
authors, date, DOI, handle) and a link to the new item on http://localhost:4000. If it fails,
it shows the client's message, for example the spec's authentication message. Each press makes
one new item. The button is a demo aid, not a VIVO screen: the VIVO deposit dialog is still
NOT IN POC.

### Console and DSpace Angular

`make ui` builds the console from `console/`, builds the Package C runner from
`c-vivo-spike/` (Maven inside Docker, tests included) and starts DSpace Angular. The console
reads `docs/scorecard.json`, which the verify scripts rewrite after every live run, so reload
it after `make verify`. The runner has no port on your machine: the console forwards the
button's request to it, and inside its container localhost:8080 is forwarded to DSpace so the
client works as it does on the command line. After changing Java code, rebuild it with
`docker compose --profile ui up -d --build c-runner`.

### Everyday commands

| Command | What it does |
|---|---|
| `make ps` / `make logs` | show the containers / follow their logs |
| `make stop` | stop everything, keep the data |
| `make down` | remove the containers, keep the data volumes |
| `make reset` | remove the containers and **all** demo data (asks first); then `make up seed` |
| `make restart-aspace` | reload the ArchivesSpace plugins after an edit |

## Running without Docker

Docker is the only setup that was run end to end. These are the equivalent steps on
existing installs; **they were not tried on the build machine.** Use test systems only.

**ArchivesSpace 4.2.1 (zip distribution):**

1. Copy `plugins/dspace_linking`, `plugins/sword_deposit` and (optionally)
   `plugins/lyrasis_poc_theme` into `archivesspace/plugins/`.
2. Copy the `AppConfig[:plugins]`, `AppConfig[:dspace_linking]` and `AppConfig[:sword_deposit]`
   blocks from `infra/archivesspace/config/config.rb` into your `config/config.rb`, and set
   the environment variables they read (`DSPACE_BASE_URL`, `DSPACE_PUBLIC_SERVER_URL`,
   `DSPACE_UI_URL`, `DSPACE_SERVICE_USER`, `DSPACE_SERVICE_PASSWORD`,
   `SWORD_SERVICE_DOCUMENT_URL`) before starting ArchivesSpace.
3. Restart ArchivesSpace. The plugins use no extra gems.

**DSpace 9.x backend:**

1. Set `swordv2-server.enabled = true` in `local.cfg` and restart.
2. Create a service account (`dspace user -a ...`) and make it collection admin of the
   collections ArchivesSpace should search and deposit into (what
   `scripts/dspace_grant_service.py` does through the REST API).
3. If ArchivesSpace runs on another host, add it to `proxies.trusted.ipranges` and
   `rest.cors.allowed-origins` as needed.

**Package C** needs only Java and a DSpace with SWORD v2 on localhost: point
`SWORD_SERVICE_DOCUMENT_URL`, `SWORD_USERNAME` and `SWORD_PASSWORD` at it and run the jar as
above. This one was run directly on the build machine (outside Docker) by `make verify-c`.

**The specs** need no Docker at all: `make test`.
