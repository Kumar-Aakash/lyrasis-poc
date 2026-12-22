# Demo videos, in order

Screen recordings of the POC running on a fresh local Docker stack, recorded on 22 Dec 2026.
Unofficial prototype, fictional data (Professor Meera Rao and her papers are made up). There is
no voiceover: each clip opens with a title card and has a caption bar naming each step.

**Start here:** [00-poc-explainer.mp4](00-poc-explainer.mp4) (2:32, 1920x1080, 32 MB) is a short
infographic overview of the whole POC, with chapters for Packages A, B and C, the live test
results and the upstream contributions. It has a synthetic voiceover with captions and generated
background music. The clips below show each step as a full screen recording.

Watch them in this order. Together they follow [docs/demo-script.md](../demo-script.md).

| # | Clip | Length | What it shows |
|---|------|--------|---------------|
| 01 | [01-setup-and-env.mp4](01-setup-and-env.mp4) | 0:23 | A fresh clone of the repository (recorded on the working branch, before it was merged into `main`), its folders, `make help`, `make env` (local passwords written; values hidden on screen), Docker and Compose versions. |
| 02 | [02-make-up-containers.mp4](02-make-up-containers.mp4) | 0:49 | `make up` on a clean machine: images pulled, volumes and containers created, DSpace 9.5 and ArchivesSpace 4.2.1 answering, then the container list with ports. |
| 03 | [03-make-ui-and-images.mp4](03-make-ui-and-images.mp4) | 0:17 | `make ui` builds and starts the DSpace Angular UI, the POC console and the Package C runner; then every image the POC uses, with sizes, and all nine containers. |
| 04 | [04-make-seed.mp4](04-make-seed.mp4) | 0:29 | `make seed` loads the fictional Rao papers: the DSpace community, two collections and 20 items; the ArchivesSpace resource with Boxes 1 to 5. Ends with the 20 item titles read from the DSpace REST API. |
| 05 | [05-localhosts-tour.mp4](05-localhosts-tour.mp4) | 0:55 | Every localhost: the POC console (:4300), ArchivesSpace staff (:8081) and public (:8082), the DSpace Angular UI (:4000) and the DSpace REST API (:8080/server). |
| 06 | [06-package-a-linking.mp4](06-package-a-linking.mp4) | 1:44 | Package A (TechSpec A1-2): the DSpace Linking section on Box 4, search as you type, collection search, drag and drop, the keyboard "Link to" path, Save, then both sides: the Digital Object in ArchivesSpace and the ArchivesSpace URL written back into the DSpace item. |
| 07 | [07-package-b-sword-deposit.mp4](07-package-b-sword-deposit.mp4) | 1:52 | Package B (TechSpec A3-4): Create Digital Object on Coastal wetlands photographs, Upload File Version by SWORD 2.0, Identifier and File Version filled with the new DSpace URL, Title typed, Create and Link, Save, then the new item and its PDF in DSpace. |
| 08 | [08-package-c-vivo-deposit.mp4](08-package-c-vivo-deposit.mp4) | 1:03 | Package C (TechSpec V1, Epic 0): the console's "Send the paper to DSpace" button runs the Java SWORD 2.0 client; what DSpace stored, the client's own output with the candidate VIVO "Website" triples (Gap G-15), then the item in DSpace. |
| 09 | [09-make-verify.mp4](09-make-verify.mp4) | 0:35 | `make verify` runs every live acceptance check against the running stack, each named after its spec scenario: A 9 of 9, B 7 of 7, C 9 of 9 passed. |
| 10 | [10-console-results.mp4](10-console-results.mp4) | 0:39 | The same results on the POC console, package by package, with the time each check took. |

Total: about 8 minutes 47 seconds, 18 MB. MP4 (H.264). Terminal clips are 1280x720; browser
clips are 1440x810.

## How they were made

- **Terminal clips (01 to 04, 09):** the real commands, captured with `script` while they ran
  and replayed through a terminal emulator into video. Long waits (image pulls, start-up) are
  shortened; nothing else is changed. The prompt name `demo@lyrasis-poc` is a neutral label.
- **Browser clips (05 to 08, 10):** headless Chromium (Playwright 1.49.1 Docker image) driving
  the real UIs on localhost: typing, choosing, dragging, uploading the sample PDF and saving.
  The red circle shows the pointer; the blue caption bar is added on top of the page.
- The recording machine's DSpace UI could not load Google Fonts, so DSpace shows a fallback
  font. Nothing else differs from a normal run.
- Each clip opens with a TechTose title card; the terminal clips keep a TechTose title bar on top.
- Clips 05 to 10 ran on fresh demo data (`make reset`, then `make up seed ui`), in this order,
  so the handles and record numbers follow on from each other.
