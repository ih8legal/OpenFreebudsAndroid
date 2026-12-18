#!/usr/bin/env python3
"""Describe what changed upstream since the last sync, for the pull request body.

Usage: upstream_report.py <last-synced-sha> <new-upstream-sha> <output.md> [profiles-report.md]
Run from the repository root with the upstream remote already fetched.
"""
import pathlib
import re
import subprocess
import sys

last, new, out = sys.argv[1:4]
profiles_report = sys.argv[4] if len(sys.argv) > 4 else None


def git(*args):
    return subprocess.run(["git", *args], check=True, capture_output=True, text=True).stdout.strip()


def norm(text):
    return re.sub(r"[^a-z0-9]", "", text.lower())


commits = git("log", "--no-merges", "--format=- %h %s", f"{last}..{new}", "--", "docs/devices", "openfreebuds/driver/huawei").splitlines()
docs_changed = git("diff", "--name-status", last, new, "--", "docs/devices").splitlines()

# Models documented upstream that have no profile in the Kotlin port.
profiles = "\n".join(f.read_text() for f in sorted(pathlib.Path("app/src/main/kotlin/io/github/ih8legal/openfreebuds/device").glob("*Profile*.kt")))
known = {norm(s) for s in re.findall(r'"([^"\n]+)"', profiles)}
known |= {norm(s.removeprefix("HUAWEI ")) for s in re.findall(r'"([^"\n]+)"', profiles)}
missing = []
for f in sorted(pathlib.Path("docs/devices").glob("*.md")):
    name = f.stem.replace("_", " ")
    if norm(name) not in known and norm(name.removeprefix("HUAWEI ")) not in known:
        missing.append(name)

lines = ["Automated import of the supported-devices documentation from "
         "[melianmiko/OpenFreebuds](https://github.com/melianmiko/OpenFreebuds).", ""]
lines += [f"Upstream range: `{last[:7]}..{new[:7]}`", ""]
lines += ["### Documentation changes", ""] + ([f"- `{l}`" for l in docs_changed] or ["- none"]) + [""]
lines += ["### Upstream commits touching devices or the Huawei driver", ""] + (commits or ["- none"]) + [""]
if profiles_report and pathlib.Path(profiles_report).exists():
    lines += [pathlib.Path(profiles_report).read_text().rstrip(), ""]
elif missing:
    lines += ["### Documented upstream but no Kotlin profile found", ""]
    lines += [f"- {m}" for m in missing]
    lines += [""]
lines += ["Changes to upstream's handlers (anything outside `per_model`) still need porting by hand; review them on the `upstream` branch."]
pathlib.Path(out).write_text("\n".join(lines) + "\n")
print("\n".join(lines))
