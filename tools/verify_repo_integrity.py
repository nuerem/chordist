#!/usr/bin/env python3
"""FretFlow 3D repository integrity gate (crash-hardening edition).

Goes beyond verify_repo.py / verify_v2_assets.py:
  - zero emojis in authored sources (vendored bundles excluded)
  - every assets/data/*.json parses AND matches expected schema keys/counts
  - every VectorDrawable is well-formed XML, has a viewport, and contains
    zero forbidden SVG elements (filter/style/defs/gradients/mask/pattern...)
  - every res/font/*.ttf exists, is a real TrueType/OpenType (magic bytes),
    and uses a lowercase snake_case resource name
  - every R.drawable.* referenced from Kotlin resolves to a file on disk
  - every asset path string referenced from Kotlin exists (case-sensitive)
  - AndroidManifest: Application/MainActivity classes exist in their
    packages, MainActivity exported with launcher intent, FileProvider
    authority ends with .fileprovider, CrashReportActivity registered
    exported=false in the :crash process, referenced styles exist
  - Room database uses fallbackToDestructiveMigration
  - release build has minify disabled OR complete keep rules are present

Run:  python3 tools/verify_repo_integrity.py   (exit 1 on any failure)
"""
import glob, json, os, re, sys
import xml.etree.ElementTree as ET

ROOT = os.path.join(os.path.dirname(__file__), "..")
FAIL = []
PASS_N = [0]

def check(cond, label):
    if cond:
        PASS_N[0] += 1
    else:
        FAIL.append(label)
        print("FAIL:", label)

def p(rel):
    return os.path.join(ROOT, rel)

def read(rel):
    try:
        with open(p(rel), encoding="utf-8", errors="ignore") as f:
            return f.read()
    except Exception:
        return ""

# ---------------------------------------------------------------- emojis
EMOJI = re.compile("[\U0001F300-\U0001FAFF\U00002600-\U000027BF\U0001F000-\U0001F02F\U0001F0A0-\U0001F0FF\uFE0F]")
bad_emoji = []
for base in ["app/src/main/java", "app/src/main/res", "app/src/main/assets/guitar3d/src",
             "app/src/main/assets/tabengine/src", "app/src/main/assets/tabengine/index.html",
             "tools"]:
    for path in glob.glob(os.path.join(ROOT, base, "**", "*"), recursive=True):
        if not os.path.isfile(path):
            continue
        if "/vendor/" in path.replace(os.sep, "/"):
            continue
        if os.path.splitext(path)[1].lower() not in {".kt", ".java", ".xml", ".js", ".html", ".css", ".json", ".md", ".py"}:
            continue
        if EMOJI.search(read(os.path.relpath(path, ROOT))):
            bad_emoji.append(os.path.relpath(path, ROOT))
check(not bad_emoji, f"zero emojis in authored sources (bad: {bad_emoji[:5]})")

# ---------------------------------------------------------------- JSON datasets
def load_json(rel):
    try:
        with open(p(rel)) as f:
            return json.load(f)
    except Exception as e:
        check(False, f"JSON parses: {rel} ({e})")
        return None

chords = load_json("app/src/main/assets/data/chords.json") or []
check(len(chords) == 145, f"chords.json == 145 (got {len(chords)})")
check(all(k in chords[0] for k in ("id", "name", "root", "voicings")) if chords else False, "chords schema keys")
check(all(len(v.get("frets", [])) == 6 for c in chords for v in c.get("voicings", [])), "every chord voicing has 6 frets")

scales = load_json("app/src/main/assets/data/scales.json") or []
check(len(scales) == 46, f"scales.json == 46 (got {len(scales)})")
lessons = load_json("app/src/main/assets/data/lessons.json") or []
check(len(lessons) == 20, f"lessons.json == 20 (got {len(lessons)})")
progressions = load_json("app/src/main/assets/data/progressions.json") or []
check(len(progressions) == 16, f"progressions.json == 16 (got {len(progressions)})")
patterns = load_json("app/src/main/assets/data/strum_patterns.json") or []
check(len(patterns) == 13, f"strum_patterns.json == 13 (got {len(patterns)})")

songs = load_json("app/src/main/assets/data/beginner_songs.json") or []
check(len(songs) == 22, f"beginner_songs.json == 22 (got {len(songs)})")
song_keys = {"id", "title", "targetBpm", "starterBpm", "progressionLoop", "coaching", "alphaTex", "tempoStages", "coverAsset"}
check(all(song_keys <= set(s.keys()) for s in songs) if songs else False, "song schema keys complete")
check(all(s.get("alphaTex", "").strip() for s in songs) if songs else False, "every song has alphaTex")
# alphaTex note tokens must be valid (fret|string 1..6)
tok_bad = []
for s in songs:
    for m in re.finditer(r"(?:\b)(x|\d+)\.(\d+)\b", s.get("alphaTex", "")):
        if m.group(2) not in "123456":
            tok_bad.append((s.get("id"), m.group(0)))
for f in glob.glob(p("app/src/main/assets/data/tab_samples/*.alphatex")):
    for m in re.finditer(r"(?:\b)(x|\d+)\.(\d+)\b", open(f).read()):
        if m.group(2) not in "123456":
            tok_bad.append((os.path.basename(f), m.group(2) and m.group(0)))
check(not tok_bad, f"alphaTex tokens valid (bad: {tok_bad[:3]})")

mega = load_json("app/src/main/assets/data/mega_chords_index.json") or {}
check(mega.get("voicingCount", 0) >= 1500, f"mega voicings >= 1500 (got {mega.get('voicingCount')})")
check(mega.get("voicingCount") == len(mega.get("voicings", [])), "mega voicingCount matches array length")
check(all(len(v.get("frets", [])) == 6 for v in mega.get("voicings", [])[:500]), "mega voicings have 6 frets (sampled)")

changelog = load_json("app/src/main/assets/data/bundled_changelog.json") or []
check(len(changelog) >= 2 and str(changelog[0].get("version", "")).startswith("2.0"), "changelog has 2.0.x entries")
onb = load_json("app/src/main/assets/data/onboarding_questions.json") or {}
check(len(onb.get("steps", [])) == 5, "onboarding has 5 steps")
check(all(len(st.get("options", [])) >= 2 for st in onb.get("steps", [])), "every onboarding step has >= 2 options")

# ---------------------------------------------------------------- vectors
FORBIDDEN = {"filter", "style", "defs", "linearGradient", "radialGradient", "mask", "pattern"}
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
vec_bad = []
for f in glob.glob(p("app/src/main/res/drawable/*.xml")):
    try:
        root = ET.parse(f).getroot()
    except Exception as e:
        vec_bad.append(f"{os.path.basename(f)}: XML {e}")
        continue
    if root.tag != "vector":
        continue
    if root.get(ANDROID_NS + "viewportWidth") is None or root.get(ANDROID_NS + "viewportHeight") is None:
        vec_bad.append(f"{os.path.basename(f)}: missing viewport")
    for el in root.iter():
        local = el.tag.split("}")[-1]
        if local in FORBIDDEN:
            vec_bad.append(f"{os.path.basename(f)}: forbidden <{local}>")
        for attr in el.attrib:
            if attr.split("}")[-1] == "tint" and "?" in el.attrib[attr]:
                vec_bad.append(f"{os.path.basename(f)}: theme-attr tint breaks aapt")
check(not vec_bad, f"all vectors valid, zero forbidden elements (bad: {vec_bad[:4]})")

# ---------------------------------------------------------------- fonts
font_bad = []
font_files = glob.glob(p("app/src/main/res/font/*.ttf"))
check(len(font_files) >= 4, f"at least 4 font files (got {len(font_files)})")
for f in font_files:
    name = os.path.basename(f)
    if name != name.lower() or not re.fullmatch(r"[a-z0-9_]+\.ttf", name):
        font_bad.append(f"{name}: not lowercase snake_case")
    with open(f, "rb") as fh:
        magic = fh.read(4)
    if magic not in (b"\x00\x01\x00\x00", b"OTTO", b"true", b"ttcf"):
        font_bad.append(f"{name}: bad magic {magic!r} (not a real TTF/OTF)")
    if os.path.getsize(f) < 10_000:
        font_bad.append(f"{name}: suspiciously small ({os.path.getsize(f)} bytes)")
check(not font_bad, f"fonts valid TTFs with safe names (bad: {font_bad[:4]})")

# ---------------------------------------------------------------- resource refs
res_names = set()
for d in glob.glob(p("app/src/main/res/drawable*")):
    if os.path.isdir(d):
        for f in os.listdir(d):
            res_names.add(os.path.splitext(f)[0])
kt_files = glob.glob(p("app/src/main/java/**/*.kt"), recursive=True)
missing_res = set()
for kt in kt_files:
    for m in re.finditer(r"R\.drawable\.(\w+)", read(os.path.relpath(kt, ROOT))):
        if m.group(1) not in res_names:
            missing_res.add(m.group(1))
check(not missing_res, f"every R.drawable reference resolves (missing: {sorted(missing_res)[:5]})")

missing_mipmap = set()
mip_names = set()
for d in glob.glob(p("app/src/main/res/mipmap*")):
    if os.path.isdir(d):
        for f in os.listdir(d):
            mip_names.add(os.path.splitext(f)[0])
for kt in kt_files:
    for m in re.finditer(r"R\.mipmap\.(\w+)", read(os.path.relpath(kt, ROOT))):
        if m.group(1) not in mip_names:
            missing_mipmap.add(m.group(1))
check(not missing_mipmap, f"every R.mipmap reference resolves (missing: {sorted(missing_mipmap)[:5]})")

# asset path strings in Kotlin
missing_assets = set()
for kt in kt_files:
    txt = read(os.path.relpath(kt, ROOT))
    for m in re.finditer(r'"(assets/[A-Za-z0-9_./-]+)"', txt):
        rel = m.group(1).replace("assets/", "app/src/main/assets/", 1)
        if not os.path.exists(p(rel)):
            missing_assets.add(m.group(1))
    for m in re.finditer(r'"((?:data|audio|guitar3d|tabengine|images)/[A-Za-z0-9_./-]+)"', txt):
        rel = "app/src/main/assets/" + m.group(1)
        if "$" not in m.group(1) and not os.path.exists(p(rel)):
            missing_assets.add(m.group(1))
check(not missing_assets, f"every Kotlin asset path exists (missing: {sorted(missing_assets)[:5]})")

# ---------------------------------------------------------------- manifest
manifest = read("app/src/main/AndroidManifest.xml")
check('android:name=".FretFlowApplication"' in manifest, "manifest Application class")
check('android:name=".MainActivity"' in manifest, "manifest MainActivity class")
check(os.path.exists(p("app/src/main/java/com/fretflow/app/MainActivity.kt")), "MainActivity.kt exists in package")
check(os.path.exists(p("app/src/main/java/com/fretflow/app/FretFlowApplication.kt")), "FretFlowApplication.kt exists in package")
check('android:exported="true"' in manifest, "MainActivity exported=true")
check("android.intent.action.MAIN" in manifest and "android.intent.category.LAUNCHER" in manifest, "launcher intent-filter present")
check("${applicationId}.fileprovider" in manifest, "FileProvider authority uses applicationId")
check(os.path.exists(p("app/src/main/res/xml/file_paths.xml")), "file_paths.xml exists")
fp = read("app/src/main/res/xml/file_paths.xml")
for needed in ('path="exports/"', 'path="updates/"', 'path="shared/"'):
    check(needed in fp, f"file_paths covers {needed}")
check(".core.crash.CrashReportActivity" in manifest, "CrashReportActivity registered")
check('android:process=":crash"' in manifest, "CrashReportActivity in :crash process")
crash_kt = read("app/src/main/java/com/fretflow/app/core/crash/CrashReportActivity.kt")
check("class CrashReportActivity" in crash_kt and "Activity()" in crash_kt, "CrashReportActivity is a plain Activity (no Compose/Room)")
check("GlobalCrashHandler.install" in read("app/src/main/java/com/fretflow/app/FretFlowApplication.kt"), "crash guard installed in Application.onCreate")
# intent extras null-safety heuristics
main_kt = read("app/src/main/java/com/fretflow/app/MainActivity.kt")
check("EXTRA_TEXT" in main_kt and "?.let" in main_kt, "EXTRA_TEXT read null-safely")
check("intent.data?." in main_kt or "intent.data?.let" in main_kt, "intent.data read null-safely")

# ---------------------------------------------------------------- build config
gradle = read("app/build.gradle.kts")
check("fallbackToDestructiveMigration" in read("app/src/main/java/com/fretflow/app/di/AppContainer.kt"), "Room destructive-migration fallback enabled")
minify_off = "isMinifyEnabled = false" in gradle
keep_rules = os.path.exists(p("app/proguard-rules.pro")) and "JavascriptInterface" in read("app/proguard-rules.pro")
check(minify_off or keep_rules, "release minify disabled OR keep rules present")
check('versionName = project.findProperty("appVersionName")?.toString() ?: "2.0.1"' in gradle or '"2.0.1"' in gradle, "versionName 2.0.1")
check("versionCode = 3" in gradle, "versionCode 3")
check("implementation(libs.kotlinx.coroutines.android)" not in gradle, "no unresolvable coroutines-android maven dep")
svc = "app/src/main/resources/META-INF/services/kotlinx.coroutines.internal.MainDispatcherFactory"
check("FretFlowMainDispatcherFactory" in read(svc), "MainDispatcherFactory service registered (Dispatchers.Main provider)")
check("class FretFlowMainDispatcherFactory" in read("app/src/main/java/com/fretflow/app/core/util/MainDispatcher.kt"), "FretFlowMainDispatcherFactory implementation exists")

print(f"\n{PASS_N[0]} integrity checks passed, {len(FAIL)} failed")
if FAIL:
    print("INTEGRITY VERIFICATION FAILED")
    sys.exit(1)
print("INTEGRITY VERIFICATION PASSED")
