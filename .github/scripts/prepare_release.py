#!/usr/bin/env python3
"""Bump the app version, roll CHANGELOG.md and write the store changelog.

Usage: prepare_release.py 1.2.3 [release-notes-output-path]
versionCode = major * 10000 + minor * 100 + patch.
"""
import datetime
import pathlib
import re
import sys

version = sys.argv[1].lstrip("v")
m = re.fullmatch(r"(\d+)\.(\d+)\.(\d+)", version)
if not m:
    sys.exit(f"Version must look like 1.2.3, got {version!r}")
major, minor, patch = map(int, m.groups())
code = major * 10000 + minor * 100 + patch

gradle = pathlib.Path("app/build.gradle.kts")
text = gradle.read_text()
text, n1 = re.subn(r"versionCode = \d+", f"versionCode = {code}", text)
text, n2 = re.subn(r'versionName = "[^"]*"', f'versionName = "{version}"', text)
if n1 != 1 or n2 != 1:
    sys.exit("Could not find versionCode/versionName in app/build.gradle.kts")
gradle.write_text(text)

changelog = pathlib.Path("CHANGELOG.md")
log = changelog.read_text()
head = "## Unreleased"
if head not in log:
    sys.exit("CHANGELOG.md has no '## Unreleased' section")
start = log.index(head) + len(head)
nxt = re.search(r"^## ", log[start:], re.M)
end = start + nxt.start() if nxt else len(log)
body = log[start:end].strip()
notes = body or "Maintenance release."
today = datetime.date.today().isoformat()
log = log[: log.index(head)] + f"{head}\n\n## {version} ({today})\n\n{notes}\n\n" + log[end:].lstrip("\n")
changelog.write_text(log.rstrip() + "\n")

# Store changelog: plain text, wrapped bullets joined, at most 500 characters (F-Droid / Play limit).
bullets, current = [], None
for line in notes.splitlines():
    if line.startswith("- "):
        current = line[2:].strip()
        bullets.append(current)
    elif line.strip() and bullets:
        bullets[-1] += " " + line.strip()
short, size = [], 0
for b in bullets or [notes]:
    entry = f"- {b}"
    if size + len(entry) + 1 > 480:
        break
    short.append(entry)
    size += len(entry) + 1
store = pathlib.Path(f"fastlane/metadata/android/en-US/changelogs/{code}.txt")
store.write_text("\n".join(short or [f"- {notes[:470]}"]) + "\n")

if len(sys.argv) > 2:
    pathlib.Path(sys.argv[2]).write_text(notes + "\n")
print(f"version={version} code={code}")
