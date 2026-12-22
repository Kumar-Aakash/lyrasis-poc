# A3-4 BS04: Mode A leaves the Digital Object Title to the user

**Spec (A3-4 v0.12):** BS04 says that after the deposit the plugin populates the File
Version's File URI and the Identifier of the new, unsaved Digital Object. The "AS record
fields written per mode" table says the same for Mode A: Identifier = URI plus a File
Version. Only Mode C sets the Title (to the file name, A-17). Nothing says what Mode A puts
in the Digital Object Title.

**Observed:** in headless Chromium against the local stack (19 Dec 2026), the deposit
filled the Identifier and the File Version, but the Create Digital Object form still had
an empty Title. Title is required in ArchivesSpace, so "Create and Link" stays blocked
until the user types one.

**What the POC does:** it follows the spec and does not fill the Title. The success
message now says "Add a Title if it is empty, then select Create and Link", and the demo
script has a step to type one.

**Open question for Lyrasis:** should Mode A prefill the Title, for example from the host
record's title (as the SWORD `dc:title` already is) or from the file name (as Mode C does)?
Either is a one-line change in `sword_deposit.js`.
