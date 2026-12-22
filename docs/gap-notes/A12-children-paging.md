# A1-2 BS-02: DSpace Linking reads only the first page of children

**Spec (A1-2 v0.8, BS-02):** the DSpace Linking section lists each immediate child of the
Resource or Archival Object so the user can link a DSpace item to each one.

**What the POC does:** `Runtime.children_of` in
`plugins/dspace_linking/frontend/models/dspace_linking/runtime.rb` reads the same tree
"waypoint" endpoint the staff tree uses, with `offset=0` only. ArchivesSpace 4.2.1 sets
the waypoint size to 200 (`WAYPOINT_SIZE` in the backend's `model/large_tree.rb`, seen in
the local container). So a parent with more than 200 immediate children shows only the
first 200.

**Observed in the demo data:** the fictional Rao collection has 5 top-level children and
Box 4 has 3, so the limit is never reached here.

**Open question for the spec:** should the section page through children (read further
waypoints on scroll or with a "Load more" button), or is linking at more than 200 children
under one parent out of scope? A batch screen with hundreds of rows also raises a usability
and accessibility question (keyboard path through a very long table).
