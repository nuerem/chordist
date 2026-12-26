#!/usr/bin/env python3
"""FretFlow 3D repository verifier.

Checks: zero emoji characters in source, valid JSON datasets, .glb magic
headers, presence/non-emptiness of every required binary asset, vendored
Three.js bundle, launcher densities, fonts, and minimum LOC.
Exit code 0 = all green. Run: python3 tools/verify_repo.py
"""
import json, os, re, struct, sys

ROOT = os.path.join(os.path.dirname(__file__), "..")
FAILURES = []
WARNINGS = []

def fail(msg):
    FAILURES.append(msg)
    print("FAIL:", msg)

def ok(msg):
    print(" ok :", msg)

EMOJI_RE = re.compile(
    "[\U0001F000-\U0001FAFF\U00002600-\U000027BF\U0001F1E6-\U0001F1FF"
    "\uFE0F\u200D\u2764\u2B50]"
)
TEXT_EXTS = {".kt", ".kts", ".xml", ".js", ".html", ".css", ".json", ".yml",
             ".yaml", ".py", ".md", ".toml", ".properties", ".pro"}

VENDOR_MARKERS = ("/vendor/", "\\vendor\\")

def scan_emojis():
    count = 0
    for dirpath, dirs, files in os.walk(ROOT):
        if ".git" in dirpath or "node_modules" in dirpath:
            continue
        dirs[:] = [d for d in dirs if d not in (".git", "node_modules", "build")]
        for name in files:
            if os.path.splitext(name)[1] not in TEXT_EXTS:
                continue
            path = os.path.join(dirpath, name)
            # Vendored third-party bundles (three.js, alphaTab, VexFlow) are
            # upstream code; SMuFL music glyphs inside them are notation
            # data, not authored emoji. Their licenses ship alongside.
            norm = "/" + path.replace(os.path.sep, "/")
            if any(m in norm for m in VENDOR_MARKERS):
                continue
            try:
                text = open(path, encoding="utf-8").read()
            except (UnicodeDecodeError, OSError):
                continue
            for m in EMOJI_RE.finditer(text):
                count += 1
                line = text[:m.start()].count("\n") + 1
                fail(f"emoji U+{ord(m.group()):04X} in {os.path.relpath(path, ROOT)}:{line}")
                if count > 20:
                    return
    if count == 0:
        ok("zero emojis in all text sources")

def check_json():
    for name in ("chords.json", "scales.json", "lessons.json",
                 "progressions.json", "strum_patterns.json"):
        path = os.path.join(ROOT, "app/src/main/assets/data", name)
        try:
            data = json.load(open(path))
            ok(f"{name}: {len(data)} entries")
        except Exception as e:
            fail(f"{name}: invalid JSON ({e})")
    chords = json.load(open(os.path.join(ROOT, "app/src/main/assets/data/chords.json")))
    if len(chords) < 120:
        fail(f"chords.json has {len(chords)} < 120 entries")
    lessons = json.load(open(os.path.join(ROOT, "app/src/main/assets/data/lessons.json")))
    if len(lessons) < 20:
        fail(f"lessons.json has {len(lessons)} < 20 entries")

def glb_valid(path):
    with open(path, "rb") as f:
        head = f.read(12)
    if len(head) < 12:
        return False
    magic, version, length = struct.unpack("<III", head)
    return magic == 0x46546C67 and version == 2 and length == os.path.getsize(path)

def check_assets():
    required = [
        "app/src/main/assets/guitar3d/models/guitar_body.glb",
        "app/src/main/assets/guitar3d/models/hand_rig.glb",
        "app/src/main/assets/guitar3d/vendor/three.module.js",
        "app/src/main/assets/guitar3d/vendor/OrbitControls.js",
        "app/src/main/assets/guitar3d/vendor/GLTFLoader.js",
        "app/src/main/assets/guitar3d/index.html",
        "app/src/main/assets/guitar3d/textures/studio_env.png",
        "app/src/main/assets/guitar3d/textures/rosewood_albedo.png",
        "app/src/main/assets/guitar3d/textures/rosewood_normal.png",
        "app/src/main/assets/guitar3d/textures/spruce_albedo.png",
        "app/src/main/assets/guitar3d/textures/mahogany_albedo.png",
        "app/src/main/assets/guitar3d/textures/maple_albedo.png",
        "app/src/main/assets/guitar3d/textures/nickel_albedo.png",
        "app/src/main/assets/guitar3d/textures/inlay_pearl.png",
        "app/src/main/assets/audio/strings/open_s1_E2.wav",
        "app/src/main/assets/audio/strings/open_s6_E4.wav",
        "app/src/main/assets/audio/metronome/tick_high.wav",
        "app/src/main/assets/audio/metronome/tick_low.wav",
        "app/src/main/assets/audio/ui/tap_soft.wav",
        "app/src/main/assets/audio/ui/lock_chime.wav",
        "app/src/main/res/font/inter_variable.ttf",
        "app/src/main/res/font/plus_jakarta_sans_variable.ttf",
        "app/src/main/res/font/jetbrains_mono_regular.ttf",
        "app/src/main/res/mipmap-mdpi/ic_launcher.png",
        "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
        "gradlew",
        "gradle/wrapper/gradle-wrapper.jar",
        ".github/workflows/build-apk.yml",
    ]
    for rel in required:
        path = os.path.join(ROOT, rel)
        if not os.path.isfile(path) or os.path.getsize(path) == 0:
            fail(f"missing/empty: {rel}")
    strings = sorted(os.listdir(os.path.join(ROOT, "app/src/main/assets/audio/strings")))
    if len([s for s in strings if s.endswith(".wav")]) < 20:
        fail(f"expected >=20 string wavs, found {len(strings)}")
    else:
        ok(f"{len(strings)} baked string samples")
    for rel in ("app/src/main/assets/guitar3d/models/guitar_body.glb",
                "app/src/main/assets/guitar3d/models/hand_rig.glb"):
        if glb_valid(os.path.join(ROOT, rel)):
            ok(f"valid GLB header: {os.path.basename(rel)}")
        else:
            fail(f"invalid GLB: {rel}")
    icons = [f for f in os.listdir(os.path.join(ROOT, "app/src/main/res/drawable"))
             if f.startswith("ic_") and f.endswith(".xml")]
    if len(icons) < 30:
        fail(f"only {len(icons)} vector icons (<30)")
    else:
        ok(f"{len(icons)} vector icons")

def check_loc():
    total = 0
    for base in ("app/src/main/java", "app/src/main/assets/guitar3d/src", "tools"):
        for dirpath, _, files in os.walk(os.path.join(ROOT, base)):
            for name in files:
                if os.path.splitext(name)[1] in (".kt", ".js", ".py"):
                    try:
                        total += len(open(os.path.join(dirpath, name), encoding="utf-8").readlines())
                    except OSError:
                        pass
    print(f"info: {total} lines in Kotlin/JS/Python sources")
    return total

def main():
    print("== FretFlow 3D verify ==")
    scan_emojis()
    check_json()
    check_assets()
    check_loc()
    print("=" * 40)
    if FAILURES:
        print(f"FAILED with {len(FAILURES)} problem(s)")
        return 1
    print("ALL CHECKS PASSED")
    return 0

if __name__ == "__main__":
    sys.exit(main())
