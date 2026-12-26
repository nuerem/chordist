#!/usr/bin/env python3
"""FretFlow 3D v2.0 visual asset pipeline.

Renders with Pillow/NumPy (no network, no API keys) the complete v2 image
library: hero-derived launcher icons, splash backdrop, onboarding artwork,
12 song-cover renders, 8 technique guide illustrations, 5 guitar finish
cards, 10 metallic achievement badges and 4 studio UI textures. Every
output is a real cropped/graded binary image, grain-finished and saved as
WebP/PNG in res/drawable-nodpi/ and mirrored into assets/images/.

The hero source (res/drawable-nodpi/app_icon_hero.png, AI-rendered studio
art) is centre-cropped to 1024x1024; if it is missing a fully procedural
obsidian-soundhole emblem is rendered instead so the pipeline never fails.

Run:  python3 tools/generate_v2_assets.py
"""
import math, os
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageOps

ROOT = os.path.join(os.path.dirname(__file__), "..")
RES = os.path.join(ROOT, "app/src/main/res/drawable-nodpi")
IMG = os.path.join(ROOT, "app/src/main/assets/images")
ASSETS_G3 = os.path.join(ROOT, "app/src/main/assets/guitar3d/textures")
for d in (RES, IMG, ASSETS_G3,
          os.path.join(ROOT, "app/src/main/res/mipmap-mdpi"),
          os.path.join(ROOT, "app/src/main/res/mipmap-hdpi"),
          os.path.join(ROOT, "app/src/main/res/mipmap-xhdpi"),
          os.path.join(ROOT, "app/src/main/res/mipmap-xxhdpi"),
          os.path.join(ROOT, "app/src/main/res/mipmap-xxxhdpi"),
          os.path.join(ROOT, "app/src/main/res/mipmap-anydpi-v26")):
    os.makedirs(d, exist_ok=True)

RNG = np.random.default_rng(20261226)
SAPPHIRE = (46, 139, 255)
AMBER = (245, 166, 35)
CANVAS = (10, 12, 16)

# ---------------------------------------------------------------- helpers --
def vgrad(w, h, top, bottom):
    t = np.linspace(0, 1, h)[:, None, None]
    top = np.array(top, float)[None, None, :]
    bottom = np.array(bottom, float)[None, None, :]
    arr = (top * (1 - t) + bottom * t).repeat(w, axis=1)
    return Image.fromarray(arr.astype(np.uint8), "RGB")

def radial_glow(img, cx, cy, radius, color, peak=140):
    ov = Image.new("L", img.size, 0)
    d = ImageDraw.Draw(ov)
    d.ellipse([cx - radius, cy - radius, cx + radius, cy + radius], fill=peak)
    ov = ov.filter(ImageFilter.GaussianBlur(radius * 0.55))
    tint = Image.new("RGB", img.size, color)
    return Image.composite(tint, img, ov.point(lambda v: v))

def grain(img, amount=10):
    arr = np.asarray(img).astype(np.int16)
    noise = RNG.integers(-amount, amount + 1, arr.shape[:2])[..., None]
    return Image.fromarray(np.clip(arr + noise, 0, 255).astype(np.uint8))

def vignette(img, strength=0.55):
    w, h = img.size
    y, x = np.mgrid[0:h, 0:w]
    dist = np.sqrt(((x - w / 2) / (w / 2)) ** 2 + ((y - h / 2) / (h / 2)) ** 2)
    fall = np.clip(1 - strength * np.clip(dist - 0.55, 0, None) ** 2 * 2.2, 0.25, 1)
    arr = (np.asarray(img).astype(float) * fall[..., None]).astype(np.uint8)
    return Image.fromarray(arr)

def finish(img, amount=9):
    return vignette(grain(img, amount), 0.5)

def save(img, name, webp=True):
    webp_ok = img.mode in ("RGB", "RGBA")
    img.save(os.path.join(RES, name), quality=84) if name.endswith(".webp") else img.save(os.path.join(RES, name))
    img.save(os.path.join(IMG, name), quality=84) if name.endswith(".webp") else img.save(os.path.join(IMG, name))
    print("  img:", name, img.size)

def guitar_silhouette(draw, cx, cy, scale, color):
    """Stylised dreadnought outline: lower bout + upper bout + neck."""
    def pt(x, y):
        return (cx + x * scale, cy + y * scale)
    body = []
    for t in np.linspace(0, 2 * math.pi, 72):
        yy = math.sin(t)
        rx = 1.0 * (0.86 + 0.20 * max(0.0, -yy) - 0.10 * max(0.0, yy))
        waist = 1 - 0.16 * math.exp(-((yy - 0.05) / 0.28) ** 2)
        body.append(pt(rx * math.cos(t) * waist, yy * 1.18))
    draw.polygon(body, fill=color)
    draw.rectangle([pt(-0.14, -2.4), pt(0.14, -0.9)], fill=color)
    hx, hy = pt(0, -0.18)
    r = 0.30 * scale
    draw.ellipse([hx - r, hy - r, hx + r, hy + r], fill=(5, 6, 8, 255))

def strings_over(draw, x0, y0, x1, y1, n=6, color=(214, 220, 232), width=2):
    for i in range(n):
        f = i / (n - 1) - 0.5
        dx = -(y1 - y0) * f * 0.09
        dy = (x1 - x0) * f * 0.09
        draw.line([x0 + dx, y0 + dy, x1 + dx, y1 + dy], fill=color, width=width)

# ------------------------------------------------------------------- hero --
def hero_source():
    src = os.path.join(RES, "app_icon_hero.png")
    if os.path.isfile(src):
        im = Image.open(src).convert("RGB")
        side = min(im.size)
        left = (im.size[0] - side) // 2
        top = (im.size[1] - side) // 2
        im = im.crop((left, top, left + side, top + side)).resize((1024, 1024), Image.LANCZOS)
        return im
    # Procedural fallback emblem: obsidian soundhole + glowing fretlines.
    im = vgrad(1024, 1024, (22, 28, 40), CANVAS)
    d = ImageDraw.Draw(im, "RGBA")
    cx, cy = 512, 512
    d.ellipse([cx - 330, cy - 330, cx + 330, cy + 330], fill=(16, 14, 12, 255), outline=(52, 42, 30, 255), width=6)
    d.ellipse([cx - 215, cy - 215, cx + 215, cy + 215], fill=(4, 5, 7, 255))
    for r, col in ((258, SAPPHIRE), (238, AMBER), (278, (120, 84, 44))):
        d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=col + (200,), width=5)
    strings_over(d, cx - 340, cy - 430, cx + 340, cy + 430, 6, (220, 226, 238), 3)
    d.rectangle([cx - 330, 60, cx + 330, 150], fill=(34, 22, 14, 255))
    for i in range(5):
        x = cx - 220 + i * 110
        d.line([x, 60, x, 150], fill=SAPPHIRE + (180,), width=4)
    return finish(im)

def make_hero_and_icons():
    hero = hero_source()
    hero.save(os.path.join(RES, "app_icon_hero.png"))
    hero.save(os.path.join(IMG, "app_icon_hero.png"))
    print("  hero: app_icon_hero.png", hero.size)
    dens = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    base = os.path.join(ROOT, "app/src/main/res")
    for name, px in dens.items():
        d = os.path.join(base, f"mipmap-{name}")
        icon = hero.resize((px, px), Image.LANCZOS)
        icon.save(os.path.join(d, "ic_launcher.png"))
        icon.save(os.path.join(d, "ic_launcher_round.png"))
    ad = os.path.join(base, "mipmap-anydpi-v26")
    hero.resize((432, 432), Image.LANCZOS).save(os.path.join(base, "mipmap-xxxhdpi/ic_launcher_foreground.png"))
    bg = vgrad(432, 432, CANVAS, (18, 24, 36)).convert("RGBA")
    bg.save(os.path.join(base, "mipmap-xxxhdpi/ic_launcher_background.png"))
    for nm in ("ic_launcher.xml", "ic_launcher_round.xml"):
        open(os.path.join(ad, nm), "w").write(
            '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon '
            'xmlns:android="http://schemas.android.com/apk/res/android">'
            '<background android:drawable="@color/launcher_bg"/>'
            '<foreground android:drawable="@mipmap/ic_launcher_foreground"/></adaptive-icon>\n')
    # Splash backdrop 1080x2400: hero art darkened, blurred, extended.
    tall = hero.resize((900, 900), Image.LANCZOS).filter(ImageFilter.GaussianBlur(6))
    back = vgrad(1080, 2400, (14, 18, 28), CANVAS)
    back.paste(tall, (90, 700))
    back = back.filter(ImageFilter.GaussianBlur(1.2))
    back = radial_glow(back, 540, 1150, 420, (30, 44, 70), 90)
    back = finish(back, 7)
    back.save(os.path.join(RES, "splash_studio_backdrop.webp"), quality=82)
    back.save(os.path.join(IMG, "splash_studio_backdrop.webp"), quality=82)
    print("  img: splash_studio_backdrop.webp", back.size)

# -------------------------------------------------------------- onboarding --
def make_onboarding():
    specs = {
        "onboard_welcome.webp": ((16, 22, 34), (10, 12, 16), "guitar"),
        "onboard_skill_beginner.webp": ((24, 34, 22), (10, 12, 16), "seedling"),
        "onboard_skill_novice.webp": ((30, 26, 14), (12, 10, 16), "strings"),
        "onboard_skill_intermediate.webp": ((28, 18, 34), (10, 12, 16), "arpeggio"),
        "onboard_acoustic_guitar.webp": ((36, 24, 14), (12, 12, 16), "guitar"),
        "onboard_electric_classical.webp": ((14, 26, 38), (10, 12, 16), "split"),
    }
    W, H = 900, 1100
    for name, (top, bottom, motif) in specs.items():
        im = vgrad(W, H, top, bottom).convert("RGBA")
        d = ImageDraw.Draw(im)
        if motif == "guitar":
            guitar_silhouette(d, W // 2, H // 2 + 60, 210, (24, 18, 12, 255))
            strings_over(d, W // 2 - 90, H // 2 - 480, W // 2 + 90, H // 2 + 360, 6, (220, 226, 238, 200), 3)
        elif motif == "seedling":
            d.line([450, 820, 450, 560], fill=(64, 145, 90, 255), width=10)
            d.ellipse([330, 470, 460, 600], fill=(52, 140, 84, 255))
            d.ellipse([450, 430, 590, 570], fill=(72, 170, 102, 255))
            d.ellipse([380, 800, 520, 880], fill=(90, 64, 40, 255))
        elif motif == "strings":
            for i in range(6):
                x = 180 + i * 108
                d.line([x, 180, x, 920], fill=(220, 226, 238, 220), width=3 + i // 2)
            for fy in (380, 560, 740):
                d.line([150, fy, 750, fy], fill=SAPPHIRE + (255,), width=6)
            for (fx, fy, c) in ((234, 560, SAPPHIRE), (342, 740, (16, 185, 129)), (450, 380, AMBER)):
                d.ellipse([fx - 34, fy - 34, fx + 34, fy + 34], fill=c + (255,))
        elif motif == "arpeggio":
            pts = [(180, 820), (300, 560), (420, 700), (540, 420), (660, 580), (760, 340)]
            d.line(pts, fill=AMBER + (255,), width=10, joint="curve")
            for (x, y) in pts:
                d.ellipse([x - 26, y - 26, x + 26, y + 26], fill=(255, 255, 255, 255))
        elif motif == "split":
            d.rounded_rectangle([150, 220, 430, 880], 36, fill=(30, 20, 12, 255), outline=AMBER + (255,), width=5)
            d.rounded_rectangle([470, 220, 750, 880], 36, fill=(18, 24, 34, 255), outline=SAPPHIRE + (255,), width=5)
            d.ellipse([240, 420, 340, 520], fill=(0, 0, 0, 255))
            d.rectangle([560, 300, 660, 760], fill=(40, 48, 64, 255))
        im = im.convert("RGB")
        im = radial_glow(im, W // 2, H // 2, 420, (36, 52, 78), 70)
        save(finish(im), name)

# ------------------------------------------------------------------ covers --
def cover_base(top, bottom, glow_xy, glow_color):
    im = vgrad(800, 800, top, bottom).convert("RGB")
    im = radial_glow(im, glow_xy[0], glow_xy[1], 340, glow_color, 110)
    return im

def make_covers():
    S = 800
    def horizon(name, top, bottom, sun_c, sun_y, kind):
        im = cover_base(top, bottom, (400, sun_y), sun_c)
        d = ImageDraw.Draw(im, "RGBA")
        d.ellipse([400 - 90, sun_y - 90, 400 + 90, sun_y + 90], fill=sun_c + (230,))
        d.polygon([(0, 800), (0, 560), (260, 470), (520, 580), (800, 500), (800, 800)], fill=(8, 10, 14, 255))
        if kind == "road":
            d.polygon([(360, 800), (440, 800), (412, 560), (388, 560)], fill=(210, 200, 180, 200))
        guitar_silhouette(d, 180, 600, 96, (10, 10, 12, 255))
        save(finish(im), name)
    horizon("song_cover_chasing_horizon.webp", (30, 44, 74), (16, 14, 22), (245, 178, 80), 380, "road")
    horizon("song_cover_wonder_road.webp", (40, 30, 58), (14, 12, 20), (232, 150, 90), 350, "road")
    horizon("song_cover_acoustic_sunrise.webp", (58, 40, 30), (20, 14, 16), (255, 196, 110), 430, "plain")
    # island breeze: waves
    im = cover_base((24, 64, 86), (10, 24, 34), (590, 200), (120, 210, 230))
    d = ImageDraw.Draw(im, "RGBA")
    d.ellipse([520, 130, 660, 270], fill=(255, 214, 130, 255))
    for row in range(7):
        y = 420 + row * 52
        pts = [(x, y + 16 * math.sin(x / 60 + row)) for x in range(0, 801, 20)]
        d.line(pts, fill=(46, 139, 255, 160), width=4)
    guitar_silhouette(d, 210, 620, 70, (8, 12, 14, 255))
    save(finish(im), "song_cover_island_breeze.webp")
    # midnight echo: moon + echo rings
    im = cover_base((10, 14, 30), (6, 8, 14), (560, 220), (150, 180, 255))
    d = ImageDraw.Draw(im, "RGBA")
    d.ellipse([490, 150, 630, 290], fill=(225, 232, 244, 255))
    d.ellipse([530, 140, 650, 280], fill=(10, 14, 30, 255))
    for r in (90, 150, 220):
        d.ellipse([400 - r, 620 - r // 2, 400 + r, 620 + r // 2], outline=(46, 139, 255, 130), width=3)
    for _ in range(90):
        x, y = RNG.integers(0, 800), RNG.integers(0, 500)
        d.ellipse([x, y, x + 3, y + 3], fill=(255, 255, 255, 200))
    save(finish(im), "song_cover_midnight_echo.webp")
    # knocking rain
    im = cover_base((26, 32, 44), (12, 14, 20), (400, 300), (90, 120, 160))
    d = ImageDraw.Draw(im, "RGBA")
    for _ in range(150):
        x, y = RNG.integers(0, 800), RNG.integers(0, 700)
        d.line([x, y, x - 18, y + 46], fill=(170, 200, 230, 120), width=2)
    d.ellipse([330, 560, 470, 640], outline=(46, 139, 255, 255), width=5)
    d.line([400, 560, 400, 460], fill=(46, 139, 255, 255), width=5)
    save(finish(im), "song_cover_knocking_rain.webp")
    # desert horse: dune + horse silhouette polygon (stylised)
    im = cover_base((64, 38, 24), (22, 14, 16), (400, 330), (250, 170, 90))
    d = ImageDraw.Draw(im, "RGBA")
    d.ellipse([320, 250, 480, 410], fill=(255, 190, 110, 255))
    d.polygon([(0, 800), (0, 600), (300, 520), (560, 610), (800, 550), (800, 800)], fill=(30, 18, 12, 255))
    horse = [(250, 560), (300, 470), (350, 455), (400, 470), (430, 420), (470, 415), (455, 470), (450, 540), (470, 620), (430, 625), (410, 560), (330, 560), (310, 625), (275, 620), (280, 545)]
    d.polygon(horse, fill=(8, 6, 6, 255))
    save(finish(im), "song_cover_desert_horse.webp")
    # stand tall: mountain peak + flag
    im = cover_base((20, 34, 56), (10, 12, 18), (400, 260), (120, 170, 255))
    d = ImageDraw.Draw(im, "RGBA")
    d.polygon([(120, 800), (400, 300), (680, 800)], fill=(14, 18, 26, 255))
    d.polygon([(340, 430), (400, 300), (460, 430), (425, 400), (400, 440), (375, 400)], fill=(230, 238, 248, 255))
    d.line([400, 300, 400, 210], fill=(245, 166, 35, 255), width=6)
    d.polygon([(400, 210), (470, 232), (400, 254)], fill=(245, 166, 35, 255))
    save(finish(im), "song_cover_stand_tall.webp")
    # gentle let: single falling leaf / feather
    im = cover_base((28, 40, 30), (12, 16, 14), (400, 360), (120, 200, 140))
    d = ImageDraw.Draw(im, "RGBA")
    d.ellipse([330, 260, 480, 480], fill=(74, 160, 100, 255))
    d.line([470, 470, 540, 580], fill=(74, 160, 100, 255), width=6)
    for a in range(0, 360, 45):
        x2, y2 = 400 + 190 * math.cos(math.radians(a)), 560 + 60 * math.sin(math.radians(a))
        d.line([400, 560, x2, y2], fill=(120, 190, 140, 90), width=2)
    save(finish(im), "song_cover_gentle_let.webp")
    # blues alley: neon verticals
    im = cover_base((16, 12, 28), (8, 8, 14), (400, 400), (120, 80, 200))
    d = ImageDraw.Draw(im, "RGBA")
    for i, (x, c) in enumerate([(120, (46, 139, 255)), (260, (245, 166, 35)), (400, (240, 90, 160)), (540, (46, 220, 200)), (670, (150, 120, 255))]):
        d.rounded_rectangle([x, 180 + (i % 2) * 70, x + 54, 800], 10, outline=c + (230,), width=5)
    d.polygon([(0, 800), (0, 700), (800, 700), (800, 800)], fill=(10, 10, 16, 255))
    save(finish(im), "song_cover_blues_alley.webp")
    # campfire folk
    im = cover_base((30, 22, 16), (10, 10, 14), (400, 520), (255, 150, 60))
    d = ImageDraw.Draw(im, "RGBA")
    d.polygon([(400, 330), (480, 560), (400, 640), (320, 560)], fill=(255, 150, 50, 255))
    d.polygon([(400, 430), (450, 560), (400, 620), (350, 560)], fill=(255, 210, 110, 255))
    d.polygon([(260, 660), (540, 660), (560, 700), (240, 700)], fill=(70, 44, 24, 255))
    guitar_silhouette(d, 620, 600, 62, (10, 8, 8, 255))
    save(finish(im), "song_cover_campfire_folk.webp")
    # autumn arpeggio: falling leaves over staff-like lines
    im = cover_base((44, 28, 18), (16, 12, 14), (400, 300), (240, 150, 80))
    d = ImageDraw.Draw(im, "RGBA")
    for y in range(280, 560, 56):
        d.line([90, y, 710, y], fill=(230, 220, 200, 110), width=3)
    for (x, y, a) in [(200, 320, 30), (330, 420, -40), (470, 350, 60), (580, 470, -20), (260, 520, 80), (520, 560, 10)]:
        d.ellipse([x - 42, y - 22, x + 42, y + 22], fill=(220, 130, 60, 255))
        d.line([x, y, x + 55 * math.cos(math.radians(a)), y + 30], fill=(160, 80, 40, 255), width=4)
    save(finish(im), "song_cover_autumn_arpeggio.webp")

# ------------------------------------------------------------------ guides --
def make_guides():
    W, H = 1000, 750
    def base(top=(24, 30, 42), bottom=(12, 14, 20)):
        im = vgrad(W, H, top, bottom).convert("RGBA")
        return im, ImageDraw.Draw(im)
    # posture seated: chair + guitar silhouette + posture line
    im, d = base()
    d.line([300, 140, 300, 640], fill=(200, 210, 226, 255), width=8)
    d.line([300, 640, 560, 640], fill=(200, 210, 226, 255), width=8)
    guitar_silhouette(d, 470, 430, 130, (26, 20, 14, 255))
    strings_over(d, 430, 150, 520, 640, 6, (220, 226, 238, 220), 3)
    d.line([300, 140, 760, 140], fill=SAPPHIRE + (255,), width=5)
    save(finish(im.convert("RGB")), "guide_posture_seated.webp")
    # thumb anchor: neck closeup with thumb pad behind
    im, d = base((36, 26, 18), (14, 12, 16))
    d.rectangle([180, 330, 820, 420], fill=(30, 20, 14, 255))
    for x in range(240, 800, 90):
        d.line([x, 330, x, 420], fill=(190, 198, 214, 255), width=4)
    d.ellipse([420, 430, 580, 560], fill=(214, 168, 124, 255))
    d.ellipse([450, 450, 550, 530], fill=(226, 186, 142, 255))
    save(finish(im.convert("RGB")), "guide_left_thumb_anchor.webp")
    # finger curl: arched fingertips over strings
    im, d = base()
    for i, x in enumerate((280, 400, 520, 640)):
        d.arc([x - 55, 240, x + 55, 430], 180, 360, fill=(214, 168, 124, 255), width=16)
        d.line([x, 335, x, 520], fill=(214, 168, 124, 255), width=16)
        d.ellipse([x - 22, 500, x + 22, 545], fill=[SAPPHIRE, (16, 185, 129), AMBER, (239, 68, 68)][i] + (255,))
    for y in (545, 575, 605):
        d.line([180, y, 820, y], fill=(200, 210, 226, 180), width=3)
    save(finish(im.convert("RGB")), "guide_finger_curl.webp")
    # barre angle: index bar across fret 1
    im, d = base((30, 24, 34), (12, 12, 18))
    d.rectangle([200, 300, 800, 470], fill=(28, 18, 12, 255))
    for i in range(6):
        y = 320 + i * 26
        d.line([200, y, 800, y - 30], fill=(210, 218, 232, 255), width=3)
    d.rounded_rectangle([270, 285, 760, 330], 22, fill=SAPPHIRE + (255,))
    for x, c in ((360, (16, 185, 129)), (480, AMBER), (600, (239, 68, 68))):
        d.ellipse([x - 30, 380, x + 30, 440], fill=c + (255,))
    save(finish(im.convert("RGB")), "guide_barre_angle.webp")
    # pick grip: thumb + index pinch a pick
    im, d = base()
    d.polygon([(430, 180), (560, 260), (520, 520), (380, 470)], fill=AMBER + (255,))
    d.ellipse([400, 120, 560, 300], fill=(226, 186, 142, 255))
    d.ellipse([300, 300, 470, 470], fill=(214, 168, 124, 255))
    d.ellipse([470, 380, 620, 520], outline=SAPPHIRE + (255,), width=7)
    save(finish(im.convert("RGB")), "guide_pick_grip.webp")
    # strum wrist: hand + curved motion arc + chevrons
    im, d = base()
    d.arc([250, 180, 750, 680], 20, 300, fill=AMBER + (255,), width=8)
    d.polygon([(720, 560), (770, 640), (690, 650)], fill=AMBER + (255,))
    d.ellipse([420, 360, 580, 520], fill=(226, 186, 142, 255))
    for dx, dy in ((-160, 60), (-110, -80), (30, -160), (150, -40)):
        d.line([500 + dx, 440 + dy, 500 + dx + 44, 440 + dy], fill=SAPPHIRE + (220,), width=6)
    save(finish(im.convert("RGB")), "guide_strum_wrist.webp")
    # palm mute: hand edge over bridge strings
    im, d = base((34, 26, 18), (12, 12, 16))
    d.rectangle([150, 420, 850, 540], fill=(26, 18, 12, 255))
    for i in range(6):
        x = 230 + i * 110
        d.line([x, 300, x, 620], fill=(220, 226, 238, 255), width=3)
    d.rounded_rectangle([300, 250, 700, 340], 40, fill=(214, 168, 124, 255))
    d.line([300, 340, 700, 340], fill=(239, 68, 68, 255), width=8)
    save(finish(im.convert("RGB")), "guide_palm_mute.webp")
    # capo placement
    im, d = base()
    d.rectangle([220, 320, 780, 430], fill=(28, 18, 12, 255))
    d.rounded_rectangle([420, 270, 580, 480], 26, fill=(239, 68, 68, 255))
    d.rectangle([420, 250, 580, 300], fill=(180, 40, 40, 255))
    for i in range(6):
        y = 340 + i * 16
        d.line([220, y, 780, y], fill=(210, 218, 232, 200), width=2)
    save(finish(im.convert("RGB")), "guide_capo_placement.webp")

# ---------------------------------------------------------------- finishes --
def make_finishes():
    W, H = 900, 600
    specs = {
        "finish_sitka_spruce.webp": ((226, 190, 128), (190, 150, 92), 70),
        "finish_sunburst_amber.webp": ((196, 118, 48), (110, 52, 20), 44),
        "finish_obsidian_matte.webp": ((26, 28, 34), (12, 13, 18), 10),
        "finish_mahogany_dark.webp": ((122, 56, 32), (72, 30, 18), 26),
        "finish_nylon_cedar.webp": ((188, 116, 72), (138, 78, 44), 52),
    }
    yy, xx = np.mgrid[0:H, 0:W]
    rng = np.random.default_rng(9)
    warp = np.sin(xx * 0.011 + np.sin(yy * 0.02) * 2.0) * 7
    grain_h = np.sin((yy + warp) * 0.11) * 0.5 + 0.5
    for name, (light, dark, streaks) in specs.items():
        arr = np.zeros((H, W, 3))
        var = 0.86 + 0.28 * grain_h
        for c in range(3):
            arr[:, :, c] = (dark[c] + (light[c] - dark[c]) * grain_h) * var
        im = Image.fromarray(arr.astype(np.uint8))
        d = ImageDraw.Draw(im, "RGBA")
        for _ in range(streaks):
            y = RNG.integers(0, H)
            d.line([0, y, W, y + RNG.integers(-24, 24)], fill=(255, 244, 220, 26), width=2)
        # soundhole + rosette on the finish card
        cx, cy = 250, 300
        d.ellipse([cx - 110, cy - 110, cx + 110, cy + 110], fill=(8, 8, 10, 255))
        for r, col in ((126, SAPPHIRE), (142, AMBER), (158, (180, 140, 90))):
            d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=col + (220,), width=4)
        strings_over(d, cx - 280, cy - 180, cx + 520, cy + 200, 6, (225, 230, 240, 200), 2)
        save(finish(im, 6), name)

# ------------------------------------------------------------------ badges --
def badge_base():
    S = 512
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    cx = cy = 256
    d.ellipse([46, 46, 466, 466], fill=(24, 28, 38, 255), outline=(120, 130, 150, 255), width=6)
    d.ellipse([76, 76, 436, 436], outline=(245, 166, 35, 255), width=4)
    # metallic top sheen
    sheen = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    sd = ImageDraw.Draw(sheen)
    sd.pieslice([76, 76, 436, 436], 180, 320, fill=(255, 255, 255, 38))
    sheen = sheen.filter(ImageFilter.GaussianBlur(18))
    im = Image.alpha_composite(im, sheen)
    return im

def draw_glyph(d, kind, cx, cy, s):
    C = (245, 203, 105, 255)
    if kind == "guitar":
        d.ellipse([cx - s, cy - s * 0.9, cx + s, cy + s * 0.9], outline=C, width=9)
        d.ellipse([cx - s * 0.35, cy - s * 0.35, cx + s * 0.35, cy + s * 0.35], fill=(10, 12, 16, 255), outline=C, width=6)
        d.line([cx + s * 0.5, cy - s * 0.6, cx + s * 1.1, cy - s * 1.25], fill=C, width=10)
    elif kind == "flame":
        d.polygon([(cx, cy - s * 1.15), (cx + s * 0.7, cy - s * 0.1), (cx + s * 0.45, cy + s * 0.8),
                   (cx - s * 0.45, cy + s * 0.8), (cx - s * 0.7, cy - s * 0.1)], fill=C)
    elif kind == "chords":
        for i, x in enumerate((cx - s * 0.8, cx - s * 0.27, cx + s * 0.27, cx + s * 0.8)):
            d.rounded_rectangle([x - 16, cy - s * 0.8, x + 16, cy + s * 0.8], 8, fill=C)
    elif kind == "star":
        pts = []
        for i in range(10):
            a = math.pi / 2 + i * math.pi / 5
            r = s * 1.05 if i % 2 == 0 else s * 0.45
            pts.append((cx + r * math.cos(a), cy - r * math.sin(a)))
        d.polygon(pts, fill=C)
    elif kind == "bolt":
        d.polygon([(cx + s * 0.25, cy - s * 1.15), (cx - s * 0.55, cy + s * 0.15), (cx - s * 0.05, cy + s * 0.15),
                   (cx - s * 0.25, cy + s * 1.15), (cx + s * 0.55, cy - s * 0.15), (cx + s * 0.05, cy - s * 0.15)], fill=C)
    elif kind == "note":
        d.ellipse([cx - s * 0.85, cy + s * 0.35, cx - s * 0.1, cy + s * 0.95], fill=C)
        d.line([cx - s * 0.1, cy + s * 0.65, cx - s * 0.1, cy - s * 0.95], fill=C, width=10)
        d.line([cx - s * 0.1, cy - s * 0.95, cx + s * 0.7, cy - s * 0.7], fill=C, width=16)
    elif kind == "video":
        d.rounded_rectangle([cx - s, cy - s * 0.7, cx + s * 0.6, cy + s * 0.7], 18, outline=C, width=9)
        d.polygon([(cx + s * 0.55, cy - s * 0.25), (cx + s * 1.15, cy - s * 0.7), (cx + s * 1.15, cy + s * 0.7), (cx + s * 0.55, cy + s * 0.25)], fill=C)
    elif kind == "barre":
        d.rounded_rectangle([cx - s, cy - s * 0.32, cx + s, cy + s * 0.32], 26, fill=C)
        for dx in (-0.55, 0, 0.55):
            d.ellipse([cx + dx * s - 26, cy + s * 0.55, cx + dx * s + 26, cy + s * 1.05], fill=C)
    elif kind == "speed":
        d.arc([cx - s, cy - s, cx + s, cy + s], 200, 340, fill=C, width=12)
        d.line([cx, cy, cx + s * 0.8, cy - s * 0.6], fill=C, width=12)
        d.ellipse([cx - 16, cy - 16, cx + 16, cy + 16], fill=C)
    elif kind == "song":
        d.ellipse([cx - s * 0.7, cy - s * 0.7, cx + s * 0.7, cy + s * 0.7], fill=C)
        d.ellipse([cx - s * 0.28, cy - s * 0.28, cx + s * 0.28, cy + s * 0.28], fill=(24, 28, 38, 255), outline=SAPPHIRE + (255,), width=5)

def make_badges():
    specs = {
        "badge_first_chord.png": "guitar", "badge_streak_7.png": "flame", "badge_streak_30.png": "flame",
        "badge_chords_25.png": "chords", "badge_chords_100.png": "star", "badge_barre_breaker.png": "barre",
        "badge_speed_60.png": "speed", "badge_tab_reader.png": "note", "badge_song_master.png": "song",
        "badge_tiktok_importer.png": "video",
    }
    for name, kind in specs.items():
        im = badge_base()
        d = ImageDraw.Draw(im)
        draw_glyph(d, kind, 256, 246, 105)
        accents = 30 if "30" in name else 7 if "streak_7" in name else 0
        if "streak" in name:
            for i in range(accents):
                a = i * 2 * math.pi / accents
                x, y = 256 + 168 * math.cos(a), 256 + 168 * math.sin(a)
                d.ellipse([x - 7, y - 7, x + 7, y + 7], fill=AMBER + (255,))
        save(im, name)

# ---------------------------------------------------------------- textures --
def make_ui_textures():
    # subtle film grain overlay (tileable-ish)
    noise = (RNG.random((512, 512)) * 255).astype(np.uint8)
    g = Image.merge("RGBA", [Image.fromarray(noise)] * 3 + [Image.new("L", (512, 512), 26)])
    save(g, "grain_overlay_subtle.png")
    # HD rosette: concentric mosaic rings
    S = 1024
    im = Image.new("RGB", (S, S), (36, 24, 14))
    d = ImageDraw.Draw(im, "RGBA")
    cx = cy = S // 2
    d.ellipse([cx - 300, cy - 300, cx + 300, cy + 300], fill=(6, 6, 8, 255))
    rings = [(312, (190, 140, 80)), (336, SAPPHIRE), (358, (240, 230, 210)), (384, AMBER), (406, (150, 90, 50)), (430, (230, 214, 180))]
    for r, col in rings:
        d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=col + (255,), width=12)
    for i in range(72):
        a = 2 * math.pi * i / 72
        x1, y1 = cx + 384 * math.cos(a), cy + 384 * math.sin(a)
        x2, y2 = cx + 430 * math.cos(a), cy + 430 * math.sin(a)
        d.line([x1, y1, x2, y2], fill=(250, 226, 128, 255), width=4)
    d.ellipse([cx - 468, cy - 468, cx + 468, cy + 468], outline=(90, 60, 34, 255), width=22)
    save(finish(im, 5), "soundhole_rosette_hd.png")
    im.save(os.path.join(ASSETS_G3, "rosette_hd.png"))
    # brushed tuner dial
    W, H = 1024, 512
    yy, xx = np.mgrid[0:H, 0:W]
    brushed = 0.5 + 0.5 * np.sin(yy * 1.9 + RNG.random((H, W)) * 0.7)
    arr = np.stack([150 + brushed * 60, 156 + brushed * 58, 168 + brushed * 55], -1)
    dial = Image.fromarray(arr.astype(np.uint8))
    d = ImageDraw.Draw(dial, "RGBA")
    cx, cy = 512, 300
    for c in range(-50, 51, 10):
        a = math.radians(210 + (c + 50) * 1.2)
        x1, y1 = cx + 210 * math.cos(a), cy + 210 * math.sin(a)
        x2, y2 = cx + 245 * math.cos(a), cy + 245 * math.sin(a)
        d.line([x1, y1, x2, y2], fill=(30, 34, 44, 255) if c != 0 else (24, 201, 126, 255), width=5)
    save(finish(dial, 5), "tuner_dial_brushed.png")
    # update banner wide
    im = vgrad(1600, 700, (20, 28, 44), CANVAS).convert("RGBA")
    d = ImageDraw.Draw(im)
    guitar_silhouette(d, 800, 380, 190, (18, 14, 10, 255))
    strings_over(d, 700, 80, 900, 660, 6, (220, 226, 238, 200), 3)
    im = radial_glow(im.convert("RGB"), 800, 350, 480, (32, 52, 92), 100)
    save(finish(im, 7), "update_banner_v2.webp")

def main():
    print("Hero icon + launcher set...")
    make_hero_and_icons()
    print("Onboarding artwork...")
    make_onboarding()
    print("Song covers...")
    make_covers()
    print("Technique guides...")
    make_guides()
    print("Finish cards...")
    make_finishes()
    print("Achievement badges...")
    make_badges()
    print("UI textures...")
    make_ui_textures()
    print("v2 asset pipeline complete.")

if __name__ == "__main__":
    main()
