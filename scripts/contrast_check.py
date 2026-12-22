#!/usr/bin/env python3
# SPDX-License-Identifier: ECL-2.0
"""Checks WCAG 2.2 contrast for the colour pairs the POC UI uses, reading the --lp-* tokens
from the theme CSS. Prints a Markdown table; exits 1 if a pair is below its threshold.
Text needs 4.5:1 (1.4.3); focus rings and control borders need 3:1 (1.4.11)."""
import re, sys, pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
CSS = ROOT / 'plugins/lyrasis_poc_theme/frontend/assets/lyrasis_poc_theme.css'
tokens = dict(re.findall(r'--(lp-[a-z0-9-]+):\s*(#[0-9a-fA-F]{6})', CSS.read_text()))
tokens['white'] = '#ffffff'

# The console (console/src/styles.css) must use the same values as the theme.
CONSOLE = ROOT / 'console/src/styles.css'
if CONSOLE.exists():
    for name, value in re.findall(r'--(lp-[a-z0-9-]+):\s*(#[0-9a-fA-F]{6})', CONSOLE.read_text()):
        if tokens.get(name, value).lower() != value.lower():
            sys.exit(f'console token {name} is {value} but the theme says {tokens[name]}')

PAIRS = [  # (foreground, background, use, minimum)
    ('lp-ink', 'white', 'body text', 4.5),
    ('lp-ink', 'lp-surface-raised', 'text on section headings', 4.5),
    ('lp-ink-muted', 'white', 'secondary text and plugin messages', 4.5),
    ('lp-link', 'white', 'links', 4.5),
    ('lp-link', 'lp-surface-raised', 'links on section headings', 4.5),
    ('lp-link-hover', 'white', 'links on hover', 4.5),
    ('white', 'lp-primary', 'primary button text', 4.5),
    ('white', 'lp-primary-dark', 'primary button text on hover', 4.5),
    ('lp-slate', 'white', 'prototype badge text and border', 4.5),
    ('lp-success-text', 'white', 'success message (plugins)', 4.5),
    ('lp-success-ink', 'lp-success-soft', 'success alert text', 4.5),
    ('lp-danger-text', 'white', 'error message (plugins)', 4.5),
    ('lp-ink', 'lp-highlight', 'highlighted text', 4.5),
    ('lp-focus', 'white', 'focus ring', 3.0),
    ('lp-primary-dark', 'white', 'top stripe', 3.0),
    ('lp-ink-muted', 'lp-surface-raised', 'console: secondary text on the page background', 4.5),
    ('lp-primary', 'lp-surface-raised', 'console: links on the page background', 4.5),
    ('lp-success-ink', 'white', 'console: Pass result', 4.5),
    ('lp-danger-text', 'lp-highlight', 'console: error notice', 4.5),
    ('white', 'lp-slate', 'console: Package C button while it runs', 4.5),
    ('lp-ink', 'lp-success-soft', 'console: Package C result text', 4.5),
    ('lp-ink-muted', 'lp-success-soft', 'console: Package C result labels', 4.5),
    ('lp-primary', 'lp-success-soft', 'console: Package C result links', 4.5),
    ('lp-ink-muted', 'lp-highlight', 'console: Package C error details', 4.5),
]

def lum(hex_):
    rgb = [int(hex_[i:i + 2], 16) / 255 for i in (1, 3, 5)]
    lin = [c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4 for c in rgb]
    return 0.2126 * lin[0] + 0.7152 * lin[1] + 0.0722 * lin[2]

def ratio(a, b):
    la, lb = sorted((lum(a), lum(b)), reverse=True)
    return (la + 0.05) / (lb + 0.05)

failed = 0
print('| Foreground | Background | Used for | Ratio | Needs | Result |')
print('|---|---|---|---|---|---|')
for fg, bg, use, need in PAIRS:
    r = ratio(tokens[fg], tokens[bg])
    ok = r >= need
    failed += not ok
    print(f'| `{fg}` {tokens[fg]} | `{bg}` {tokens[bg]} | {use} | {r:.2f}:1 | {need}:1 | {"pass" if ok else "FAIL"} |')
sys.exit(1 if failed else 0)
