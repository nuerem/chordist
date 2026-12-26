#!/usr/bin/env python3
"""Generates GitHub Release notes from the bundled changelog dataset.

Usage: python3 tools/release_notes.py 2.0.0

Reads app/src/main/assets/data/bundled_changelog.json (the same file the
in-app What's New offline fallback uses) and renders grouped markdown.
Falls back to sensible generic notes when the version is not listed yet.
"""
import json, os, sys

ROOT = os.path.join(os.path.dirname(__file__), "..")
CHANGELOG = os.path.join(ROOT, "app/src/main/assets/data/bundled_changelog.json")

def main():
    version = (sys.argv[1] if len(sys.argv) > 1 else "2.0.0").lstrip("v")
    releases = []
    if os.path.exists(CHANGELOG):
        with open(CHANGELOG) as f:
            releases = json.load(f)
    match = next((r for r in releases if r.get("version") == version), None)

    lines = []
    if match:
        lines.append(f"# FretFlow 3D v{version} - {match.get('codename', '')}".rstrip())
        lines.append("")
        lines.append("Fully offline 3D guitar trainer: photoreal studio, articulated hands, Karplus-Strong audio, 3,500+ chord voicings, interactive tabs and a follow-along engine. No account, no ads.")
        lines.append("")
        for group, items in match.get("groups", {}).items():
            lines.append(f"## {group}")
            lines.append("")
            for item in items:
                lines.append(f"- {item}")
            lines.append("")
    else:
        lines.append(f"# FretFlow 3D v{version}")
        lines.append("")
        lines.append("Update installed in place from GitHub Releases - your practice history, custom progressions and tabs are preserved.")
        lines.append("")

    lines.append("## Install")
    lines.append("")
    lines.append("Download `FretFlow3D-v" + version + "-release.apk` below (verify with `checksums.txt`), allow installs for FretFlow 3D once, and open the APK. The in-app updater (Settings > Check for updates) can also fetch and install this release for you.")
    lines.append("")
    lines.append("## Open source")
    lines.append("")
    lines.append("alphaTab (MPL-2.0), VexFlow (MIT), chords-db (MIT), Three.js (MIT). Full attribution lives in the app under Settings > Licenses.")
    print("\n".join(lines))

if __name__ == "__main__":
    main()
