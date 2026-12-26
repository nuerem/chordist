#!/usr/bin/env python3
"""Surface instrumented-test failures from JUnit XML reports as annotations."""
import glob
import sys
import xml.etree.ElementTree as ET

patterns = [
    "app/build/outputs/androidTest-results/**/*.xml",
    "app/build/reports/androidTests/**/*.xml",
]
files = []
for pat in patterns:
    files += glob.glob(pat, recursive=True)
print(f"androidtest_digest: {len(files)} xml file(s)")

found = 0
for f in files:
    try:
        root = ET.parse(f).getroot()
    except Exception as e:
        print(f"::error::unparseable test report {f}: {e}")
        continue
    for tc in root.iter("testcase"):
        for bad in list(tc.iter("failure")) + list(tc.iter("error")):
            found += 1
            msg = (bad.get("message") or "")[:500]
            txt = (bad.text or "").replace("\n", "|")[:1100]
            print(f"::error::TEST {tc.get('classname')}#{tc.get('name')} ({f}): {msg} || {txt}")
if found == 0:
    print("androidtest_digest: no <failure>/<error> nodes found (process may have died mid-run; see logcat scan)")
sys.exit(0)
