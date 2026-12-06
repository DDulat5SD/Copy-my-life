"""Fails if a relative link or image target in any Markdown file does not exist.

Run from the repository root:  python scripts/check_links.py
Reads every tracked and untracked (not ignored) *.md file, skips fenced code blocks, external URLs, mailto: and
in-page anchors, and checks that each relative target is a file or directory known to Git or on disk.
"""
import os
import re
import subprocess
import sys
import urllib.parse

root = subprocess.check_output(["git", "rev-parse", "--show-toplevel"], text=True).strip()
listed = subprocess.check_output(["git", "ls-files", "-co", "--exclude-standard"], cwd=root, text=True, encoding="utf-8").splitlines()
known = set(listed)
folders = set()
for path in listed:
    parent = os.path.dirname(path)
    while parent:
        folders.add(parent)
        parent = os.path.dirname(parent)
broken = []
checked = 0
for markdown in (p for p in listed if p.endswith(".md") and os.path.exists(os.path.join(root, p))):
    text = re.sub(r"```.*?```", "", open(os.path.join(root, markdown), encoding="utf-8").read(), flags=re.S)
    for match in re.finditer(r"!?\[[^\]]*\]\(([^)\s]+)(?:\s+\"[^\"]*\")?\)", text):
        target = match.group(1)
        if re.match(r"^(https?:|mailto:|#)", target):
            continue
        target = urllib.parse.unquote(target.split("#")[0])
        if not target:
            continue
        checked += 1
        resolved = os.path.normpath(os.path.join(os.path.dirname(markdown), target)).replace("\\", "/")
        if resolved not in known and resolved not in folders:
            broken.append((markdown, target))
print("%d relative links checked, %d broken" % (checked, len(broken)))
for item in broken:
    print("BROKEN", item)
sys.exit(1 if broken else 0)
