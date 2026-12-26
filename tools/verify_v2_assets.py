#!/usr/bin/env python3
"""FretFlow 3D v2.0 asset & source verification gate.

Asserts every v2 mandatory deliverable exists on disk with the right shape:
hero icon + mipmaps, splash, onboarding/guide/cover/finish/badge/texture
images, alphaTab+VexFlow vendor bundles with licenses, tabengine page,
v2 JS modules, datasets (22 songs, 15 samples, changelog, onboarding,
mega chords >= 1500 voicings), v2 Kotlin packages, updater + release
workflow, version 2.0.0, and a zero-emoji scan over new sources.

Run:  python3 tools/verify_v2_assets.py   (exit 1 on any failure)
"""
import glob, json, os, re, sys

ROOT = os.path.join(os.path.dirname(__file__), "..")
FAIL = []
PASS_N = [0]

def check(cond, label):
    if cond:
        PASS_N[0] += 1
    else:
        FAIL.append(label)
        print("FAIL:", label)

def exists(rel):
    return os.path.exists(os.path.join(ROOT, rel))

def img_size(rel):
    path = os.path.join(ROOT, rel)
    try:
        from PIL import Image
        with Image.open(path) as im:
            return im.size
    except Exception:
        pass
    # Dependency-free fallbacks for CI images without Pillow.
    try:
        with open(path, "rb") as f:
            data = f.read(64)
        if data[:8] == b"\x89PNG\r\n\x1a\n" and len(data) >= 24:
            import struct
            w, h = struct.unpack(">II", data[16:24])
            return (w, h)
        if data[:4] == b"RIFF" and data[8:12] == b"WEBP":
            fourcc = data[12:16]
            if fourcc == b"VP8X" and len(data) >= 30:
                w = 1 + int.from_bytes(data[24:27], "little")
                h = 1 + int.from_bytes(data[27:30], "little")
                return (w, h)
            if fourcc == b"VP8L" and len(data) >= 25:
                bits = int.from_bytes(data[21:25], "little")
                return ((bits & 0x3FFF) + 1, ((bits >> 14) & 0x3FFF) + 1)
            if fourcc == b"VP8 " and len(data) >= 30:
                import struct
                w = struct.unpack("<H", data[26:28])[0] & 0x3FFF
                h = struct.unpack("<H", data[28:30])[0] & 0x3FFF
                return (w, h)
    except Exception:
        pass
    return None

def count(pattern):
    return len(glob.glob(os.path.join(ROOT, pattern)))

# --- Images -----------------------------------------------------------------
check(img_size("app/src/main/res/drawable-nodpi/app_icon_hero.png") == (1024, 1024), "hero icon 1024x1024")
for dens, px in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
    s = img_size(f"app/src/main/res/mipmap-{dens}/ic_launcher.png")
    check(s == (px, px), f"mipmap {dens} {px}x{px} got {s}")
    s2 = img_size(f"app/src/main/res/mipmap-{dens}/ic_launcher_round.png")
    check(s2 == (px, px), f"mipmap round {dens} got {s2}")
check(exists("app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml"), "adaptive icon xml")
check(exists("app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml"), "adaptive round xml")
check(img_size("app/src/main/res/drawable-nodpi/splash_studio_backdrop.webp") == (1080, 2400), "splash 1080x2400")
check(count("app/src/main/res/drawable-nodpi/onboard_*.webp") == 6, "6 onboarding images")
check(count("app/src/main/res/drawable-nodpi/song_cover_*.webp") >= 12, "12 song covers")
check(count("app/src/main/res/drawable-nodpi/guide_*.webp") == 8, "8 guide images")
check(count("app/src/main/res/drawable-nodpi/finish_*.webp") == 5, "5 finishes")
check(count("app/src/main/res/drawable-nodpi/badge_*.png") == 10, "10 badges")
for tex in ["grain_overlay_subtle.png", "soundhole_rosette_hd.png", "tuner_dial_brushed.png", "update_banner_v2.webp"]:
    check(exists(f"app/src/main/res/drawable-nodpi/{tex}"), f"texture {tex}")
check(count("app/src/main/assets/images/*.webp") + count("app/src/main/assets/images/*.png") >= 40, "assets/images mirror >= 40")

# --- Tab engine --------------------------------------------------------------
for f in ["alphaTab.min.js", "vexflow-min.js", "alphaTab_LICENSE.txt", "vexflow_LICENSE.txt"]:
    check(exists(f"app/src/main/assets/tabengine/vendor/{f}"), f"tabengine vendor {f}")
check(exists("app/src/main/assets/tabengine/index.html"), "tabengine index.html")
check(exists("app/src/main/assets/tabengine/src/tab-bridge.js"), "tabengine bridge js")
try:
    lic = open(os.path.join(ROOT, "app/src/main/assets/tabengine/vendor/alphaTab_LICENSE.txt")).read()
    check("Mozilla Public License" in lic, "alphaTab MPL-2.0 attribution intact")
except Exception:
    check(False, "alphaTab license readable")

# --- Datasets ----------------------------------------------------------------
def load_json(rel):
    try:
        with open(os.path.join(ROOT, rel)) as f:
            return json.load(f)
    except Exception:
        return None

songs = load_json("app/src/main/assets/data/beginner_songs.json") or []
check(len(songs) == 22, f"beginner songs == 22 (got {len(songs)})")
check(any(s.get("id") == "chasing-cars" for s in songs), "chasing-cars first song present")
check(all("alphaTex" in s and "progressionLoop" in s for s in songs), "songs carry alphaTex + loop")
mega = load_json("app/src/main/assets/data/mega_chords_index.json") or {}
check(mega.get("voicingCount", 0) >= 1500, f"mega voicings >= 1500 (got {mega.get('voicingCount')})")
check(set(mega.get("tunings", [])) >= {"standard", "dropd", "halfstep", "openg", "dadgad"}, "mega 5 tunings")
changelog = load_json("app/src/main/assets/data/bundled_changelog.json") or []
check(len(changelog) >= 2 and str(changelog[0].get("version", "")).startswith("2.0."), "bundled changelog 2.0.x")
onb = load_json("app/src/main/assets/data/onboarding_questions.json") or {}
check(len(onb.get("steps", [])) == 5, "onboarding 5 steps")
check(count("app/src/main/assets/data/tab_samples/*.alphatex") == 15, "15 alphaTex samples")

# --- Kotlin packages ----------------------------------------------------------
KT = "app/src/main/java/com/fretflow/app"
for rel in [
    f"{KT}/updater/GitHubUpdateManager.kt", f"{KT}/updater/ApkInstaller.kt",
    f"{KT}/updater/UpdateStore.kt", f"{KT}/ui/update/UpdateScreens.kt",
    f"{KT}/ui/onboarding/OnboardingScreen.kt", f"{KT}/ui/songs/BeginnerSongsScreen.kt",
    f"{KT}/ui/tabs/TabPlayerScreen.kt", f"{KT}/ui/importer/ImportScreen.kt",
    f"{KT}/ui/practice/FollowAlongScreen.kt", f"{KT}/data/repository/V2Repositories.kt",
    f"{KT}/data/importer/ImportAnalyzer.kt", f"{KT}/audio/ChordChromaMatcher.kt",
    f"{KT}/data/prefs/V2PrefsStore.kt",
]:
    check(exists(rel), f"kotlin {rel.split('/')[-1]}")

# --- JS v2 modules ------------------------------------------------------------
for m in ["rightHandStrum.js", "nextChordPreview.js", "fingerOrderAnimator.js", "guitarSkins.js"]:
    check(exists(f"app/src/main/assets/guitar3d/src/{m}"), f"3D module {m}")

# --- Workflows / version ------------------------------------------------------
check(exists(".github/workflows/release-apk.yml"), "release-apk.yml workflow")
gradle = open(os.path.join(ROOT, "app/build.gradle.kts")).read() if exists("app/build.gradle.kts") else ""
check("2.0.1" in gradle or "2.0.0" in gradle, "versionName 2.0.x")
check("GITHUB_OWNER" in gradle and "GITHUB_REPO" in gradle, "BuildConfig github fields")
manifest = open(os.path.join(ROOT, "app/src/main/AndroidManifest.xml")).read() if exists("app/src/main/AndroidManifest.xml") else ""
check("REQUEST_INSTALL_PACKAGES" in manifest, "install permission")
check("android.intent.action.SEND" in manifest, "share intent filter")

# --- Emoji scan (v2 sources only) ---------------------------------------------
EMOJI = re.compile("[\U0001F300-\U0001FAFF\U00002600-\U000027BF\U0001F000-\U0001F02F\U0001F0A0-\U0001F0FF\uFE0F]")
scan_files = (
    glob.glob(os.path.join(ROOT, KT, "updater/*.kt"))
    + glob.glob(os.path.join(ROOT, KT, "ui/onboarding/*.kt"))
    + glob.glob(os.path.join(ROOT, KT, "ui/songs/*.kt"))
    + glob.glob(os.path.join(ROOT, KT, "ui/tabs/*.kt"))
    + glob.glob(os.path.join(ROOT, KT, "ui/importer/*.kt"))
    + glob.glob(os.path.join(ROOT, KT, "ui/update/*.kt"))
    + glob.glob(os.path.join(ROOT, "app/src/main/assets/tabengine/src/*.js"))
    + glob.glob(os.path.join(ROOT, "app/src/main/assets/guitar3d/src/*.js"))
)
bad = []
for p in scan_files:
    try:
        if EMOJI.search(open(p, encoding="utf-8", errors="ignore").read()):
            bad.append(os.path.relpath(p, ROOT))
    except Exception:
        pass
check(not bad, f"zero emojis in v2 sources (bad: {bad})")

print(f"\n{PASS_N[0]} checks passed, {len(FAIL)} failed")
if FAIL:
    print("V2 VERIFICATION FAILED")
    sys.exit(1)
print("V2 VERIFICATION PASSED")
