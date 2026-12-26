#!/usr/bin/env python3
"""Parse app/build/reports/lint-results-debug.xml and surface Error issues.

Prints one GitHub workflow annotation per error (file/line aware) and writes
a markdown digest to /tmp/lint-errors.md for PR-commenting. Exit 0 always:
this is a diagnostic aid, the Gradle exit code decides the step result.
"""
import os
import sys
import xml.etree.ElementTree as ET

REPORT = "app/build/reports/lint-results-debug.xml"

try:
    root = ET.parse(REPORT).getroot()
except Exception as e:
    print(f"::error::lint XML unavailable: {e}")
    sys.exit(0)

cwd = os.getcwd() + "/"
lines = []
for issue in root.iter("issue"):
    if issue.get("severity") != "Error":
        continue
    loc = issue.find("location")
    f = (loc.get("file") or "") if loc is not None else "?"
    ln = (loc.get("line") or "1") if loc is not None else "1"
    msg = f"[{issue.get('id')}] {issue.get('message')}"
    rel = f.replace(cwd, "")
    lines.append(f"- `{rel}:{ln}` — **{issue.get('id')}**: {issue.get('message')}")
    print(f"::error file={rel},line={ln},title=Lint {issue.get('id')}::{msg}")

run_id = os.environ.get("GITHUB_RUN_ID", "")
md = f"### Lint errors from CI run {run_id}\n\n"
md += "\n".join(lines) if lines else "(lint XML contains no Error issues; the failure came from unit tests — see the run log)"
try:
    with open("/tmp/lint-errors.md", "w") as fh:
        fh.write(md)
except Exception:
    pass
print(md)
print(f"lint_digest: {len(lines)} error(s)")
