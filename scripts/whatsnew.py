#!/usr/bin/env python3
"""Builds the app's What's new (WhatsNewData.kt) from WHATSNEW.md, so the app and the release notes always match."""
import re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
md = (root / "WHATSNEW.md").read_text(encoding="utf-8")
sections = []
for block in re.split(r"^## ", md, flags=re.M)[1:]:
    title_line, _, body = block.partition("\n")
    emoji, _, title = title_line.strip().partition(" ")
    bullets = [l[2:].strip() for l in body.splitlines() if l.startswith("- ")]
    if bullets: sections.append((emoji, title.strip(), bullets))
def k(s): return s.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$")
out = ["package uk.matty77o.leanline.ui.screens", "", "/** Generated from WHATSNEW.md (the release notes) by scripts/whatsnew.py, so the app and GitHub always match. */",
       "internal val WHATS_NEW: List<Triple<String, String, List<String>>> = listOf("]
for i, (e, t, b) in enumerate(sections):
    out.append(f'    Triple("{k(e)}", "{k(t)}", listOf(')
    out += [f'        "{k(x)}",' for x in b]
    out.append("    ))" + ("," if i < len(sections) - 1 else ""))
out.append(")")
(root / "app/src/main/java/uk/matty77o/leanline/ui/screens/WhatsNewData.kt").write_text("\n".join(out) + "\n", encoding="utf-8")
print(len(sections), "sections")
