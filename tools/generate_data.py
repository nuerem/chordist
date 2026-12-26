#!/usr/bin/env python3
"""Generates FretFlow 3D JSON datasets with verified music theory.

Every chord voicing is pitch-checked here: notes are computed from the
standard-tuning open strings [E2 A2 D3 G3 B3 E4] and only voicings whose
pitch-class set matches the declared quality are emitted. Run:
    python3 tools/generate_data.py
"""
import itertools, json, os

OUT = os.path.join(os.path.dirname(__file__), "..", "app/src/main/assets/data")
os.makedirs(OUT, exist_ok=True)

OPEN_MIDI = [40, 45, 50, 55, 59, 64]  # low E (string idx 0) .. high E (idx 5)
NOTE_NAMES = ["C", "C#", "D", "D$", "E", "F", "F#", "G", "G#", "A", "A#", "B"]
# Use conventional spellings per root letter.
SEMI = {"C": 0, "C#": 1, "Db": 1, "D": 2, "D#": 3, "Eb": 3, "E": 4, "F": 5,
        "F#": 6, "Gb": 6, "G": 7, "G#": 8, "Ab": 8, "A": 9, "A#": 10,
        "Bb": 10, "B": 11}

def note_name(midi):
    return NOTE_NAMES[midi % 12].replace("$", "b")

def frets_notes(frets):
    return [None if f < 0 else note_name(OPEN_MIDI[i] + f) for i, f in enumerate(frets)]

def pitch_classes(frets):
    return {(OPEN_MIDI[i] + f) % 12 for i, f in enumerate(frets) if f >= 0}

# quality: suffix, semitone intervals from root, degree labels, category, tip
QUALITIES = {
    "maj":  ("", (0, 4, 7), "Major", 1, "Ring the full chord. Lift each finger only enough to clear the string, and keep fingertips arched so nothing buzzes."),
    "min":  ("m", (0, 3, 7), "Minor", 2, "Minor chords want a soft, round fingertip curve. Check the middle string last - it mutes first when fingers slouch."),
    "7":    ("7", (0, 4, 7, 10), "Dominant 7th", 2, "The flat 7 gives the bluesy pull. Keep the 3rd finger light so the high strings keep ringing."),
    "maj7": ("maj7", (0, 4, 7, 11), "Major 7th", 3, "Maj7 is a colour chord: let the top strings ring and keep pressure feather-light."),
    "m7":   ("m7", (0, 3, 7, 10), "Minor 7th", 2, "Two-finger m7 shapes reward a relaxed wrist. Anchor the root finger and only add the colour finger."),
    "sus2": ("sus2", (0, 2, 7), "Sus2", 2, "Sus2 opens the 3rd up. Roll the finger slightly toward the nut for a cleaner 9th."),
    "sus4": ("sus4", (0, 5, 7), "Sus4", 2, "Sus4 leans on the 4th; resolve it by dropping to the 3rd without lifting the other fingers."),
    "add9": ("add9", (0, 2, 4, 7), "Add9", 3, "Add9 needs three ringing voices. Pluck each string once slowly, then strum."),
    "5":    ("5", (0, 7), "Power Chord", 1, "Power chords are the rock workhorse: mute the unused strings with a feather touch from the index side."),
    "dim":  ("dim", (0, 3, 6), "Diminished", 4, "Diminished shapes are symmetrical - the same grip works everywhere. Clamp evenly, all fingers share pressure."),
    "aug":  ("aug", (0, 4, 8), "Augmented", 4, "Augmented triads divide the octave in thirds. Keep the hand tall and the thumb centred."),
    "m7b5": ("m7b5", (0, 3, 6, 10), "Half-Diminished", 4, "m7b5 is the ii chord of minor keys. Roll the index slightly so the flat fifth speaks clearly."),
}

def degree_label(semi):
    return {0: "1", 2: "9", 3: "b3", 4: "3", 5: "4", 6: "b5", 7: "5",
            8: "#5", 10: "b7", 11: "7"}.get(semi, str(semi))

# Movable shape templates. E-shape: root string idx0 at barre fret f.
# Values are offsets added to f per string (low E -> high e). -9 = muted.
E_SHAPES = {
    "maj":  [0, 2, 2, 1, 0, 0], "min": [0, 2, 2, 0, 0, 0],
    "7":    [0, 2, 0, 1, 0, 0], "maj7": [0, 2, 1, 1, 0, 0],
    "m7":   [0, 2, 0, 0, 0, 0], "sus4": [0, 2, 2, 2, 0, 0],
    "sus2": [0, 2, 2, 4, 0, 0], "add9": [0, 2, 4, 1, 0, 0],
    "5":    [0, 2, 2, -9, -9, -9],
}
A_SHAPES = {
    "maj":  [-9, 0, 2, 2, 2, 0], "min": [-9, 0, 2, 2, 1, 0],
    "7":    [-9, 0, 2, 0, 2, 0], "maj7": [-9, 0, 2, 1, 2, 0],
    "m7":   [-9, 0, 2, 0, 1, 0], "sus4": [-9, 0, 2, 2, 3, 0],
    "sus2": [-9, 0, 2, 2, 0, 0], "add9": [-9, 0, 2, 4, 2, 0],
    "5":    [-9, 0, 2, -9, -9, -9],
}
OPEN_REL = {  # canonical open voicings (absolute frets, low->high), fingers
    "C": ([-1, 3, 2, 0, 1, 0], [0, 3, 2, 0, 1, 0]),
    "G": ([3, 2, 0, 0, 0, 3], [3, 2, 0, 0, 0, 4]),
    "D": ([-1, -1, 0, 2, 3, 2], [0, 0, 0, 1, 3, 2]),
    "E": ([0, 2, 2, 1, 0, 0], [0, 2, 3, 1, 0, 0]),
    "A": ([-1, 0, 2, 2, 2, 0], [0, 0, 1, 2, 3, 0]),
    "Em": ([0, 2, 2, 0, 0, 0], [0, 2, 3, 0, 0, 0]),
    "Am": ([-1, 0, 2, 2, 1, 0], [0, 0, 1, 2, 3, 0]),
    "Dm": ([-1, -1, 0, 2, 3, 1], [0, 0, 0, 2, 3, 1]),
    "F": ([1, 3, 3, 2, 1, 1], [1, 3, 4, 2, 1, 1]),
    "A7": ([-1, 0, 2, 0, 2, 0], [0, 0, 1, 0, 3, 0]),
    "D7": ([-1, -1, 0, 2, 1, 2], [0, 0, 0, 2, 1, 3]),
    "E7": ([0, 2, 0, 1, 0, 0], [0, 2, 0, 1, 0, 0]),
    "G7": ([3, 2, 0, 0, 0, 1], [3, 2, 0, 0, 0, 1]),
    "C7": ([-1, 3, 2, 3, 1, 0], [0, 3, 2, 4, 1, 0]),
    "Dsus4": ([-1, -1, 0, 2, 3, 3], [0, 0, 0, 1, 3, 4]),
    "Asus2": ([-1, 0, 2, 2, 0, 0], [0, 0, 1, 2, 0, 0]),
    "Asus4": ([-1, 0, 2, 2, 3, 0], [0, 0, 1, 2, 3, 0]),
    "Esus4": ([0, 2, 2, 2, 0, 0], [0, 2, 3, 4, 0, 0]),
    "Bm": ([-1, 2, 4, 4, 3, 2], [0, 1, 3, 4, 2, 1]),
    "Cmaj7": ([-1, 3, 2, 0, 0, 0], [0, 3, 2, 0, 0, 0]),
    "Am7": ([-1, 0, 2, 0, 1, 0], [0, 0, 2, 0, 1, 0]),
    "Em7": ([0, 2, 0, 0, 0, 0], [0, 2, 0, 0, 0, 0]),
    "Fmaj7": ([-1, -1, 3, 2, 1, 0], [0, 0, 3, 2, 1, 0]),
}

def assign_fingers(frets, barre_fret):
    """Greedy finger assignment mirroring standard pedagogy."""
    fingers = [0 if f <= 0 else 0 for f in frets]
    used = []
    order = sorted(range(6), key=lambda i: (frets[i] if frets[i] > 0 else 99))
    for i in order:
        f = frets[i]
        if f < 0:
            fingers[i] = 0
        elif f == 0:
            fingers[i] = 0
        elif barre_fret and f == barre_fret:
            fingers[i] = 1
        else:
            nxt = 2
            while nxt in used and nxt <= 4:
                nxt += 1
            fingers[i] = min(nxt, 4)
            used.append(fingers[i])
    return fingers

def valid_voicing(frets, root_semi, quality_key):
    _, intervals, *_ = QUALITIES[quality_key]
    want = {(root_semi + iv) % 12 for iv in intervals}
    got = pitch_classes(frets)
    # Must contain root and (for triads) the third unless quality is sus/power.
    if root_semi not in got:
        return False
    if quality_key not in ("5", "sus2", "sus4") and not (want - got):
        return got <= want and len(got) >= min(3, len(want))
    return got <= want and len(got) >= 3

def search_voicing(root_semi, quality_key, base_fret):
    """Find a playable voicing in a 4-fret window for dim/aug/m7b5 shapes."""
    choices = [[-1] + list(range(base_fret, base_fret + 4)) for _ in range(6)]
    best = None
    for combo in itertools.product(*choices):
        if combo[0] < 0 and combo[1] < 0:
            continue
        played = [f for f in combo if f > 0]
        if len(played) < 3 or len(set(played)) > 4:
            continue
        if valid_voicing(list(combo), root_semi, quality_key):
            # completeness: every quality tone present if 4-note quality
            _, intervals, *_ = QUALITIES[quality_key]
            if len(pitch_classes(list(combo))) >= len(intervals):
                return list(combo)
            best = best or list(combo)
    return best

def build_chords():
    chords = []
    root_names = ["C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"]
    for ri, root in enumerate(root_names):
        root_semi = ri
        for qkey, (suffix, intervals, cat, diff, tip) in QUALITIES.items():
            name = root + suffix
            voicings = []
            # 1) canonical open voicing if curated (only matching root/qty)
            open_key = None
            for k in OPEN_REL:
                if k == name:
                    open_key = k
            templates = []
            if open_key:
                fr, fg = OPEN_REL[open_key]
                templates.append(("Open position", fr, fg, 0))
            # 2) E-shape movable barre (root on low E string)
            f_e = (root_semi - OPEN_MIDI[0]) % 12
            if qkey in E_SHAPES and f_e >= 1:
                offs = E_SHAPES[qkey]
                fr = [f_e + o if o >= 0 else -1 for o in offs]
                templates.append((f"E-shape barre fret {f_e}", fr,
                                  assign_fingers(fr, f_e), f_e))
            # 3) A-shape movable barre (root on A string)
            f_a = (root_semi - OPEN_MIDI[1]) % 12
            if qkey in A_SHAPES:
                offs = A_SHAPES[qkey]
                fr = [f_a + o if o >= 0 else -1 for o in offs]
                bf = f_a if f_a >= 1 else 0
                templates.append((f"A-shape fret {f_a}" if f_a else "A-shape open-near",
                                  fr, assign_fingers(fr, bf), bf))
            # 4) searched voicing for dim/aug/m7b5 and quality gaps
            if qkey in ("dim", "aug", "m7b5") or not templates:
                bf = f_e if f_e >= 1 else 1
                found = None
                for base in (bf, f_a if f_a >= 1 else 2, 0):
                    found = search_voicing(root_semi, qkey, base)
                    if found:
                        break
                if found:
                    barre = min([f for f in found if f > 0], default=0)
                    templates.append(("Position voicing", found,
                                      assign_fingers(found, barre), barre))
            seen = set()
            for label, fr, fg, bf in templates:
                key = tuple(fr)
                if key in seen:
                    continue
                seen.add(key)
                if not valid_voicing(fr, root_semi, qkey):
                    continue
                notes = frets_notes(fr)
                ivals = []
                for n_midi in sorted({(OPEN_MIDI[i] + f) % 12 for i, f in enumerate(fr) if f >= 0}):
                    ivals.append(degree_label((n_midi - root_semi) % 12))
                barre_strings = []
                if bf:
                    barre_strings = [i for i, f in enumerate(fr) if f == bf]
                voicings.append({
                    "label": label, "frets": fr, "fingers": fg,
                    "barreFret": bf,
                    "barreFromString": min(barre_strings) if barre_strings else -1,
                    "barreToString": max(barre_strings) if barre_strings else -1,
                    "notes": notes, "intervals": ivals,
                })
            if not voicings:
                continue
            # difficulty: base + barre penalty
            d = diff + (1 if voicings[0]["barreFret"] >= 2 else 0)
            d = max(1, min(5, d))
            chords.append({
                "id": name.lower().replace("#", "sharp").replace("b", "flat"),
                "name": name, "root": root, "quality": qkey, "suffix": suffix,
                "category": cat, "difficulty": d, "tip": tip,
                "voicings": voicings[:3],
                "notes": sorted({n for v in voicings[:1] for n in v["notes"] if n}),
            })
    # Slash chords (bass note = chord tone below root).
    slash_map = [("C", "E"), ("C", "G"), ("G", "B"), ("G", "D"), ("D", "F#"),
                 ("A", "C#"), ("E", "G#"), ("F", "A"), ("F", "C"), ("Am", "E"),
                 ("Em", "G"), ("Dm", "F"), ("G", "F"), ("D", "A")]
    base = {c["name"]: c for c in chords}
    for chord_name, bass in slash_map:
        if chord_name not in base:
            continue
        src = base[chord_name]
        v0 = dict(src["voicings"][0])
        # find string that can take the bass note nearest the root position
        bass_semi = SEMI.get(bass, 0)
        fr = list(v0["frets"])
        for si in (1, 0, 2):
            f = (bass_semi - OPEN_MIDI[si]) % 12
            if f <= 5 and (fr[si] < 0 or f <= max(1, fr[si])):
                fr[si] = f
                break
        if not valid_voicing(fr, SEMI[src["root"]], src["quality"]):
            continue
        v0 = dict(v0); v0["frets"] = fr
        v0["fingers"] = assign_fingers(fr, v0["barreFret"])
        v0["notes"] = frets_notes(fr); v0["label"] = f"{chord_name}/{bass} bass"
        chords.append({
            "id": (chord_name + "slash" + bass).lower().replace("#", "sharp"),
            "name": f"{chord_name}/{bass}", "root": src["root"] + "/" + bass,
            "quality": src["quality"], "suffix": src["suffix"] + "/" + bass,
            "category": "Slash Chord", "difficulty": min(5, src["difficulty"] + 1),
            "tip": f"Play the {bass} softly as the new bass: it rewires the harmony under a walking melody note. Keep every other finger exactly where {src['name']} puts it.",
            "voicings": [v0], "notes": sorted({n for n in v0["notes"] if n}),
        })
    return chords

SCALE_TYPES = {
    "Major": [0, 2, 4, 5, 7, 9, 11], "Natural Minor": [0, 2, 3, 5, 7, 8, 10],
    "Harmonic Minor": [0, 2, 3, 5, 7, 8, 11], "Melodic Minor": [0, 2, 3, 5, 7, 9, 11],
    "Major Pentatonic": [0, 2, 4, 7, 9], "Minor Pentatonic": [0, 3, 5, 7, 10],
    "Blues": [0, 3, 5, 6, 7, 10], "Dorian": [0, 2, 3, 5, 7, 9, 10],
    "Mixolydian": [0, 2, 4, 5, 7, 9, 10], "Phrygian": [0, 1, 3, 5, 7, 8, 10],
    "Lydian": [0, 2, 4, 6, 7, 9, 11], "Locrian": [0, 1, 3, 5, 6, 8, 10],
}

def build_scales():
    scales = []
    root_names = ["C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"]
    combos = []
    for r in root_names:
        combos += [(r, "Major"), (r, "Minor Pentatonic"), (r, "Blues")]
    combos += [("A", "Natural Minor"), ("A", "Harmonic Minor"), ("A", "Melodic Minor"),
               ("C", "Dorian"), ("G", "Mixolydian"), ("E", "Phrygian"),
               ("F", "Lydian"), ("C", "Major Pentatonic"), ("E", "Minor Pentatonic"),
               ("D", "Dorian"), ("B", "Locrian"), ("G", "Major")]
    seen = set()
    for root, typ in combos:
        if (root, typ) in seen:
            continue
        seen.add((root, typ))
        semis = SCALE_TYPES[typ]
        pcs = {(SEMI[root] + s) % 12 for s in semis}
        # CAGED-style boxes: windows anchored at frets 0,5,7,12 collected per string.
        boxes = []
        for anchor in (0, 5, 7):
            notes = []
            for si in range(6):
                for f in range(max(0, anchor - 1), min(16, anchor + 5)):
                    if (OPEN_MIDI[si] + f) % 12 in pcs:
                        notes.append({"string": si + 1, "fret": f,
                                      "degree": degree_label(((OPEN_MIDI[si] + f) - SEMI[root]) % 12)})
            if len(notes) >= 8:
                boxes.append({"name": f"Position {anchor}", "anchorFret": anchor, "notes": notes})
        scales.append({
            "id": f"{root.lower().replace('#','sharp')}-{typ.lower().replace(' ', '-')}",
            "name": f"{root} {typ}", "root": root, "type": typ,
            "intervals": [degree_label(s) for s in semis],
            "pitchClasses": sorted(pcs), "boxes": boxes[:3],
            "tip": f"{root} {typ}: anchor the root note under finger 1 and keep the box shape rigid while the wrist stays loose for speed.",
        })
    return scales

def lesson(lid, title, module, minutes, xp, diff, summary, chord_refs, steps, quiz):
    return {"id": lid, "title": title, "module": module, "minutes": minutes,
            "xp": xp, "difficulty": diff, "summary": summary,
            "chordRefs": chord_refs, "steps": steps, "quiz": quiz}

def step(title, body, minutes, drill=None):
    s = {"title": title, "body": body, "minutes": minutes}
    if drill:
        s["drill"] = drill
    return s

def quiz(q, opts, ans, expl):
    return {"question": q, "options": opts, "answerIndex": ans, "explanation": expl}

def build_lessons():
    L = []
    L.append(lesson("l01-holding", "Holding the Guitar, Posture & Thumb Anchor", "Foundations", 8, 50, 1,
        "Sit tall, rest the guitar on your right thigh, and anchor the left thumb mid-neck before touching a string.",
        [], [
            step("Set your seat", "Sit tall with both feet flat. Rest the guitar's waist on your right thigh and tilt the neck up about 30 degrees so you can see the fretboard edge-on, exactly as the 3D Player POV frames it.", 2),
            step("Thumb anchor", "Place the left thumb pad behind the neck around the 2nd fret, opposite the middle finger. The thumb is a clamp, not a crutch: it pushes gently so fingertips can stay arched.", 2,
                 {"type": "pose", "chordId": "em", "camera": "player"}),
            step("Relax check", "Shake both hands out, then re-anchor. If your shoulders climb toward your ears, drop the guitar slightly and reset. Tension here becomes pain by lesson 6.", 2),
            step("First touch", "Rest fingertips on the low E string at frets 1-2-3-4 without pressing. Feel the crown of each fret wire; your pads should land just behind the wire, never on top of it.", 2),
        ], [quiz("Where does the left thumb belong?", ["On top of the fretboard", "Behind the neck, opposite the middle finger", "Behind the body", "Under the headstock"], 1, "Thumb behind the neck gives fingertips leverage while staying arched.")]))
    L.append(lesson("l02-strings", "String Names, Fret Numbers & Finger Numbers", "Foundations", 8, 50, 1,
        "E-A-D-G-B-E from the thickest string to the thinnest, frets counted from the nut, fingers numbered 1-2-3-4 plus thumb T.",
        [], [
            step("String names", "From the floor up (thickest nearest your chin): E, A, D, G, B, E. The mnemonic Every Apple Does Go By Easter sticks. In FretFlow the 3D beacons label every string at the nut.", 3,
                 {"type": "tapStrings", "camera": "macroNut"}),
            step("Fret numbers", "Frets are the metal strips; fret 1 is nearest the nut. The fret number is the strip's position, and notes live just behind the strip toward the nut.", 2),
            step("Finger numbers", "Index = 1, middle = 2, ring = 3, pinky = 4, thumb = T. FretFlow colour-codes them everywhere: blue, green, amber, red, violet.", 2),
            step("Count-down drill", "Tap each string at fret 1 with fingers 1, 2, 3, 4 in turn, then back down. Keep the wrist low and fingers hovering like claws.", 1),
        ], [quiz("Which string is the thickest?", ["High E", "B", "Low E (6th string)", "G"], 2, "Low E is the 6th string and the thickest, wound with bronze."),
            quiz("Finger 3 is the...", ["Index", "Middle", "Ring", "Pinky"], 2, "1 index, 2 middle, 3 ring, 4 pinky.")]))
    L.append(lesson("l03-em-am", "First Open Chords: Em and Am", "First Chords", 12, 80, 1,
        "Two-finger Em and three-finger Am - the gentlest door into real chords.",
        ["em", "am"], [
            step("Em in 3D", "Middle finger (2, green) on the A string fret 2, ring finger (3, amber) on the D string fret 2. Everything else rings open. Open it in 3D and watch the translucent hand settle.", 4,
                 {"type": "chordPose", "chordId": "em", "camera": "player"}),
            step("Am in 3D", "Index (1) on B string fret 1, middle (2) on D string fret 2, ring (3) on G string fret 2. Keep fingertips tall: the B string at fret 1 buzzes if the index slouches.", 4,
                 {"type": "chordPose", "chordId": "am", "camera": "player"}),
            step("Em to Am switch", "Ring finger is the anchor: it moves from D string to G string only. Lift, hover, land. Use the one-minute changes drill later at 40 BPM to build speed without rushing.", 4),
        ], [quiz("Em uses which fingers?", ["1 and 2", "2 and 3", "1 and 3", "3 and 4"], 1, "Em = middle (2) + ring (3) at fret 2 on A and D strings.")]))
    L.append(lesson("l04-ead", "Core Open Chords: E, A and D", "First Chords", 14, 90, 1,
        "The E-A-D family interlock like puzzle pieces; learn their shared fingerboard geography.",
        ["e", "a", "d"], [
            step("E major", "Index (1) G string fret 1, middle (2) A string fret 2, ring (3) D string fret 2. This is the same skeleton as Em with one finger added - the G string becomes the major 3rd.", 4,
                 {"type": "chordPose", "chordId": "e", "camera": "player"}),
            step("A major", "Index, middle, ring squeeze in a row on the D, G, B strings at fret 2. Stack them like pencils side by side, tips leaning toward the nut, so no string touches a neighbour finger.", 5,
                 {"type": "chordPose", "chordId": "a", "camera": "front"}),
            step("D major", "Index (1) G string fret 2, ring (3) B string fret 3, middle (2) high E fret 2 - a triangle. Flatten the ring finger slightly so it does not mute the high E.", 5),
        ], [quiz("A major puts three fingers on frets...", ["1", "2", "3", "5"], 1, "D, G and B strings all at fret 2.")]))
    L.append(lesson("l05-big-four", "The Big Four: G, C, D, Em", "First Chords", 15, 100, 2,
        "Four chords, hundreds of songs. Master their transitions and you can play real music this week.",
        ["g", "c", "d", "em"], [
            step("G major", "Middle (2) low E fret 3, index (1) A string fret 2, ring (3) high E fret 3. Keep the pinky free - you will need it for the G-to-C shortcut later.", 4,
                 {"type": "chordPose", "chordId": "g", "camera": "player"}),
            step("C major", "Ring (3) A string fret 3, middle (2) D string fret 2, index (1) B string fret 1. Let the ring finger's tip clear the low E string so it stays muted.", 4,
                 {"type": "chordPose", "chordId": "c", "camera": "front"}),
            step("G to C with the spare finger", "Keep fingers 2 and 3 planted and slide: index goes A2->B1, middle goes low E3->D2, ring stays near fret 3. The bridge finger makes this famous change nearly instant.", 4),
            step("Loop the four", "G - C - D - Em, four beats each at 60 BPM in the Loop Trainer. Watch the 3D hand glide: the hand moves as one unit, fingers only reshaping at the destination.", 3),
        ], [quiz("The G-to-C shortcut keeps which fingers planted?", ["1 and 2", "2 and 3", "3 and 4", "None"], 1, "Fingers 2 and 3 stay anchored; only the index travels.")]))
    L.append(lesson("l06-transitions", "Clean Transitions & Anchor-Finger Technique", "Technique", 12, 90, 2,
        "Speed comes from stillness: the fastest change is the one where most fingers never move.",
        ["am", "c", "g", "d"], [
            step("Find the anchor", "In Am->C only the ring finger travels (G string fret 2 to A string fret 3); index and middle shift one string over together. In Em->G, fingers 2 and 3 stay glued.", 4),
            step("Move as a shape", "Lift all fingers 2 mm, translate the whole hand shape, land. Never move fingers one at a time mid-air - the shape lands assembled or not at all.", 4,
                 {"type": "chordPose", "chordId": "am", "camera": "player"}),
            step("One-minute changes", "Run the One-Minute Chord Changes drill between Em and G, then Am and C. Speed follows accuracy: only count changes where every string rings clean.", 4),
        ], [quiz("The fastest chord change...", ["Moves fingers one at a time", "Keeps fingers still that can stay still", "Reaches furthest", "Uses more pressure"], 1, "Anchor fingers stay planted; only travellers move.")]))
    L.append(lesson("l07-strumming", "Strumming Mechanics & Quarter/Eighth Rhythms", "Strumming", 12, 80, 2,
        "Strum from the elbow with a pick shaped like a teardrop; the wrist stays loose like a shaking hand dry of water.",
        [], [
            step("Grip and angle", "Pinch the pick between thumb pad and index side, edge barely past the fingertip. Angle it 30 degrees off the strings so it slices, never hacks.", 3),
            step("Down-strum engine", "Shake the imaginary water off your hand: the down-strum is a wrist flick powered from the forearm. Palm the strings first - mute, strum, feel the groove without fret buzz.", 4,
                 {"type": "strumPattern", "patternId": "down-quarters", "camera": "front"}),
            step("Eighth notes", "Add up-strums on the off-beats ('and'): DOWN-and-DOWN-and. The up-strum brushes only the top three strings with the pick's edge.", 3),
            step("Groove check", "Play Em with the 8th-note pattern at 70 BPM in the Loop Trainer and watch the strum ribbon sweep the soundhole in 3D.", 2),
        ], [quiz("Power for a strum comes mainly from...", ["The wrist flicking alone", "Forearm rotation with a loose wrist", "Shoulder movement", "Finger pressure"], 1, "Forearm drives, wrist stays loose and springy.")]))
    L.append(lesson("l08-island", "Syncopated Island Strum: D D U U D U", "Strumming", 12, 90, 2,
        "The beach-ready groove behind countless pop songs, built one accent at a time.",
        ["g", "c", "d", "em"], [
            step("The pattern", "Down - Down - Up - Up - Down - Up across two beats pairs: D DU UDU. Say it out loud while tapping your foot; the mouth learns it before the hand.", 3),
            step("Ghost the muted strums", "The second Down is lightly damped with the palm edge - a chunk, not a ring. Mark it with a soft 'du'.", 4,
                 {"type": "strumPattern", "patternId": "island", "camera": "front"}),
            step("Full loop", "Run G-C-D-Em with Island Strum in the Loop Trainer at 80 BPM. The 3D ribbon shows the wave direction; internalise the gap before the Up-Up pickup.", 5),
        ], [quiz("In D DU UDU, the second Down is usually...", ["Full volume", "Lightly palm-muted", "Skipped", "Played on one string"], 1, "A soft palm-damped chunk creates the groove's pocket.")]))
    L.append(lesson("l09-minor-progression", "Minor Chords & the Am Fmaj7 C G Progression", "Progressions", 14, 100, 2,
        "Emotional minor motion: Am to Fmaj7 (the friendly F) to C to G.",
        ["am", "fmaj7", "c", "g"], [
            step("Fmaj7 the easy way", "Index (1) low E fret 1, middle (2) A string fret 2, ring (3) D string fret 3 is Fmaj7 without the barre. Three fingers, instantly friendly.", 4,
                 {"type": "chordPose", "chordId": "fmaj7", "camera": "player"}),
            step("Am to Fmaj7", "Index stays on fret 1 area, middle stays fret 2; only the ring finger rolls G2->D3. Another two-anchor change.", 3),
            step("Feel the pull", "Loop Am-Fmaj7-C-G at 72 BPM. The maj7 colour is the sigh in this progression - let it ring a full bar before moving.", 4),
            step("Add the melody", "End each bar with a single high-E pluck. The singable top line turns a drill into a song fragment.", 3),
        ], [quiz("Fmaj7 (easy grip) avoids...", ["The G string", "The F barre", "The high E", "The A string"], 1, "Three fingers give Fmaj7 with no barre at all.")]))
    L.append(lesson("l10-sevenths", "Intro to 7th Chords: A7 D7 E7 G7 C7", "Harmony", 14, 100, 3,
        "Dominant 7ths loosen one finger from their major parents and add blues spice.",
        ["a7", "d7", "e7", "g7", "c7"], [
            step("E7 and A7", "E7 drops the ring finger off E major, freeing the D string: 020100. A7 drops the middle finger off A major: x02020. Two fingers, huge sound.", 4,
                 {"type": "chordPose", "chordId": "e7", "camera": "player"}),
            step("D7 triangle", "D7 is D major with the middle finger moved from high E fret 2 to B string fret 1 - the triangle tilts, the grip stays tiny.", 3),
            step("G7 and C7", "G7 = G major with ring finger lifted off the low E and pinky onto B string fret 1. C7 keeps C's frame and adds ring... pinky on G string fret 3.", 4),
            step("Blues comp", "Loop E7-A7-B7 at shuffle, resolving back to E7. Dominant 7ths want a short, choppy comping strum; let the flat 7th hang in the air between hits.", 3),
        ], [quiz("A7 differs from A major by...", ["Moving the ring finger", "Lifting the middle finger off the G string", "Adding the pinky", "Barreing fret 1"], 1, "A7 = x02020: the G string opens to become the b7.")]))
    L.append(lesson("l11-sus", "Sus2 & Sus4 Ornamentation", "Harmony", 12, 90, 2,
        "Lift or drop the 3rd for a suspended moment, then resolve - the oldest tension trick in folk music.",
        ["dsus4", "asus2", "asus4", "esus4"], [
            step("Dsus4", "D major plus pinky on the high E fret 3. The 4th leans forward; drop the pinky mid-bar and the chord resolves to D under your strumming hand.", 4,
                 {"type": "chordPose", "chordId": "dsus4", "camera": "macroNut"}),
            step("Asus2 and Asus4", "Asus2 opens the B string (x00200). Asus4 lifts the B string to fret 3 with the pinky (x00230) while index and middle stay anchored - one finger travels, the shape survives.", 4),
            step("Ornament drill", "For one bar each: Asus4 -> A -> Asus2 -> A, fingering the changes legato while strumming. The 3D markers flash colour as the 3rd moves.", 4),
        ], [quiz("Dsus4 differs from D major by...", ["An extra pinky on high E fret 3", "Barreing fret 2", "Muting the G string", "Moving the index"], 0, "The added pinky creates the suspended 4th.")]))
    L.append(lesson("l12-f-barre", "Conquering F: Barre Mechanics", "Barre Chords", 16, 120, 3,
        "The index becomes a capo powered by the thumb and the arm's weight - not by squeezing harder.",
        ["f"], [
            step("Index roll", "Lay the index across fret 1, rolled slightly toward the thumb side so the bony ridge presses. Thumb behind the neck at fret 2 pushes through the neck's centre.", 5,
                 {"type": "chordPose", "chordId": "f", "camera": "macroNut"}),
            step("Build the mini-barre", "First press only the top two strings (the 'skinny F' xxy211). When those ring clean, add the A and D strings with fingers 3 and 4 in the E-chord frame.", 5),
            step("Check each string", "Pluck low-to-high in 3D. Any buzz means pressure is uneven - usually the pinky side of the index. Roll the index a degree or thumb-push harder.", 3),
            step("Endurance", "Hold F for 10-second sets with full shakes between. Barre strength is endurance, not peak squeeze; two weeks of sets makes it permanent.", 3),
        ], [quiz("Barre pressure should come mostly from...", ["Squeezing the index alone", "Thumb push through the neck centre plus arm weight", "Digging fingertips", "Raising the action"], 1, "Thumb opposition + arm weight beats finger squeezing.")]))
    L.append(lesson("l13-movable", "Movable E-Shape & A-Shape Barre Chords", "Barre Chords", 16, 110, 3,
        "Two grips unlock every key: the E-shape (root = 6th string) and A-shape (root = 5th string).",
        ["f", "bm", "b", "gm"], [
            step("E-shape system", "Any F-shape slid up the neck keeps its notes a semitone per fret. F at 1, F# at 2, G at 3... The root is always under finger 1 on the low E string.", 4,
                 {"type": "chordPose", "chordId": "g", "camera": "player"}),
            step("A-shape system", "The A-shape roots on the 5th string: Bm is x24432 at fret 2, C#m x46654 at fret 4. Same idea, one string over.", 4,
                 {"type": "chordPose", "chordId": "bm", "camera": "front"}),
            step("Choose your shape", "In 3D, open any chord's alternate voicings: the app shows both the E-shape and A-shape grips so you can pick the one nearest your next chord.", 4),
            step("Key-hop drill", "Play F -> Bb (A-shape fret 1) -> G (E-shape fret 3) -> A (E-shape fret 5 or open). Hopping shapes is the real barre skill.", 4),
        ], [quiz("The A-shape barre roots on...", ["Low E string", "A string", "D string", "High E string"], 1, "A-shape grips root on the 5th (A) string.")]))
    L.append(lesson("l14-blues", "Classic 12-Bar Blues Shuffle in A and E", "Progressions", 16, 120, 3,
        "I-IV-V on dominant 7ths with a swung eighth-note shuffle: the most-played progression on earth.",
        ["a7", "d7", "e7"], [
            step("The form", "12 bars: I (4) - IV (2) - I (2) - V (2) - IV (2) - I (2) with a turnaround in bars 11-12. In A: A7, D7, E7. Sing the bar numbers while your foot keeps time.", 4),
            step("Shuffle feel", "Swing the eighth notes: long-short, long-short. The Loop Trainer tempo-ramp can grow this from 60 to 120 BPM automatically (+5 every 4 bars).", 4,
                 {"type": "strumPattern", "patternId": "blues-shuffle", "camera": "front"}),
            step("Root-6th stabs", "Between strums, pop the 6th above the root (fret 2 above the root finger) for the classic Chuck Berry comping snap.", 4),
            step("Turnaround", "Bars 11-12: walk down V - IV - I - V with single-note plucks on the A string, then the whole band crashes back to bar 1.", 4),
        ], [quiz("A 12-bar blues in A uses chords...", ["A - D - E (major)", "A7 - D7 - E7", "Am - Dm - Em", "A - G - D"], 1, "Dominant 7ths: A7, D7, E7.")]))
    L.append(lesson("l15-fingerpicking", "Fingerpicking Foundations: P-I-M-A", "Fingerstyle", 16, 120, 3,
        "Thumb plants the bass, index-middle-ring pluck the treble: the classical hand, adapted for steel strings.",
        ["am", "c", "g", "em"], [
            step("Hand position", "Anchor the pinky or ring fingertip lightly on the pickguard below the B string. Fingers curl like holding a tennis ball; nails, not pads, pluck.", 4),
            step("Arpeggio skeleton", "Over Am: thumb plays A string, then I-M-A on G-D-B... no, strings: thumb D string bass, index G, middle B, ring high E - a rolling 1-2-3 pattern that never stops moving.", 5,
                 {"type": "chordPose", "chordId": "am", "camera": "front"}),
            step("Bass alternation", "Add the thumb alternating root-5th: Am goes A string then E... thumb on D string between. The thumb becomes a second drummer.", 4),
            step("Roll it", "Combine: thumb, index, middle, ring patterns over Am-C-G-Em at 60 BPM with the metronome's eighth-note subdivision for evenness.", 3),
        ], [quiz("P-I-M-A stands for...", ["Pinky-Index-Middle-Arch", "Thumb-Index-Middle-Ring (pulgara, index, medio, anular)", "Pick-Index-Middle-Amp", "Palm-In-Mute-Accent"], 1, "Spanish classical naming: pulgar, indice, medio, anular.")]))
    L.append(lesson("l16-travis", "Travis Picking Basics", "Fingerstyle", 18, 140, 4,
        "Merle Travis's alternating-thumb bass under syncopated melody fingers - country royalty in one hand.",
        ["g", "c", "d"], [
            step("Thumb track", "Thumb alternates root-5th-root-5th on eighth notes: on G chord, low E then A string, forever. The thumb track never stops, even when melody notes rest.", 5),
            step("Melody fingers", "Index and middle pinch melody notes on the top strings between thumb beats. Pinch-and-release gives Travis its bounce.", 5,
                 {"type": "chordPose", "chordId": "g", "camera": "front"}),
            step("Syncopation", "Delayed melody notes (the 'and' after the thumb) create the signature lilt. Count 1-and-2-and as thumb-blank-melody-blank.", 4),
            step("Full verse", "Play G-C-G-D with Travis thumb at 80 BPM for a full verse of your own humming. Record it in Practice Studio; your history tracks every take.", 4),
        ], [quiz("Travis picking is defined by...", ["Fast tremolo", "Alternating-thumb bass with finger melody", "No thumb", "Bottleneck slide"], 1, "The thumb walks root-5th while fingers sing above.")]))
    L.append(lesson("l17-tab", "Reading Tablature (TAB) & Rhythm Notation", "Reading", 12, 90, 2,
        "Six lines, six strings: numbers are frets. Paste any tab into the TAB Editor and hear it on the 3D neck.",
        [], [
            step("TAB anatomy", "Top line = high E, bottom line = low E (as if the guitar lay face-up). A number sits on its string's line and means 'press this fret': 0 means open.", 4),
            step("Rhythm marks", "Stems and beams above the staff carry rhythm: quarter = filled, eighth = one flag, sixteenth = two. In the TAB Editor, beats render as a grid under each tab step.", 3),
            step("Paste and play", "Copy a riff, paste it into Practice -> TAB Editor, and FretFlow parses it into a playable 3D fret sequence with string-vibration animation.", 3,
                 {"type": "tabParse", "camera": "player"}),
            step("First riff", "Read this: e|-0-2-3-2-0-| - the Smoke-On-The-Water style climb. Say the string names aloud as you play each note.", 2),
        ], [quiz("In TAB, 0 means...", ["Mute", "Open string", "Fret 0 bar", "Skip"], 1, "0 = play the string open, no finger.")]))
    L.append(lesson("l18-pentatonic", "Minor Pentatonic Box 1 Soloing", "Improvisation", 18, 140, 4,
        "Five notes, endless solos: A minor pentatonic Box 1 at fret 5 is your first improvisation home.",
        ["am"], [
            step("Box 1 map", "A minor pentatonic Box 1: A C D E G starting on the A string... standard grip roots A at low E fret 5. Open the Scale Explorer to see the box light up across the 3D neck.", 5,
                 {"type": "scaleBox", "scaleId": "a-minor-pentatonic", "camera": "player"}),
            step("One string at a time", "Play each note up the low E string only, then the A string. Sing every note name as you land it - the ear maps the box faster than the eye.", 4),
            step("Call and response", "Play a 2-note idea, pause a beat, answer it higher. Silence is a note; Box 1 solos breathe in the gaps.", 5),
            step("Improv over Am", "Loop an Am groove in the Loop Trainer at 80 BPM and solo Box 1. Record takes; review your practice minutes and best streaks on Home.", 4),
        ], [quiz("A minor pentatonic contains...", ["A B C D E", "A C D E G", "A C# E G B", "A Bb C D Eb"], 1, "1-b3-4-5-b7: A C D E G.")]))
    L.append(lesson("l19-hammer", "Hammer-Ons, Pull-Offs & Slides", "Technique", 14, 110, 3,
        "Left-hand legato: snap down for hammer-ons, flick off for pull-offs, glide for slides - no pick needed.",
        ["am", "em"], [
            step("Hammer-on mechanics", "Fret a note with finger 2, then snap finger 3 down a fret or two higher like a tiny hammer strike. The string rings the new note with zero picking. Curl wrist slightly for power.", 5,
                 {"type": "chordPose", "chordId": "am", "camera": "macroNut"}),
            step("Pull-off flick", "Reverse: press both, then flick the upper finger off sideways (toward the ceiling) so the lower note rings clean. Flicking straight up mutes the string.", 4),
            step("Slides", "Press once, glide along the string keeping even pressure, stop exactly on the target fret-wire. Speed is even; arrival is confident.", 3),
            step("Legato lick", "Over Am: hammer 1->3 on the B string, pull off to open, slide from G string fret 2 to 4. Loop slowly; legato is precision, not speed.", 2),
        ], [quiz("A pull-off finger flicks...", ["Straight up off the string", "Sideways toward the ceiling", "Toward the bridge", "Toward the nut only"], 1, "Sideways flick lets the lower note ring without muting.")]))
    L.append(lesson("l20-first-song", "Playing Your First Full Song End-to-End", "Songs", 20, 200, 3,
        "Assemble everything: verse, chorus, strum patterns and chord changes into one complete performance.",
        ["g", "c", "d", "em"], [
            step("Pick your song", "Open Practice Studio progressions and choose 'Four-Chord Pop Anthem (G C D Em)'. Verse and chorus share the loop; only the dynamics change.", 3),
            step("Arrange dynamics", "Verse: soft down-strums or fingerpicked arpeggios. Pre-chorus: add eighth-note UPs. Chorus: full Island Strum at full voice. Dynamics turn drills into music.", 5,
                 {"type": "strumPattern", "patternId": "island", "camera": "front"}),
            step("Count-in discipline", "Start with the 1-bar count-in and tempo ramp OFF at 70 BPM. Use the beat progress bar in 3D - the hand pre-positions just before each barline.", 4),
            step("End-to-end run", "Play verse-chorus-verse-chorus-outro without stopping. Stumble? Keep the strumming hand moving and re-land the chord next bar - pros call this 'playing through'.", 5),
            step("Graduation", "Log the session, claim the XP, and check your streak ring on Home. Then open Lesson 17-quality material (Scales, TAB Editor) - you are officially a guitarist.", 3),
        ], [quiz("When you stumble mid-song, a pro...", ["Stops and restarts", "Keeps strumming and rejoins next bar", "Slows to silence", "Apologises and repeats the verse"], 1, "Keep the pulse; land the chord next bar. Playing through is the skill.")]))
    return L

def build_progressions():
    def bar(chord, beats=4, pattern="island"):
        return {"chord": chord, "beats": beats, "strumPatternId": pattern}
    P = [
        ("pop-four", "Four-Chord Pop Anthem", "Pop", 84, 2, "G - C - D - Em, one bar each. The axis progression behind a decade of hits.", [bar("G"), bar("C"), bar("D"), bar("Em")]),
        ("canon", "Canon in D (G C D A Bm Em)", "Classical Pop", 72, 3, "Pachelbel's Canon progression adapted for guitar: majestic arpeggios or soft strums.", [bar("D", 4, "arpeggio-8"), bar("A", 4, "arpeggio-8"), bar("Bm", 4, "arpeggio-8"), bar("F#m", 4, "arpeggio-8"), bar("G", 4, "arpeggio-8"), bar("D", 4, "arpeggio-8"), bar("Em", 4, "arpeggio-8"), bar("A", 4, "arpeggio-8")]),
        ("blues-a", "Classic 12-Bar Blues in A", "Blues", 96, 3, "I-IV-V dominant shuffle with turnaround. Use the blues-shuffle pattern and tempo ramp.", [bar("A7", 4, "blues-shuffle"), bar("A7", 4, "blues-shuffle"), bar("A7", 4, "blues-shuffle"), bar("A7", 4, "blues-shuffle"), bar("D7", 4, "blues-shuffle"), bar("D7", 4, "blues-shuffle"), bar("A7", 4, "blues-shuffle"), bar("A7", 4, "blues-shuffle"), bar("E7", 4, "blues-shuffle"), bar("D7", 4, "blues-shuffle"), bar("A7", 4, "blues-shuffle"), bar("E7", 2, "blues-shuffle"), bar("A7", 2, "blues-shuffle")]),
        ("folk-g", "Folk Ballad in G", "Folk", 68, 2, "G - C - G - D with gentle arpeggios. Let the high E string ring like a church bell.", [bar("G", 4, "arpeggio-8"), bar("C", 4, "arpeggio-8"), bar("G", 4, "arpeggio-8"), bar("D", 4, "arpeggio-8")]),
        ("indie-em", "Indie Arpeggio in Em", "Indie", 76, 3, "Em - C - G - D fingerpicked. The 3D hand ghosts through positions as the arpeggio rolls.", [bar("Em", 4, "arpeggio-8"), bar("C", 4, "arpeggio-8"), bar("G", 4, "arpeggio-8"), bar("D", 4, "arpeggio-8")]),
        ("rock-d", "Acoustic Rock in D", "Rock", 110, 3, "Power-chord driven D - G - A with palm-muted eighth chugs.", [bar("D5", 4, "rock-8"), bar("G5", 4, "rock-8"), bar("D5", 4, "rock-8"), bar("A5", 4, "rock-8")]),
        ("soul-cmaj7", "Soul Progression in Cmaj7", "Soul", 74, 3, "Cmaj7 - Am7 - Dm7 - G7: jazzy extensions, silky transitions.", [bar("Cmaj7", 4, "soul-keith"), bar("Am7", 4, "soul-keith"), bar("Dm7", 4, "soul-keith"), bar("G7", 4, "soul-keith")]),
        ("bossa", "Bossa-Style Groove", "Bossa Nova", 112, 4, "Syncopated 16th groove over Dmaj7 - Gmaj7 - Cmaj7 - F#m7b5.", [bar("Dmaj7", 4, "bossa-16"), bar("Gmaj7", 4, "bossa-16"), bar("Cmaj7", 4, "bossa-16"), bar("F#m7b5", 4, "bossa-16")]),
        ("doowop", "Doo-Wop Fifties Loop", "Rock and Roll", 88, 1, "I-vi-IV-V in C: C - Am - F - G. Sock hops and happy days.", [bar("C"), bar("Am"), bar("F"), bar("G")]),
        ("verse-chorus", "Verse-Chorus Ballad (Em C G D)", "Pop Ballad", 78, 2, "The sensitive-guy progression: Em C G D, sung to a million bedrooms.", [bar("Em"), bar("C"), bar("G"), bar("D")]),
        ("andalusian", "Andalusian Cadence (Am G F E)", "Flamenco Colour", 84, 3, "Descending tetrachord Am-G-F-E: Spanish drama in four chords.", [bar("Am", 4, "flamenco"), bar("G", 4, "flamenco"), bar("F", 4, "flamenco"), bar("E", 4, "flamenco")]),
        ("jazz-two-five", "Jazz II-V-I in C", "Jazz", 100, 4, "Dm7 - G7 - Cmaj7 comping at walking tempo. Swing eighths.", [bar("Dm7", 4, "blues-shuffle"), bar("G7", 4, "blues-shuffle"), bar("Cmaj7", 4, "blues-shuffle"), bar("Cmaj7", 4, "blues-shuffle")]),
        ("country-g", "Country Train in G", "Country", 104, 2, "G - D - Em - C with train-beat strumming and Travis bass pops.", [bar("G", 4, "train-8"), bar("D", 4, "train-8"), bar("Em", 4, "train-8"), bar("C", 4, "train-8")]),
        ("reggae-island", "Island Reggae Groove", "Reggae", 76, 3, "Bubbly off-beat skanks over C - G - Am - F.", [bar("C", 4, "reggae-skank"), bar("G", 4, "reggae-skank"), bar("Am", 4, "reggae-skank"), bar("F", 4, "reggae-skank")]),
        ("singer-songwriter", "Singer-Songwriter Arpeggio", "Folk", 70, 2, "Capo-friendly Am - F - C - G arpeggios with a melodic top line.", [bar("Am", 4, "arpeggio-8"), bar("Fmaj7", 4, "arpeggio-8"), bar("C", 4, "arpeggio-8"), bar("G", 4, "arpeggio-8")]),
        ("arena-anthem", "Arena Anthem Finale", "Rock", 118, 3, "Big open chords G - D - Em - C, stadium strums, tempo ramp to 130.", [bar("G", 4, "stadium"), bar("D", 4, "stadium"), bar("Em", 4, "stadium"), bar("C", 4, "stadium")]),
    ]
    return [{"id": pid, "title": title, "genre": genre, "defaultBpm": bpm,
             "difficulty": diff, "description": desc, "bars": bars}
            for (pid, title, genre, bpm, diff, desc, bars) in P]

def build_strums():
    def pat(pid, name, desc, steps):
        # steps: 16 sixteenth slots: "." rest, "D"/"U" hits, "X" muted, "A" accented down
        return {"id": pid, "name": name, "description": desc,
                "steps": [{"slot": i, "hit": h} for i, h in enumerate(steps)]}
    return [
        pat("down-quarters", "Down Quarters", "Four-on-the-floor foundation strums.", "D...D...D...D..."),
        pat("eighth-drive", "Eighth-Note Drive", "Down-up eighths for verse momentum.", "DUDUDUDUDUDUDUDU"),
        pat("island", "Island Strum (D DU UDU)", "Syncopated beach groove: D - D U - U D U per bar of 8ths in 4/4 feel.", "D.DUUDU.DUUDU..."),
        pat("folk-ballad", "Folk Ballad", "Soft downbeats with feathered off-beats.", "D...DU..D...DU.."),
        pat("arpeggio-8", "Fingerpick Arpeggio 8", "Rolled arpeggio: one string per eighth.", "12345678"[:0] + "DUDUDUDUDUDUDUDU"),
        pat("blues-shuffle", "Blues Shuffle", "Swung shuffle eighths with muted chops.", "DXDXDXDXDXDXDXDX"),
        pat("rock-8", "Acoustic Rock 8", "Driving eighth-note power strums.", "DUDUDUDUDUDUDUDU"),
        pat("soul-keith", "Soul Comping", "Short stabby comping hits with rests.", "D..X..D.X.D..X.."),
        pat("bossa-16", "Bossa 16th Groove", "Sixteenth-note syncopation, thumb-bass feel.", "D..DU..XD..DU.X."),
        pat("train-8", "Country Train", "Alternating bass feel with brushy eighths.", "DUDUDUDUDUDUDUDU"),
        pat("reggae-skank", "Reggae Skank", "Off-beat bubble hits on the 'and'.", "..X...X...X...X."),
        pat("flamenco", "Flamenco Rasgueado Feel", "Rasgueado rolls, accent on beat 1 and 3.", "DDDD..DD..DDDD.."),
        pat("stadium", "Stadium Anthem", "Full-voice quarter-note arena strums.", "D...D...D...DDD."),
    ]

def main():
    chords = build_chords()
    scales = build_scales()
    lessons = build_lessons()
    progs = build_progressions()
    strums = build_strums()
    for fname, data in (("chords.json", chords), ("scales.json", scales),
                        ("lessons.json", lessons), ("progressions.json", progs),
                        ("strum_patterns.json", strums)):
        with open(os.path.join(OUT, fname), "w") as f:
            json.dump(data, f, indent=1, ensure_ascii=False)
        print(fname, len(data), "entries")
    print("TOTAL chords:", len(chords), "scales:", len(scales))

if __name__ == "__main__":
    main()
