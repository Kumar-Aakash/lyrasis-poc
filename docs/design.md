# Look and feel

Goal: a refined, modern version of how DSpace Angular and VIVO look today, so the POC feels
familiar to the community that will review it. The changes are deliberately small: colour
tokens, focus rings, spacing and a prototype badge. Nothing in ArchivesSpace, DSpace or VIVO
is rebranded, and no logos or web fonts are copied.

## Where the colours came from

| Token | Value | Source |
|---|---|---|
| `--lp-primary`, `--lp-link`, `--lp-focus` | #1e6f90 | DSpace Angular `dspace` theme: `$info` and `$link-color` |
| `--lp-slate` | #43515f | DSpace Angular `dspace` theme: `$primary` and `$dark` |
| `--lp-accent` | #92c642 | DSpace Angular `dspace` theme: `$success` and the header's bottom border |
| `--lp-primary-dark`, `--lp-link-hover` | #064d68 | VIVO Tenderfoot theme (teal) |
| `--lp-surface-raised` | #f6f7f4 | close to VIVO Tenderfoot's #f3f3f0 page tint, lightened |
| `--lp-highlight` | #fff9d7 | VIVO Tenderfoot (highlight cream) |
| `--lp-ink`, `--lp-ink-muted`, borders, success and danger | chosen for contrast | own choice |

The DSpace values are in `src/themes/dspace/styles/_theme_sass_variable_overrides.scss`
of the public dspace-angular repository; the VIVO values were read from the public VIVO
Tenderfoot theme source. Lyrasis's own brand
colours are **not** used. If Lyrasis shares brand guidance, only the token values in
`plugins/lyrasis_poc_theme/frontend/assets/lyrasis_poc_theme.css` and
`console/src/styles.css` need to change.

Fonts: the stack is `Noto Sans, Segoe UI, Roboto, Helvetica Neue, Arial`, so nothing is
downloaded.

## Where it applies

- **ArchivesSpace staff interface:** plugin `plugins/lyrasis_poc_theme` adds the tokens, a
  thin teal and green stripe at the top of the header, a 3px focus ring, quieter section
  headings and a badge that reads "Unofficial prototype · fictional data" (from
  `frontend/locales/en.yml`). The Package A and B plugin screens use the same tokens.
- **POC console** (`console/`, port 4300, started by `make ui`): a one-page guide to the demo
  with the latest acceptance results from `docs/scorecard.json`. Plain HTML, CSS and
  JavaScript served by nginx; no npm packages, no build step. All strings are in
  `console/src/locales/en.json`.
  Since 22 Dec 2026 it also has a "Try Package C" card: one button that runs the Package C
  Java client and shows what DSpace stored. The button is a real `<button>` (keyboard and
  screen reader ready), it is disabled only while its own request runs, and the outcome is
  announced in a `role="status"` region.
- **DSpace Angular:** left as shipped (image `dspace/dspace-angular:dspace-9.5-dist`). A
  DSpace theme would be its own Angular theme folder; that is out of scope for a pre-bid POC.

## Accessibility (WCAG 2.2 AA)

Contrast, measured with `python3 scripts/contrast_check.py` on this machine (exit 1 if any
pair fails). Text needs 4.5:1; focus rings and non-text marks need 3:1.

| Foreground | Background | Used for | Ratio | Needs | Result |
|---|---|---|---|---|---|
| `lp-ink` #1f2933 | `white` #ffffff | body text | 14.76:1 | 4.5:1 | pass |
| `lp-ink` #1f2933 | `lp-surface-raised` #f6f7f4 | text on section headings | 13.72:1 | 4.5:1 | pass |
| `lp-ink-muted` #4a5560 | `white` #ffffff | secondary text and plugin messages | 7.61:1 | 4.5:1 | pass |
| `lp-link` #1e6f90 | `white` #ffffff | links | 5.63:1 | 4.5:1 | pass |
| `lp-link` #1e6f90 | `lp-surface-raised` #f6f7f4 | links on section headings | 5.23:1 | 4.5:1 | pass |
| `lp-link-hover` #064d68 | `white` #ffffff | links on hover | 9.25:1 | 4.5:1 | pass |
| `white` #ffffff | `lp-primary` #1e6f90 | primary button text | 5.63:1 | 4.5:1 | pass |
| `white` #ffffff | `lp-primary-dark` #064d68 | primary button text on hover | 9.25:1 | 4.5:1 | pass |
| `lp-slate` #43515f | `white` #ffffff | prototype badge text and border | 8.14:1 | 4.5:1 | pass |
| `lp-success-text` #2e6b1f | `white` #ffffff | success message (plugins) | 6.48:1 | 4.5:1 | pass |
| `lp-success-ink` #2f5a0c | `lp-success-soft` #eef6e3 | success alert text | 7.31:1 | 4.5:1 | pass |
| `lp-danger-text` #a32b2b | `white` #ffffff | error message (plugins) | 7.15:1 | 4.5:1 | pass |
| `lp-ink` #1f2933 | `lp-highlight` #fff9d7 | highlighted text | 13.90:1 | 4.5:1 | pass |
| `lp-focus` #1e6f90 | `white` #ffffff | focus ring | 5.63:1 | 3.0:1 | pass |
| `lp-primary-dark` #064d68 | `white` #ffffff | top stripe | 9.25:1 | 3.0:1 | pass |
| `lp-ink-muted` #4a5560 | `lp-surface-raised` #f6f7f4 | console: secondary text on the page background | 7.08:1 | 4.5:1 | pass |
| `lp-primary` #1e6f90 | `lp-surface-raised` #f6f7f4 | console: links on the page background | 5.23:1 | 4.5:1 | pass |
| `lp-success-ink` #2f5a0c | `white` #ffffff | console: Pass result | 8.11:1 | 4.5:1 | pass |
| `lp-danger-text` #a32b2b | `lp-highlight` #fff9d7 | console: error notice | 6.73:1 | 4.5:1 | pass |

Other checks:

- **Console:** rendered in jsdom (no real browser was available on the build machine) and
  scanned with axe-core 4 using the WCAG 2.0/2.1/2.2 A and AA rules plus best practice, with
  the colour rule off (jsdom cannot compute colours; the table above covers it). Result on
  this machine: 0 violations; all 25 result rows, 3 journey steps and 4 system links drawn;
  no script errors. Two rules came back "incomplete" because jsdom cannot judge them.
- **Keyboard:** every control is a native link, button or form field. The console has a
  skip link, and its wide results tables sit in focusable scroll regions. The POC adds no
  drag-and-drop actions.
- **Reduced motion:** transitions and animations are switched off under
  `prefers-reduced-motion`.

## Not checked

- **The theme has now been looked at in a real browser,** headless Chromium 131 at 1440 x 900
  (19 Dec 2026), on the login page, the resource tree, the archival object edit form, the
  Create Digital Object modal and the console. See `docs/screenshots/`. Fixed after that
  look: the DSpace Linking heading and intro were losing their padding to ArchivesSpace's own
  sub-record styles; long URLs overflowed the console's system cards; the console heading
  sat tight under the header. Not checked: other viewport widths, and Firefox or Safari.
- Screen reader testing (NVDA, VoiceOver) has not been done.
- Zoom to 400% and text spacing (WCAG 1.4.10 and 1.4.12) have not been checked.
