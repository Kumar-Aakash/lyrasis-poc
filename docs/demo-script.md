# Demo script: Professor Rao's papers through A, B and C

A walkthrough of about 15 minutes for a reviewer. Unofficial prototype, fictional data, all
on your own machine. Professor Meera Rao, her colleagues and her papers are made up.

## Before you start

```bash
make env up seed ui
```

Open the console at http://localhost:4300 in one tab and the ArchivesSpace staff UI at
http://localhost:8081 in another (log in as `admin` / `admin`). The DSpace UI is at
http://localhost:4000.

What is in the systems after `make seed`:

- **ArchivesSpace:** resource "Professor Meera Rao papers (fictional)" (RAO-001) with Boxes 1
  to 5. Box 4 "Field work" has three children: Field notebooks, Narmada survey photographs,
  Coastal wetlands photographs.
- **DSpace:** community with two collections, "Correspondence and Writings" and "Photographs
  and Field Media", holding 20 fictional items such as "Rao field notebooks, 1962-1968".

## 1. Package A: link the two systems (about 5 minutes)

Story: an archivist has digitised Box 4. The scans are already in DSpace. They want each
child record in ArchivesSpace to point at its DSpace item, and DSpace to point back.

1. Open the Rao resource, select **Box 4: Field work** in the tree, choose **Edit**.
2. Scroll to **Rao Demo DSpace Linking** under Instances. Point out: three rows, one per
   child, nothing saved yet.
3. In the **Field notebooks** row, type `notebooks`. Pick "Rao field notebooks, 1962-1968".
4. In the **Rao Demo DSpace Search** panel, choose the "Photographs and Field Media"
   collection, search `Narmada`, and drag the result onto **Narmada survey photographs**.
   Show the keyboard path too: the result's **Link to** menu does the same thing.
5. **Save.** The message reports how many links were saved and how many Digital Objects
   were created.
6. Show both sides:
   - ArchivesSpace: the child now has a Digital Object instance. Its Identifier and File
     Version are the DSpace item URL (`http://localhost:4000/handle/...`).
   - DSpace: open the item. `dc.identifier.uri` now holds the public ArchivesSpace URL of the
     Digital Object (`http://localhost:8082/repositories/2/digital_objects/...`).
7. Talking point (ES-06): if DSpace fails during save, the ArchivesSpace link is kept and the
   user sees a warning. Nothing is rolled back. `make verify-a` proves this against the real
   systems.

## 2. Package B: deposit a new file from ArchivesSpace (about 4 minutes)

Story: a new scan of the coastal wetlands photographs is not in DSpace yet.

1. Edit **Coastal wetlands photographs** (under Box 4).
2. **Add Digital Object** instance, then **Create**. Point out the **Upload File Version**
   button: it checked the DSpace Service Document before turning on.
3. Choose `sample-data/rao-tidal-marsh-2024.pdf` and the "Photographs and Field Media"
   collection. **Upload File Version.**
4. The Identifier and File Version fill in with the new DSpace item URL. Type a Title (the
   spec leaves it to the user, see `docs/gap-notes/A34-mode-a-title.md`), for example
   "Coastal wetlands photographs, new scan 2024". **Create and Link**, then save.
5. Open the URL: the item in DSpace has the archival object's title, dates and creator, and
   the PDF.
6. Talking point: DSpace 9.5 refuses the one-request multipart deposit, so the plugin sends
   the metadata, then the file, then "finished". If the file step fails, the half-made item
   is deleted. See `docs/gap-notes/A34-two-step-deposit.md`.

## 3. Package C: deposit a VIVO publication (about 4 minutes)

Story: Professor Rao's 2024 article is in VIVO. The library wants a copy in DSpace and a
link back in VIVO.

```bash
make build-c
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

1. `service-document` lists the collections and what each accepts.
2. `deposit` prints `status=DEPOSITED` and the item URL. Open it in DSpace: title, both
   authors, date cut to year and month (2024-03), DOI as a `https://doi.org/` link, type
   "Article", and the PDF.
3. It also prints the Turtle that VIVO would store to show the "Website" link on the
   publication page. Talking point: writing it into VIVO is Gap G-15, NOT IN POC.
4. Talking point: the same deposit runs through JavaClient2.0 (`SWORD_CLIENT=javaclient2`),
   but that library pulls in 43 jars (19,856 KB, measured) including old log4j 1.2 and
   commons-httpclient 3.1. See `docs/sword-client-decision.md`.

**Without a terminal:** on the console (http://localhost:4300), under "Try Package C", select
**Send the paper to DSpace**. It runs the same client with the same paper and shows the title,
authors and date that DSpace stored, plus **Open the new item in DSpace**. Select
**Show the Java client output** for the Website triples. Talking point: the button is a demo
aid; the real VIVO deposit dialog is NOT IN POC.

Items made in this step stay in DSpace. `make verify-c` makes and removes its own.

## 4. Close on the console (1 minute)

Run `make verify`, reload http://localhost:4300 and show the results table: every live
check, named after its spec scenario, with the time it took on this machine. Then show the
coverage table in the README, including what is NOT IN POC and why.

## Resetting between demos

`make reset` (asks first, deletes all demo data), then `make up seed ui`.
