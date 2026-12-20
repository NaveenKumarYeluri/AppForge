#!/usr/bin/env python3
"""Print text/content-desc nodes from a uiautomator dump XML."""

import html
import io
import os
import re
import sys

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

default = os.path.join(os.environ.get("TEMP", "."), "ui.xml")
path = sys.argv[1] if len(sys.argv) > 1 else default
text = open(path, encoding="utf-8").read()

for match in re.finditer(r"<node[^>]*>", text):
    tag = match.group(0)
    t = re.search(r'text="([^"]*)"', tag)
    d = re.search(r'content-desc="([^"]*)"', tag)
    b = re.search(r'bounds="([^"]*)"', tag)
    c = re.search(r'clickable="([^"]*)"', tag)
    txt = html.unescape(t.group(1)) if t and t.group(1) else (
        html.unescape(d.group(1)) if d and d.group(1) else ""
    )
    if txt:
        print(repr(txt), b.group(1) if b else "", "click=" + (c.group(1) if c else ""))
