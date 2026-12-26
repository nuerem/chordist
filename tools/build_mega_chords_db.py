#!/usr/bin/env python3
"""Builds mega_chords_index.json from the open-source chords-db dataset.

Source: tombatossals/chords-db (MIT, see tools/chords_seed/chords-db_LICENSE.txt)
plus locally searched voicings for alternate tunings. The script first tries
to download a fresh chords-db tarball from codeload.github.com; when the
network is unavailable it falls back to the committed offline seed
(tools/chords_seed/guitar.json.gz), so builds stay reproducible offline.

Output voicings carry frets/fingers/barre/capo/MIDI notes per tuning.
Standard-tuning positions come straight from chords-db; Drop D, Half-Step
Down, Open G and DADGAD voicings are searched in 4-fret windows against the
quality pitch-class sets and pitch-verified before emission.

Run:  python3 tools/build_mega_chords_db.py
"""
import gzip, io, itertools, json, os, sys, tarfile, urllib.request

ROOT = os.path.join(os.path.dirname(__file__), "..")
OUT = os.path.join(ROOT, "app/src/main/assets/data/mega_chords_index.json")
SEED = os.path.join(ROOT, "tools/chords_seed/guitar.json.gz")
TARBALL_URL = "https://codeload.github.com/tombatossals/chords-db/tar.gz/refs/heads/master"

OPEN_MIDI = [40, 45, 50, 55, 59, 64]
TUNINGS = {
    "standard": [40, 45, 50, 55, 59, 64],
    "dropd": [38, 45, 50, 55, 59, 64],
    "halfstep": [39, 44, 49, 54, 58, 63],
    "openg": [38, 43, 50, 55, 59, 62],
    "dadgad": [38, 45, 50, 55, 57, 62],
}
SUFFIX_TO_QUALITY = {
    "major": "maj", "minor": "min", "dim": "dim", "dim7": "dim7", "aug": "aug",
    "sus2": "sus2", "sus4": "sus4", "sus2sus4": "sus4", "7sus4": "7sus4",
    "7": "7", "maj7": "maj7", "m7": "m7", "m7b5": "m7b5", "6": "6", "m6": "m6",
    "9": "9", "m9": "m9", "11": "11", "13": "13", "add9": "add9",
    "5": "5", "maj9": "maj9", "m11": "m11", "m": "min",
}
QUALITY_INTERVALS = {
    "maj": (0, 4, 7), "min": (0, 3, 7), "dim": (0, 3, 6), "dim7": (0, 3, 6, 9),
    "aug": (0, 4, 8), "sus2": (0, 2, 7), "sus4": (0, 5, 7), "7sus4": (0, 5, 7, 10),
    "7": (0, 4, 7, 10), "maj7": (0, 4, 7, 11), "m7": (0, 3, 7, 10),
    "m7b5": (0, 3, 6, 10), "6": (0, 4, 7, 9), "m6": (0, 3, 7, 9),
    "9": (0, 4, 7, 10, 2), "m9": (0, 3, 7, 10, 2), "11": (0, 4, 7, 10, 2, 5),
    "13": (0, 4, 7, 10, 2, 9), "add9": (0, 4, 7, 2), "5": (0, 7),
    "maj9": (0, 4, 7, 11, 2), "m11": (0, 3, 7, 10, 2, 5),
}
ROOT_PC = {"C": 0, "Csharp": 1, "Db": 1, "D": 2, "Eb": 3, "E": 4, "F": 5,
           "Fsharp": 6, "Gb": 6, "G": 7, "Ab": 8, "A": 9, "Bb": 10, "B": 11}
DISPLAY_ROOT = {"Csharp": "C#", "Fsharp": "F#"}

def load_source():
    try:
        print("Trying fresh chords-db download...")
        with urllib.request.urlopen(TARBALL_URL, timeout=60) as resp:
            data = resp.read()
        tf = tarfile.open(fileobj=io.BytesIO(data), mode="r:gz")
        member = next(m for m in tf.getmembers() if m.name.endswith("lib/guitar.json"))
        return json.loads(tf.extractfile(member).read().decode()), "downloaded chords-db master"
    except Exception as e:
        print(f"Download unavailable ({e}); using committed offline seed.")
        with gzip.open(SEED, "rt") as f:
            return json.load(f), "offline seed tools/chords_seed/guitar.json.gz"

def assign_fingers(frets, barre):
    fingers = [0] * 6
    used = {1} if barre else set()
    for i in sorted(range(6), key=lambda k: frets[k] if frets[k] > 0 else 99):
        f = frets[i]
        if f <= 0:
            fingers[i] = 0
        elif barre and f == barre:
            fingers[i] = 1
        else:
            nxt = 2
            while nxt in used and nxt <= 4:
                nxt += 1
            fingers[i] = min(nxt, 4)
            used.add(fingers[i])
    return fingers

def pitch_ok(frets, tuning, root_pc, quality):
    want = {(root_pc + iv) % 12 for iv in QUALITY_INTERVALS.get(quality, (0, 4, 7))}
    got = {(tuning[i] + f) % 12 for i, f in enumerate(frets) if f >= 0}
    return root_pc in got and got <= want and len(got) >= min(3, len(want))

def search_voicing(root_pc, quality, tuning, base):
    choices = [[-1] + list(range(base, base + 4)) for _ in range(6)]
    best = None
    for combo in itertools.product(*choices):
        played = [f for f in combo if f > 0]
        if len(played) < 3 or len(set(played)) > 4:
            continue
        if pitch_ok(list(combo), tuning, root_pc, quality):
            pcs = {(tuning[i] + f) % 12 for i, f in enumerate(combo) if f >= 0}
            if len(pcs) >= len(QUALITY_INTERVALS.get(quality, ())):
                return list(combo)
            best = best or list(combo)
    return best

def main():
    src, provenance = load_source()
    chords = src["chords"]
    voicings = []
    seen = set()
    for root_key, entries in chords.items():
        root_pc = ROOT_PC.get(root_key)
        if root_pc is None:
            continue
        root_name = DISPLAY_ROOT.get(root_key, root_key)
        for entry in entries:
            suffix = entry.get("suffix", "major")
            quality = SUFFIX_TO_QUALITY.get(suffix, "maj")
            display_suffix = {"maj": "", "min": "m"}.get(quality, suffix)
            name = root_name + display_suffix
            for pos in entry.get("positions", []):
                frets = pos.get("frets", [])
                if len(frets) != 6:
                    continue
                key = (name, "standard", tuple(frets))
                if key in seen:
                    continue
                seen.add(key)
                barres = pos.get("barres") or []
                voicings.append({
                    "chordName": name, "root": root_name, "quality": quality,
                    "tuning": "standard", "frets": frets,
                    "fingers": pos.get("fingers") or assign_fingers(frets, barres[0] if barres else 0),
                    "barreFret": barres[0] if barres else 0,
                    "baseFret": pos.get("baseFret", 1),
                    "capo": bool(pos.get("capo")),
                    "midi": pos.get("midi", []),
                    "source": "chords-db",
                })
    # Alternate tunings: searched voicings for the most useful qualities.
    root_names = ["C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"]
    for tuning_name, tuning in TUNINGS.items():
        if tuning_name == "standard":
            continue
        for pc, root_name in enumerate(root_names):
            for quality in ("maj", "min", "7", "m7", "sus4", "sus2", "5"):
                suffix = {"maj": "", "min": "m"}.get(quality, quality)
                name = root_name + suffix
                for base in (0, 2, 5):
                    found = search_voicing(pc, quality, tuning, base)
                    if not found:
                        continue
                    key = (name, tuning_name, tuple(found))
                    if key in seen:
                        continue
                    seen.add(key)
                    barre = min([f for f in found if f > 0], default=0)
                    voicings.append({
                        "chordName": name, "root": root_name, "quality": quality,
                        "tuning": tuning_name, "frets": found,
                        "fingers": assign_fingers(found, barre if sum(1 for f in found if f == barre) >= 2 else 0),
                        "barreFret": barre if sum(1 for f in found if f == barre) >= 2 else 0,
                        "baseFret": base + 1, "capo": False,
                        "midi": [tuning[i] + f for i, f in enumerate(found) if f >= 0],
                        "source": "searched-alt-tuning",
                    })
                    break
    out = {
        "generatedFrom": provenance,
        "attribution": "tombatossals/chords-db (MIT License) - see Open Source Licenses screen",
        "tunings": list(TUNINGS.keys()),
        "voicingCount": len(voicings),
        "voicings": voicings,
    }
    with open(OUT, "w") as f:
        json.dump(out, f, indent=1, ensure_ascii=False)
    per_tuning = {}
    for v in voicings:
        per_tuning[v["tuning"]] = per_tuning.get(v["tuning"], 0) + 1
    print(f"Wrote {len(voicings)} voicings to {OUT}")
    print("Per tuning:", per_tuning)
    if len(voicings) < 500:
        print("WARNING: fewer voicings than expected", file=sys.stderr)

if __name__ == "__main__":
    main()
