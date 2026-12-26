#!/usr/bin/env python3
"""FretFlow 3D procedural asset pipeline.

Generates, with numpy/Pillow/scipy only (no network, no API keys):
  * PBR texture sets (albedo/roughness/normal/metallic) for rosewood,
    flame maple, spruce, mahogany, brushed nickel, bone, wound string
    bump, mother-of-pearl inlay, and a studio softbox equirect env map.
  * Binary glTF 2.0 (.glb) acoustic dreadnought + articulated hand rig
    with named finger joint nodes for FK posing in handRig.js.
  * Baked steel-string acoustic samples via extended Karplus-Strong
    physical modelling (pick comb, dispersion, body biquads, stereo).
  * Launcher icons (all densities + adaptive), splash logo, 30+
    monoline VectorDrawables, minimal chord diagram thumbnails.

Run:  python3 tools/generate_assets.py
"""
import json, math, os, struct, wave
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.join(os.path.dirname(__file__), "..")
ASSETS = os.path.join(ROOT, "app/src/main/assets")
TEX = os.path.join(ASSETS, "guitar3d/textures")
MODELS = os.path.join(ASSETS, "guitar3d/models")
AUD = os.path.join(ASSETS, "audio")
RES = os.path.join(ROOT, "app/src/main/res")
SR = 44100
RNG = np.random.default_rng(20261226)

for d in (TEX, MODELS, os.path.join(AUD, "strings"), os.path.join(AUD, "metronome"),
          os.path.join(AUD, "ui"), os.path.join(ASSETS, "chord_thumbs"),
          os.path.join(RES, "drawable")):
    os.makedirs(d, exist_ok=True)

# ---------------------------------------------------------------- noise ---
def tileable_value_noise(size, cells, rng):
    """Periodic lattice value noise so textures tile seamlessly."""
    g = rng.random((cells + 1, cells + 1))
    g[-1, :] = g[0, :]
    g[:, -1] = g[:, 0]
    ys, xs = np.mgrid[0:size, 0:size]
    fx = xs / size * cells
    fy = ys / size * cells
    x0 = np.floor(fx).astype(int) % cells
    y0 = np.floor(fy).astype(int) % cells
    x1 = (x0 + 1) % cells
    y1 = (y0 + 1) % cells
    tx = fx - np.floor(fx)
    ty = fy - np.floor(fy)
    tx = tx * tx * (3 - 2 * tx)
    ty = ty * ty * (3 - 2 * ty)
    top = g[y0, x0] * (1 - tx) + g[y0, x1] * tx
    bot = g[y1, x0] * (1 - tx) + g[y1, x1] * tx
    return top * (1 - ty) + bot * ty

def fbm(size, octaves, rng):
    out = np.zeros((size, size))
    amp, cells = 1.0, 4
    for _ in range(octaves):
        out += amp * tileable_value_noise(size, cells, rng)
        amp *= 0.55
        cells *= 2
    out /= out.max() + 1e-9
    return out

def sobel_normal(height, strength=2.0):
    h = np.pad(height, 1, mode="wrap")
    dx = (h[1:-1, 2:] - h[1:-1, :-2])
    dy = (h[2:, 1:-1] - h[:-2, 1:-1])
    nx, ny = -dx * strength, -dy * strength
    nz = np.ones_like(nx)
    ln = np.sqrt(nx * nx + ny * ny + nz * nz)
    rgb = np.stack([(nx / ln * 0.5 + 0.5), (ny / ln * 0.5 + 0.5),
                    (nz / ln * 0.5 + 0.5)], axis=-1)
    return (np.clip(rgb, 0, 1) * 255).astype(np.uint8)

def save(img_arr, path):
    Image.fromarray(np.clip(img_arr, 0, 255).astype(np.uint8)).save(path)
    print("  tex:", os.path.basename(path))

def wood_set(name, size, base, dark, light, grain_freq, pore_amt, ray_amt,
             rough_lo, rough_hi, rng):
    """Multi-octave fBm wood with ring grain, pores and medullary rays."""
    yy, xx = np.mgrid[0:size, 0:size]
    warp = fbm(size, 4, rng) * 14.0
    rings = np.sin((yy + warp) * (2 * math.pi * grain_freq / size)
                   + fbm(size, 3, rng) * 2.2)
    grain = 0.5 + 0.5 * rings
    fine = fbm(size, 5, rng)
    pores = np.clip(fbm(size, 6, rng) - 0.62, 0, None) * pore_amt
    rays = np.zeros((size, size))
    if ray_amt > 0:  # maple medullary rays: soft horizontal shimmer bands
        rays = np.clip(np.sin(yy * 0.011 + fbm(size, 2, rng) * 3.0), 0, 1) ** 3 * ray_amt
    col = np.zeros((size, size, 3))
    var = 0.82 + 0.36 * fine
    for c in range(3):
        chan = (dark[c] + (light[c] - dark[c]) * grain) * var
        chan = chan + (base[c] - chan) * 0.35
        chan -= pores * 26.0
        chan += rays * 34.0
        col[:, :, c] = chan
    rough_h = np.clip(0.55 * grain + 0.45 * fine - pores * 0.4 + rays * 0.2, 0, 1)
    rough = rough_lo + rough_h * (rough_hi - rough_lo)
    height = grain * 0.6 + fine * 0.3 - pores * 0.8 + rays * 0.25
    save(col, os.path.join(TEX, f"{name}_albedo.png"))
    save(np.stack([rough * 255] * 3, -1), os.path.join(TEX, f"{name}_rough.png"))
    save(sobel_normal(height, 2.4), os.path.join(TEX, f"{name}_normal.png"))
    return col

def make_textures():
    print("PBR textures...")
    rng = np.random.default_rng(7)
    wood_set("rosewood", 1024, (58, 30, 22), (34, 16, 12), (104, 58, 40),
             26, 1.0, 0.0, 0.55, 0.9, rng)
    wood_set("maple", 1024, (196, 144, 92), (150, 102, 58), (232, 190, 132),
             18, 0.35, 0.9, 0.3, 0.62, rng)
    wood_set("spruce", 1024, (222, 182, 116), (178, 138, 82), (246, 214, 156),
             64, 0.5, 0.0, 0.55, 0.85, rng)
    wood_set("mahogany", 1024, (122, 58, 34), (82, 34, 20), (168, 92, 56),
             20, 0.8, 0.15, 0.42, 0.75, rng)
    # Brushed nickel: anisotropic streaks, metallic map highly reflective.
    size = 512
    streak = fbm(size, 5, rng)
    brushed = 0.5 + 0.5 * np.sin(np.mgrid[0:size, 0:size][0] * 1.7 + streak * 9.0)
    metal = np.full((size, size), 0.95)
    rough = np.clip(0.18 + 0.3 * brushed + 0.12 * streak, 0, 1)
    albedo = np.stack([186 + brushed * 34, 190 + brushed * 32,
                       198 + brushed * 30], -1)
    save(albedo, os.path.join(TEX, "nickel_albedo.png"))
    save(np.stack([rough * 255] * 3, -1), os.path.join(TEX, "nickel_rough.png"))
    save(np.stack([metal * 255] * 3, -1), os.path.join(TEX, "nickel_metal.png"))
    save(sobel_normal(brushed * 0.4 + streak * 0.6, 1.1),
         os.path.join(TEX, "nickel_normal.png"))
    # Bone nut/saddle: warm ivory with fine longitudinal grain.
    g = fbm(size, 4, rng)
    bone = np.stack([238 - g * 18, 230 - g * 20, 208 - g * 26], -1)
    save(bone, os.path.join(TEX, "bone_albedo.png"))
    save(sobel_normal(g, 0.8), os.path.join(TEX, "bone_normal.png"))
    # Wound string bump: tight helical ridges.
    yy, xx = np.mgrid[0:size, 0:size]
    helix = 0.5 + 0.5 * np.sin((xx + yy * 0.35) * 0.55)
    save(np.stack([helix * 255] * 3, -1), os.path.join(TEX, "woundstring_bump.png"))
    save(sobel_normal(helix, 3.0), os.path.join(TEX, "woundstring_normal.png"))
    # Mother of pearl inlay tile: layered chatoyant swirls.
    sw = fbm(size, 5, rng)
    rr = np.sin(sw * 14.0 + np.sqrt((xx - 256) ** 2 + (yy - 256) ** 2) * 0.02)
    pearl = np.stack([215 + rr * 26 + sw * 22, 228 + rr * 18 + sw * 18,
                      240 + rr * 12], -1)
    save(pearl, os.path.join(TEX, "inlay_pearl.png"))
    # Studio softbox equirectangular environment (warm key, cool rim, top strip).
    W, H = 1024, 512
    env = np.zeros((H, W, 3))
    env[:, :] = (18, 22, 30)
    yy, xx = np.mgrid[0:H, 0:W]
    horizon = np.clip(1 - np.abs(yy - H * 0.52) / (H * 0.5), 0, 1)
    env += (horizon[..., None] * np.array([26, 30, 40]))
    def softbox(cx, cy, w, h, color, power):
        d = ((xx - cx) / w) ** 2 + ((yy - cy) / h) ** 2
        glow = np.exp(-d * 2.4) * power
        return glow[..., None] * np.array(color, dtype=float)
    env += softbox(W * 0.72, H * 0.30, 120, 70, (255, 226, 182), 255)   # warm key
    env += softbox(W * 0.16, H * 0.34, 90, 120, (150, 190, 255), 170)   # cool rim
    env += softbox(W * 0.48, H * 0.06, 260, 26, (255, 255, 255), 230)   # overhead strip
    env += softbox(W * 0.40, H * 0.82, 300, 60, (120, 96, 70), 60)      # floor bounce
    save(np.clip(env, 0, 255), os.path.join(TEX, "studio_env.png"))

# ------------------------------------------------------------------ GLB ---
class GLB:
    """Minimal glTF 2.0 binary packer: POSITION/NORMAL/TEXCOORD_0/indices."""
    def __init__(self):
        self.bin = bytearray()
        self.views, self.accessors, self.meshes, self.mats, self.nodes = [], [], [], [], []

    def _align(self, n=4):
        while len(self.bin) % n:
            self.bin.append(0)

    def add_view(self, data):
        self._align()
        off = len(self.bin)
        self.bin += data
        self.views.append({"buffer": 0, "byteOffset": off, "byteLength": len(data)})
        return len(self.views) - 1

    def add_acc(self, view, count, typ, comp, minv=None, maxv=None):
        a = {"bufferView": view, "componentType": comp, "count": count, "type": typ}
        if minv is not None: a["min"] = minv
        if maxv is not None: a["max"] = maxv
        self.accessors.append(a)
        return len(self.accessors) - 1

    def material(self, name, base, rough=0.6, metal=0.0):
        self.mats.append({"name": name, "pbrMetallicRoughness": {
            "baseColorFactor": [base[0], base[1], base[2], 1.0],
            "metallicFactor": metal, "roughnessFactor": rough}})
        return len(self.mats) - 1

    def mesh(self, name, pos, nrm, uv, idx, mat):
        pos = np.asarray(pos, dtype=np.float32)
        nrm = np.asarray(nrm, dtype=np.float32)
        uv = np.asarray(uv, dtype=np.float32)
        idx = np.asarray(idx, dtype=np.uint32)
        pv = self.add_view(pos.tobytes()); nv = self.add_view(nrm.tobytes())
        uvv = self.add_view(uv.tobytes()); iv = self.add_view(idx.tobytes())
        pa = self.add_acc(pv, len(pos), "VEC3", 5126,
                          pos.min(0).tolist(), pos.max(0).tolist())
        na = self.add_acc(nv, len(nrm), "VEC3", 5126)
        ua = self.add_acc(uvv, len(uv), "VEC2", 5126)
        ia = self.add_acc(iv, len(idx), "SCALAR", 5125)
        self.meshes.append({"name": name, "primitives": [{
            "attributes": {"POSITION": pa, "NORMAL": na, "TEXCOORD_0": ua},
            "indices": ia, "material": mat}]})
        return len(self.meshes) - 1

    def node(self, name, mesh=None, children=None, t=None, r=None, s=None):
        n = {"name": name}
        if mesh is not None: n["mesh"] = mesh
        if children: n["children"] = children
        if t: n["translation"] = t
        if r: n["rotation"] = r
        if s: n["scale"] = s
        self.nodes.append(n)
        return len(self.nodes) - 1

    def write(self, path, scene_roots):
        doc = {"asset": {"version": "2.0", "generator": "FretFlow generate_assets.py"},
               "scene": 0, "scenes": [{"nodes": scene_roots, "name": "FretFlowScene"}],
               "nodes": self.nodes, "meshes": self.meshes, "materials": self.mats,
               "accessors": self.accessors, "bufferViews": self.views,
               "buffers": [{"byteLength": len(self.bin)}]}
        js = json.dumps(doc, separators=(",", ":")).encode()
        js += b" " * ((4 - len(js) % 4) % 4)
        binb = bytes(self.bin)
        binb += b"\x00" * ((4 - len(binb) % 4) % 4)
        total = 12 + 8 + len(js) + 8 + len(binb)
        with open(path, "wb") as f:
            f.write(struct.pack("<III", 0x46546C67, 2, total))
            f.write(struct.pack("<II", len(js), 0x4E4F534A)); f.write(js)
            f.write(struct.pack("<II", len(binb), 0x004E4942)); f.write(binb)
        print("  glb:", os.path.basename(path), len(binb), "bytes bin")

def quad_tri(v0, v1, v2, v3, flip=False):
    return [v0, v2, v1, v0, v3, v2] if flip else [v0, v1, v2, v0, v2, v3]

def box_mesh(g, cx, cy, cz, sx, sy, sz, mat, name, taper_x=1.0):
    x0, x1 = cx - sx / 2, cx + sx / 2
    y0, y1 = cy - sy / 2, cy + sy / 2
    z0, z1 = cz - sz / 2, cz + sz / 2
    tx0, tx1 = cx - sx * taper_x / 2, cx + sx * taper_x / 2
    verts = [(tx0, y0, z0), (tx1, y0, z0), (tx1, y0, z1), (tx0, y0, z1),
             (x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)]
    faces = [((0, 1, 2, 3), (0, -1, 0)), ((4, 7, 6, 5), (0, 1, 0)),
             ((0, 4, 5, 1), (0, 0, -1)), ((3, 2, 6, 7), (0, 0, 1)),
             ((0, 3, 7, 4), (-1, 0, 0)), ((1, 5, 6, 2), (1, 0, 0))]
    pos, nrm, uv, idx = [], [], [], []
    for quad, n in faces:
        b = len(pos)
        for vi in quad:
            pos.append(verts[vi]); nrm.append(n)
            uv.append(((verts[vi][0] - cx) / max(sx, 1e-6) + 0.5,
                       (verts[vi][1] - cy) / max(sy, 1e-6) + 0.5))
        idx += quad_tri(b, b + 1, b + 2, b + 3)
    return g.mesh(name, pos, nrm, uv, idx, mat)

def cylinder_z(g, cx, cy, cz, r, length, mat, name, seg=10):
    """Cylinder with axis along Z (strings/frets direction handled by caller rot)."""
    pos, nrm, uv, idx = [], [], [], []
    for j, z in enumerate((cz - length / 2, cz + length / 2)):
        for i in range(seg):
            a = 2 * math.pi * i / seg
            pos.append((cx + r * math.cos(a), cy + r * math.sin(a), z))
            nrm.append((math.cos(a), math.sin(a), 0))
            uv.append((i / seg, j))
    for i in range(seg):
        a, b = i, (i + 1) % seg
        idx += quad_tri(a, b, b + seg, a + seg)
    return g.mesh(name, pos, nrm, uv, idx, mat)

def ring_mesh(g, cx, cy, z, r_in, r_out, mat, name, seg=48):
    pos, nrm, uv, idx = [], [], [], []
    for i in range(seg):
        a = 2 * math.pi * i / seg
        for r in (r_in, r_out):
            pos.append((cx + r * math.cos(a), cy + r * math.sin(a), z))
            nrm.append((0, 0, 1)); uv.append((math.cos(a) * 0.5 + 0.5, math.sin(a) * 0.5 + 0.5))
    for i in range(seg):
        a = i * 2; b = ((i + 1) % seg) * 2
        idx += quad_tri(a, b, b + 1, a + 1)
    return g.mesh(name, pos, nrm, uv, idx, mat)

def earclip(poly):
    """Triangulate a simple 2D polygon (ear clipping)."""
    n = len(poly)
    idx = list(range(n))
    def area2(a, b, c):
        return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
    tris = []
    guard = 0
    while len(idx) > 3 and guard < 10000:
        guard += 1
        ear = False
        for k in range(len(idx)):
            i0, i1, i2 = idx[k - 1], idx[k], idx[(k + 1) % len(idx)]
            a, b, c = poly[i0], poly[i1], poly[i2]
            if area2(a, b, c) <= 0:
                continue
            bad = any(area2(a, b, poly[j]) > 0 and area2(b, c, poly[j]) > 0
                      and area2(c, a, poly[j]) > 0
                      for j in idx if j not in (i0, i1, i2))
            if not bad:
                tris.append((i0, i1, i2))
                del idx[k]
                ear = True
                break
        if not ear:
            break
    if len(idx) == 3:
        tris.append(tuple(idx))
    return tris

SCALE_LEN = 0.65  # metres, 25.5" scale

def fret_dist(n):
    return SCALE_LEN - SCALE_LEN / (2 ** (n / 12.0))

def make_guitar():
    print("Guitar GLB...")
    g = GLB()
    spruce = g.material("spruce_top", (0.87, 0.69, 0.42), 0.7)
    mahog = g.material("mahogany_body", (0.45, 0.20, 0.11), 0.55)
    rose = g.material("rosewood_fretboard", (0.20, 0.10, 0.07), 0.75)
    maple = g.material("flame_maple_neck", (0.72, 0.52, 0.32), 0.45)
    nickel = g.material("nickel_fretwire", (0.75, 0.77, 0.80), 0.25, 1.0)
    bone = g.material("bone", (0.94, 0.91, 0.83), 0.5)
    dark = g.material("soundhole_dark", (0.02, 0.02, 0.02), 1.0)
    pearl = g.material("pearl_inlay", (0.85, 0.88, 0.95), 0.2, 0.4)
    steel = g.material("steel_string", (0.8, 0.8, 0.82), 0.3, 1.0)
    bronze = g.material("bronze_wound", (0.62, 0.42, 0.22), 0.4, 1.0)
    ros = g.material("rosette", (0.55, 0.36, 0.18), 0.6)
    # Dreadnought outline (x across, y along body from neck joint at y=0.42).
    outline = []
    for t in np.linspace(0, 2 * math.pi, 64, endpoint=False):
        # superellipse-ish dreadnought: wider lower bout, narrower waist/upper.
        yy = math.sin(t)
        rx = 0.205 * (0.86 + 0.20 * max(0.0, -yy) - 0.10 * max(0.0, yy))
        waist = 1 - 0.16 * math.exp(-((yy - 0.05) / 0.28) ** 2)
        outline.append((rx * math.cos(t) * waist, 0.62 + yy * 0.245))
    outline.sort(key=lambda p: math.atan2(p[1] - 0.62, p[0]))
    # Body plates + side walls.
    tris = earclip(outline)
    depth = 0.115
    def plate(z, flip, mat, name):
        pos = [(x, y, z) for x, y in outline]
        nrm = [(0, 0, -1 if flip else 1)] * len(pos)
        uv = [((x + 0.22) / 0.44, (y - 0.37) / 0.5) for x, y in outline]
        idx = []
        for a, b, c in tris:
            idx += [a, c, b] if flip else [a, b, c]
        return g.mesh(name, pos, nrm, uv, idx, mat)
    top_m = plate(depth / 2, False, spruce, "body_top_spruce")
    bot_m = plate(-depth / 2, True, mahog, "body_back_mahogany")
    pos, nrm, uv, idx = [], [], [], []
    n = len(outline)
    for i in range(n):
        x0, y0 = outline[i]; x1, y1 = outline[(i + 1) % n]
        mx, my = (x0 + x1) / 2, (y0 + y1) / 2
        L = math.hypot(x1 - x0, y1 - y0) or 1.0
        nxv, nyv = -(y1 - y0) / L, (x1 - x0) / L
        if nxv * mx + nyv * my < 0: nxv, nyv = -nxv, -nyv
        b = len(pos)
        for (x, y, z) in ((x0, y0, -depth/2), (x1, y1, -depth/2), (x1, y1, depth/2), (x0, y0, depth/2)):
            pos.append((x, y, z)); nrm.append((nxv, nyv, 0)); uv.append((x * 3, z * 3))
        idx += quad_tri(b, b + 1, b + 2, b + 3, flip=True)
    side_m = g.mesh("body_sides_mahogany", pos, nrm, uv, idx, mahog)
    roots = []
    roots.append(g.node("body_top", top_m)); roots.append(g.node("body_back", bot_m))
    roots.append(g.node("body_sides", side_m))
    # Soundhole + rosette at y ~ 0.66 (14th fret area), radius 0.052.
    sh_y = 0.66
    disc = ring_mesh(g, 0, sh_y, depth / 2 - 0.004, 0.0, 0.052, dark, "soundhole", 40)
    roots.append(g.node("soundhole", disc))
    for nm, ri, ro in (("rosette_inner", 0.054, 0.062), ("rosette_outer", 0.066, 0.076)):
        m = ring_mesh(g, 0, sh_y, depth / 2 + 0.0012, ri, ro, ros, nm, 56)
        roots.append(g.node(nm, m))
    # Neck (maple) from body joint to nut; fretboard sits on top (curved radius).
    neck_len = fret_dist(0) - 0.0  # nut at y=0.42+... place nut at y=1.07
    nut_y = 1.07
    joint_y = 0.45
    neck_m = box_mesh(g, 0, (nut_y + joint_y) / 2, 0.012, 0.056,
                      nut_y - joint_y, 0.045, maple, "neck_maple", taper_x=0.82)
    roots.append(g.node("neck", neck_m, t=[0, 0, 0]))
    # Curved fretboard: grid across width with cylindrical radius 0.24 m.
    cols, rows, R = 9, 40, 0.24
    fb_top_y, fb_bot_y = nut_y, joint_y - 0.06
    pos, nrm, uv, idx = [], [], [], []
    for r_i in range(rows + 1):
        y = fb_bot_y + (fb_top_y - fb_bot_y) * r_i / rows
        wdt = 0.052 + (y - fb_bot_y) / (fb_top_y - fb_bot_y) * -0.006
        for c_i in range(cols + 1):
            x = -wdt / 2 + wdt * c_i / cols
            zc = math.sqrt(max(R * R - x * x, 0)) - math.sqrt(R * R - (wdt / 2) ** 2)
            pos.append((x, y, depth / 2 + 0.010 + zc))
            nrm.append((x / R, 0, math.sqrt(max(1 - (x / R) ** 2, 0))))
            uv.append((c_i / cols, r_i / rows))
    for r_i in range(rows):
        for c_i in range(cols):
            a = r_i * (cols + 1) + c_i
            idx += quad_tri(a, a + 1, a + cols + 2, a + cols + 1)
    fb_m = g.mesh("fretboard_rosewood", pos, nrm, uv, idx, rose)
    roots.append(g.node("fretboard", fb_m))
    # Frets 1..22 as thin curved-ish bars (boxes) + pearl inlays.
    fb_z = depth / 2 + 0.012
    for f in range(1, 23):
        y = nut_y - fret_dist(f)
        wdt = 0.052 - (nut_y - y) * 0.004
        m = box_mesh(g, 0, y, fb_z + 0.0012, wdt, 0.0022, 0.0016, nickel, f"fret_{f:02d}")
        roots.append(g.node(f"fret_{f:02d}", m))
    inlay_frets = {3: [0.0], 5: [0.0], 7: [0.0], 9: [0.0],
                   12: [-0.013, 0.013], 15: [0.0], 17: [0.0], 19: [0.0], 21: [0.0]}
    for f, offs in inlay_frets.items():
        y_mid = nut_y - (fret_dist(f) + fret_dist(f - 1)) / 2
        for k, off in enumerate(offs):
            m = cylinder_z(g, off, y_mid, fb_z + 0.0006, 0.0042, 0.0012, pearl,
                           f"inlay_{f}_{k}", seg=18)
            # cylinder_z axis is Z already: perfect for a flat dot facing up.
            roots.append(g.node(f"inlay_{f}_{k}", m))
    # Nut + saddle (bone).
    roots.append(g.node("nut", box_mesh(g, 0, nut_y, fb_z + 0.002, 0.054, 0.004, 0.005,
                                        bone, "nut_bone")))
    bridge_y = nut_y - SCALE_LEN
    roots.append(g.node("bridge", box_mesh(g, 0, bridge_y, depth / 2 + 0.004, 0.15,
                                           0.028, 0.008, rose, "bridge_rosewood")))
    roots.append(g.node("saddle", box_mesh(g, 0, bridge_y + 0.004, depth / 2 + 0.009,
                                           0.068, 0.003, 0.003, bone, "saddle_bone")))
    for i in range(6):  # bridge pins
        x = -0.030 + i * 0.012
        m = cylinder_z(g, x, bridge_y - 0.008, depth / 2 + 0.009, 0.0026, 0.004,
                       bone, f"bridgepin_{i}", seg=10)
        roots.append(g.node(f"bridge_pin_{i}", m))
    # Headstock + 6 tuning machines (3 per side).
    head_y = nut_y + 0.085
    roots.append(g.node("headstock", box_mesh(g, 0, head_y, fb_z - 0.004, 0.072, 0.17,
                                              0.014, rose, "headstock", taper_x=1.12)))
    for i in range(6):
        side = -1 if i < 3 else 1
        k = i % 3
        y = nut_y + 0.035 + k * 0.048
        x = side * 0.047
        post = cylinder_z(g, side * 0.022, y, fb_z + 0.002, 0.0032, 0.012, nickel,
                          f"tuner_post_{i}", seg=10)
        roots.append(g.node(f"tuner_post_{i}", post))
        key = box_mesh(g, x, y, fb_z - 0.006, 0.020, 0.010, 0.003, pearl, f"tuner_key_{i}")
        roots.append(g.node(f"tuner_key_{i}", key))
    # Strings: nut -> saddle (+ over soundhole), wound gauges for low 3.
    radii = [0.00085, 0.00072, 0.00060, 0.00042, 0.00034, 0.00028]  # low E..high E
    for s in range(6):
        x_nut = -0.021 + s * 0.0084
        x_br = -0.030 + s * 0.012
        length = nut_y - bridge_y
        cy = (nut_y + bridge_y) / 2
        # straight cylinder along Y built from Z-cylinder then rotated via node.
        m = cylinder_z(g, 0, 0, 0, radii[s], length, bronze if s < 3 else steel,
                       f"string_{s}", seg=8)
        rot = [math.sin(math.pi / 4 * 0 + 0), 0, 0, 1]  # placeholder replaced below
        # Rotate +90deg about X: Z axis -> Y axis. Quaternion (sin45,0,0,cos45).
        q = [0.7071068, 0, 0, 0.7071068]
        mid_x = (x_nut + x_br) / 2
        roots.append(g.node(f"string_{s}", m, t=[mid_x, cy, fb_z + 0.004], r=q))
    g.write(os.path.join(MODELS, "guitar_body.glb"), roots)

def capsule(g, r, length, mat, name, seg=10):
    """Capsule-ish segment along +Y from origin (finger bone), for hand FK."""
    body = cylinder_z(g, 0, length / 2, 0, r, length, mat, name + "_cyl", seg=seg)
    # rotate cylinder (axis Z) to axis Y via node rotation; children handled by caller.
    return body

def make_hand():
    print("Hand GLB...")
    g = GLB()
    skin = g.material("hand_skin", (0.86, 0.64, 0.50), 0.55)
    skin2 = g.material("hand_skin_shadow", (0.78, 0.56, 0.43), 0.65)
    nail = g.material("fingernail", (0.92, 0.80, 0.70), 0.35)
    # Palm: rounded box approximated by scaled sphere grid.
    pos, nrm, uv, idx = [], [], [], []
    SX, SY, SZ, NA, NB = 0.042, 0.052, 0.016, 12, 10
    for j in range(NB + 1):
        phi = math.pi * j / NB
        for i in range(NA + 1):
            th = 2 * math.pi * i / NA
            x = SX * math.sin(phi) * math.cos(th)
            y = SY * math.cos(phi)
            z = SZ * math.sin(phi) * math.sin(th)
            pos.append((x, y, z))
            n = np.array([x / (SX * SX), y / (SY * SY), z / (SZ * SZ)])
            n = n / (np.linalg.norm(n) + 1e-9)
            nrm.append(tuple(n)); uv.append((i / NA, j / NB))
    for j in range(NB):
        for i in range(NA):
            a = j * (NA + 1) + i
            idx += [a, a + NA + 1, a + 1, a + 1, a + NA + 1, a + NA + 2]
    palm_m = g.mesh("palm", pos, nrm, uv, idx, skin)
    finger_specs = {  # name: (base x offset, radii, [prox, mid, dist] lengths)
        "thumb":  (-0.038, [0.0115, 0.0105, 0.0095], [0.038, 0.030, 0.024], -0.72),
        "index":  (-0.027, [0.0085, 0.0078, 0.0070], [0.040, 0.026, 0.020], 0.0),
        "middle": (-0.009, [0.0088, 0.0081, 0.0072], [0.045, 0.030, 0.022], 0.02),
        "ring":   (0.009,  [0.0085, 0.0078, 0.0070], [0.042, 0.028, 0.021], -0.02),
        "pinky":  (0.027,  [0.0072, 0.0066, 0.0060], [0.032, 0.022, 0.017], -0.05),
    }
    joint_names = [("mcp", "proximal"), ("pip", "intermediate"), ("dip", "distal")]
    roots = [g.node("palm_root", palm_m, t=[0, 0, 0])]
    for fname, (bx, radii, lens, fan) in finger_specs.items():
        by = 0.046 if fname != "thumb" else 0.005
        parent_children = []
        prev_node = None
        y_off = by
        x_off = bx
        for seg_i, (joint, segname) in enumerate(joint_names):
            r = radii[seg_i]; L = lens[seg_i]
            cm = capsule(g, r, L, skin if seg_i < 2 else skin2, f"{fname}_{segname}")
            qx = [math.sin(math.pi / 4), 0, 0, math.cos(math.pi / 4)]
            seg_node = g.node(f"{fname}_{joint}", cm,
                              t=[0, L if seg_i else 0.0, 0], r=qx)
            nail_m = None
            if seg_i == 2:  # distal nail plate
                nail_m = box_mesh(g, 0, L * 0.55, 0, r * 1.15, L * 0.7, 0.0016,
                                  nail, f"{fname}_nail")
            if prev_node is None:
                root_joint = g.node(f"{fname}_root", None, children=[seg_node],
                                    t=[x_off, y_off, 0])
                # fan rotation about Z at root
                half = fan / 2
                g.nodes[root_joint]["rotation"] = [0, 0, math.sin(half), math.cos(half)]
                roots.append(root_joint)
            else:
                g.nodes[prev_node]["children"] = g.nodes[prev_node].get("children", []) + [seg_node]
            if nail_m is not None:
                nn = g.node(f"{fname}_nail", nail_m, t=[0, 0, r])
                g.nodes[seg_node]["children"] = [nn]
            prev_node = seg_node
    g.write(os.path.join(MODELS, "hand_rig.glb"), roots)

# ---------------------------------------------------------------- audio ---
def body_filter(x):
    """Wood-body resonance EQ: low shelf + peaks near 100/200/400 Hz."""
    from scipy.signal import butter, sosfilt
    sos = butter(2, 90, btype="lowpass", fs=SR, output="sos")
    y = sosfilt(sos, x) * 0.55 + x * 0.45
    for f0, q in ((100, 6.0), (198, 8.0), (392, 10.0), (780, 14.0)):
        # simple peaking biquad
        A = 10 ** (7.0 / 40.0)
        w0 = 2 * math.pi * f0 / SR
        alpha = math.sin(w0) / (2 * q)
        b0 = 1 + alpha * A; b1 = -2 * math.cos(w0); b2 = 1 - alpha * A
        a0 = 1 + alpha / A; a1 = -2 * math.cos(w0); a2 = 1 - alpha / A
        b = np.array([b0, b1, b2]) / a0; a = np.array([a0, a1, a2]) / a0
        from scipy.signal import lfilter
        y = lfilter(b, a, y)
    return y

def karplus_strong(freq, dur=2.2, pick_pos=0.22, damp=0.996, stereo=True):
    """Extended Karplus-Strong: shaped noise burst, pick comb, dispersion."""
    n = int(SR * dur)
    N = max(2, int(round(SR / freq)))
    rng = np.random.default_rng(int(freq * 10))
    # excitation: noise shaped by pick-position comb (notch at pick point_ratios)
    exc = rng.standard_normal(N * 4)
    # one-pole lowpass bright->dark evolution baked into excitation spectrum
    exc = np.convolve(exc, np.array([0.35, 0.65]), mode="same")
    # Sample-accurate KS: circular delay line, midpoint-average feedback with
    # dispersion (allpass-ish neighbour blend) and pick-position comb output.
    buf = exc[:N].astype(np.float64).copy()
    out = np.zeros(n)
    stretch = 0.18 + 0.10 * (freq / 330.0)  # dispersion blend amount
    write_i = 0
    for i in range(n):
        cur = buf[write_i]
        nxt = buf[(write_i + 1) % N]
        prev = buf[(write_i - 1) % N]
        # pick comb tap: a fraction of the signal delayed by the pick point
        tap = buf[(write_i + max(1, int(N * pick_pos))) % N]
        out[i] = 0.86 * cur + 0.14 * tap
        fed = (0.5 * (cur + nxt)) * damp
        fed = (1.0 - stretch) * fed + stretch * 0.5 * (prev + nxt) * damp
        buf[write_i] = fed
        write_i = (write_i + 1) % N
    # pick attack transient: 3 ms bright click shaped by pick hardness
    atk = int(SR * 0.003)
    out[:atk] *= np.linspace(1.6, 0.7, atk)
    out = body_filter(out)
    # gentle exponential tail trim
    fade = np.ones(n); fl = int(SR * 0.25)
    fade[-fl:] = np.linspace(1, 0.0, fl)
    out *= fade
    peak = np.max(np.abs(out)) + 1e-9
    out *= (0.82 / peak)
    if not stereo:
        return out, out
    amb = np.roll(out, int(SR * 0.011)) * 0.16 + np.roll(out, int(SR * 0.023)) * 0.07
    right = out * 0.92 + amb
    right *= 0.82 / (np.max(np.abs(right)) + 1e-9)
    return out, right

def write_wav(path, left, right):
    inter = np.stack([left, right], -1)
    inter = np.clip(inter, -1, 1)
    pcm = (inter * 32767).astype(np.int16)
    with wave.open(path, "wb") as w:
        w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes(pcm.tobytes())

def make_audio():
    print("Audio samples...")
    open_notes = [("E2", 82.41), ("A2", 110.0), ("D3", 146.83),
                  ("G3", 196.0), ("B3", 246.94), ("E4", 329.63)]
    def freq(midi):
        return 440.0 * 2 ** ((midi - 69) / 12)
    string_midi = [40, 45, 50, 55, 59, 64]  # E2 A2 D3 G3 B3 E4 (low->high string idx 0)
    for s, (nm, f0) in enumerate(open_notes):
        l, r = karplus_strong(f0, 2.0)
        p = os.path.join(AUD, "strings", f"open_s{s+1}_{nm}.wav")
        write_wav(p, l, r); print("  snd:", os.path.basename(p))
    # Fretted references: each string at frets 5, 7, 12 (multi-fret coverage).
    for s in range(6):
        for fr in (5, 7, 12):
            midi = string_midi[s] + fr
            l, r = karplus_strong(freq(midi), 1.6)
            p = os.path.join(AUD, "strings", f"s{s+1}_fret{fr}_{fr}fr.wav")
            write_wav(p, l, r)
    # High register references to E5 (midi 76) via high string frets.
    for fr, midi in ((17, 81),):
        l, r = karplus_strong(freq(midi), 1.4)
        write_wav(os.path.join(AUD, "strings", "s6_fret17.wav"), l, r)
    # Metronome woodblock ticks: pitched damped sine + noise knock.
    def tick(freq_hz, dur, gain, path):
        n = int(SR * dur)
        t = np.arange(n) / SR
        tone = np.sin(2 * math.pi * freq_hz * t) * np.exp(-t * 90)
        tone += 0.4 * np.sin(2 * math.pi * freq_hz * 2.76 * t) * np.exp(-t * 160)
        noise = RNG.standard_normal(n) * np.exp(-t * 260) * 0.35
        s = (tone + noise) * gain
        s *= 0.9 / (np.max(np.abs(s)) + 1e-9)
        write_wav(path, s, s * 0.96)
    tick(2050, 0.07, 0.85, os.path.join(AUD, "metronome", "tick_high.wav"))
    tick(1420, 0.06, 0.7, os.path.join(AUD, "metronome", "tick_low.wav"))
    def click(dur, f0, gain, path):
        n = int(SR * dur); t = np.arange(n) / SR
        s = (np.sin(2 * math.pi * f0 * t) * np.exp(-t * 120)
             + RNG.standard_normal(n) * np.exp(-t * 300) * 0.2) * gain
        s *= 0.8 / (np.max(np.abs(s)) + 1e-9)
        write_wav(path, s, s)
    click(0.045, 2600, 0.5, os.path.join(AUD, "ui", "tap_soft.wav"))
    click(0.35, 1568, 0.6, os.path.join(AUD, "ui", "lock_chime.wav"))
    print("  snd: metronome/ui clicks")

# ------------------------------------------------------------- launcher ---
def draw_emblem(size, fg=True):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    m = size
    if fg:
        # dark rounded tile
        r = int(m * 0.22)
        d.rounded_rectangle([0, 0, m - 1, m - 1], r, fill=(13, 17, 24, 255))
        # fretboard: angled neck band with fret lines + strings
        cx, cy = m * 0.5, m * 0.52
        ang = math.radians(-24)
        L = m * 0.72; W = m * 0.30
        ux, uy = math.cos(ang), math.sin(ang)
        vx, vy = -uy, ux
        def pt(a, b):
            return (cx + ux * a + vx * b, cy + uy * a + vy * b)
        d.polygon([pt(-L/2, -W/2), pt(L/2, -W/2), pt(L/2, W/2), pt(-L/2, W/2)],
                  fill=(46, 32, 22, 255))
        for i in range(6):
            b = -W * 0.36 + i * W * 0.144
            d.line([pt(-L/2, b), pt(L/2, b)], fill=(214, 220, 232, 255), width=max(1, m // 90))
        for i in range(5):
            a = -L/2 + (i + 1) * L / 6
            d.line([pt(a, -W/2), pt(a, W/2)], fill=(168, 176, 192, 255), width=max(1, m // 110))
        # soundhole
        hx, hy = pt(L * 0.18, 0)
        rr = W * 0.34
        d.ellipse([hx - rr, hy - rr, hx + rr, hy + rr], fill=(8, 10, 14, 255),
                  outline=(245, 166, 35, 255), width=max(2, m // 40))
        # finger dots (sapphire/amber/green)
        for (a, b, c) in ((-L*0.28, -W*0.2, (46,139,255,255)),
                          (-L*0.12, 0.0, (245,166,35,255)),
                          (L*0.02, W*0.18, (24,201,126,255))):
            px, py = pt(a, b)
            rad = m * 0.035
            d.ellipse([px-rad, py-rad, px+rad, py+rad], fill=c)
    else:
        d.rounded_rectangle([0, 0, m-1, m-1], int(m*0.22), fill=(10, 12, 16, 255))
    return img

def make_icons():
    print("Launcher icons...")
    dens = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for name, px in dens.items():
        d = os.path.join(RES, f"mipmap-{name}")
        os.makedirs(d, exist_ok=True)
        draw_emblem(px).save(os.path.join(d, "ic_launcher.png"))
        draw_emblem(px).save(os.path.join(d, "ic_launcher_round.png"))
    ad = os.path.join(RES, "mipmap-anydpi-v26")
    os.makedirs(ad, exist_ok=True)
    for nm, inner in (("ic_launcher.xml", "@mipmap/ic_launcher_foreground"),
                      ("ic_launcher_round.xml", "@mipmap/ic_launcher_foreground")):
        open(os.path.join(ad, nm), "w").write(
            '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon '
            'xmlns:android="http://schemas.android.com/apk/res/android">'
            f'<background android:drawable="@color/launcher_bg"/>'
            f'<foreground android:drawable="{inner}"/></adaptive-icon>\n')
    # adaptive foreground at xxxhdpi (432) + background layer png
    fg = draw_emblem(432, fg=False)
    bgimg = Image.new("RGBA", (432, 432), (10, 12, 16, 255))
    bgimg.save(os.path.join(RES, "mipmap-xxxhdpi", "ic_launcher_background.png"))
    fg.save(os.path.join(RES, "mipmap-xxxhdpi", "ic_launcher_foreground.png"))
    # Splash logo + background drawable.
    draw_emblem(1024).save(os.path.join(RES, "drawable", "splash_logo.png"))
    open(os.path.join(RES, "drawable", "splash_background.xml"), "w").write(
        '<?xml version="1.0" encoding="utf-8"?>\n<layer-list '
        'xmlns:android="http://schemas.android.com/apk/res/android">'
        '<item android:drawable="@color/studio_canvas"/>'
        '<item android:width="180dp" android:height="180dp" '
        'android:gravity="center" android:drawable="@drawable/splash_logo"/>'
        '</layer-list>\n')

# ------------------------------------------------------- vector icons -----
ICON_PATHS = {
    "ic_home": "M4,11 L12,4 L20,11 L20,20 L13.5,20 L13.5,14 L10.5,14 L10.5,20 L4,20 Z",
    "ic_learn": "M5,4 L19,4 L19,20 L5,20 Z M8,8 L16,8 M8,12 L16,12 M8,16 L13,16",
    "ic_chords": "M6,4 L18,4 L18,20 L6,20 Z M9,8 h6 M9,12 h6 M9,16 h6",
    "ic_practice": "M7,4 L19,12 L7,20 Z",
    "ic_tuner": "M4,16 A8,8 0 1,1 20,16 M12,16 L15.5,9.5 M5,20 h14",
    "ic_metronome": "M9,3 L15,3 L18,21 L6,21 Z M12,21 L15.5,10",
    "ic_guitar": "M15,4 L20,9 L12,17 L8,13 Z M8,13 L4,20 L3,16 L7,12 Z M13,8 l3,3",
    "ic_hand": "M8,21 L8,10 M8,10 C8,8 9,7 10,7 C11,7 11,8 11,10 L11,6 C11,4.5 13,4.5 13,6 L13,10 L13,5.5 C13,4 15,4 15,5.5 L15,11 L15,7 C15,5.5 17,5.5 17,7 L17,13 C17,17 14,21 10.5,21 Z",
    "ic_camera": "M4,8 L20,8 L20,18 L4,18 Z M9,8 L10.5,5.5 L13.5,5.5 L15,8 M12,16 m-3,0 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0",
    "ic_volume": "M4,10 L8,10 L13,5 L13,19 L8,14 L4,14 Z M16,9.5 A4.5,4.5 0 0,1 16,14.5 M18.5,7 A8,8 0 0,1 18.5,17",
    "ic_volume_mute": "M4,10 L8,10 L13,5 L13,19 L8,14 L4,14 Z M16,9 L21,14 M21,9 L16,14",
    "ic_vibrate": "M7,4 L17,4 L17,20 L7,20 Z M3.5,9 L3.5,15 M20.5,9 L20.5,15",
    "ic_settings": "M12,8.5 a3.5,3.5 0 1,0 0.01,0 M12,3 v3 M12,18 v3 M3,12 h3 M18,12 h3 M5.6,5.6 L7.8,7.8 M16.2,16.2 L18.4,18.4 M18.4,5.6 L16.2,7.8 M7.8,16.2 L5.6,18.4",
    "ic_star": "M12,3 L14.6,9 L21,9.4 L16,13.4 L17.6,19.8 L12,16.6 L6.4,19.8 L8,13.4 L3,9.4 L9.4,9 Z",
    "ic_flame": "M12,3 C13,7 17,9 17,14 a5,5 0 0,1 -10,0 C7,10 10,8 11,5 C11.6,6.6 12.4,7 13,7 C12.6,5.4 12.2,4.2 12,3 Z",
    "ic_calendar": "M4,6 L20,6 L20,20 L4,20 Z M4,10 L20,10 M8,3.5 L8,7 M16,3.5 L16,7",
    "ic_chart": "M4,20 L4,12 M9,20 L9,8 M14,20 L14,13 M19,20 L19,5 M3,20 L21,20",
    "ic_award": "M12,14 m-5,0 a5,5 0 1,0 10,0 a5,5 0 1,0 -10,0 M9,13 L7.5,21 L12,18.4 L16.5,21 L15,13",
    "ic_search": "M11,5 a6,6 0 1,0 0.01,0 M15.5,15.5 L20,20",
    "ic_filter": "M4,5 L20,5 L14,12.5 L14,19 L10,19 L10,12.5 Z",
    "ic_share": "M12,3 L12,15 M8.5,6 L12,3 L15.5,6 M5,12 L5,21 L19,21 L19,12",
    "ic_export": "M12,4 L12,15 M8,11 L12,15 L16,11 M5,19 L19,19",
    "ic_import": "M12,15 L12,4 M8,8 L12,4 L16,8 M5,19 L19,19",
    "ic_left_handed": "M20,12 C20,8 17,5 12,5 C7,5 4,8 4,12 C4,16 7,19 12,19 C17,19 20,16 20,12 Z M8,12 C8,10 9,9 10,10 C11,11 10,13 10,14 M13,10 C14,9 15.5,10 15,12 C14.7,13 14,13.5 14,15",
    "ic_right_handed": "M4,12 C4,8 7,5 12,5 C17,5 20,8 20,12 C20,16 17,19 12,19 C7,19 4,16 4,12 Z M16,12 C16,10 15,9 14,10 C13,11 14,13 14,14 M11,10 C10,9 8.5,10 9,12 C9.3,13 10,13.5 10,15",
    "ic_loop": "M5,8 L17,8 L14.5,5.5 M19,16 L7,16 L9.5,18.5 M17,8 L17,11 M7,16 L7,13",
    "ic_music_note": "M9,18 L9,6 L19,4 L19,16 M9,18 a3.5,3,0 1,0 0.01,0 M19,16 a3.5,3,0 1,0 0.01,0",
    "ic_check": "M4,12.5 L9.5,18 L20,6.5",
    "ic_close": "M6,6 L18,18 M18,6 L6,18",
    "ic_thumb": "M7,21 L7,11 M7,11 L11,4.5 C12.5,4 14,5 13.8,7 L13.2,11 L19,11 C20.2,11 21,12 20.6,13.2 L19,19 C18.7,20 17.8,21 16.7,21 Z",
    "ic_strum_down": "M12,3 L12,16 M7,12 L12,17 L17,12 M5,20 L19,20",
    "ic_strum_up": "M12,20 L12,7 M7,11 L12,6 L17,11 M5,4 L19,4",
    "ic_play_circle": "M12,3 a9,9 0 1,0 0.01,0 M10,8.5 L16,12 L10,15.5 Z",
    "ic_pause_circle": "M12,3 a9,9 0 1,0 0.01,0 M9.5,8.5 L9.5,15.5 M14.5,8.5 L14.5,15.5",
    "ic_3d": "M12,3 L20,7.5 L20,16.5 L12,21 L4,16.5 L4,7.5 Z M12,3 L12,12 M4,7.5 L12,12 L20,7.5",
    "ic_spark": "M12,3 L13.8,10.2 L21,12 L13.8,13.8 L12,21 L10.2,13.8 L3,12 L10.2,10.2 Z",
    "ic_target": "M12,4 a8,8 0 1,0 0.01,0 M12,8 a4,4 0 1,0 0.01,0 M12,11 a1,1 0 1,0 0.01,0",
    "ic_timer": "M12,5 a7,7 0 1,0 0.01,0 M12,5 L12,2 M9,2 L15,2 M12,9 L12,12.5 L15,14.5",
    "ic_eye": "M2.5,12 C5,6.5 8.5,4.5 12,4.5 C15.5,4.5 19,6.5 21.5,12 C19,17.5 15.5,19.5 12,19.5 C8.5,19.5 5,17.5 2.5,12 Z M12,9.5 a2.5,2.5 0 1,0 0.01,0",
    "ic_mirror": "M12,3 L12,21 M7,7 L3.5,12 L7,17 M17,7 L20.5,12 L17,17",
    "ic_back": "M20,12 L5,12 M10,6 L4.5,12 L10,18",
    "ic_delete": "M5,5 L19,5 M9,5 L9,3.5 L15,3.5 L15,5 M7,5 L8,20 L16,20 L17,5 M10.5,10 L10.5,16.5 M13.5,10 L13.5,16.5",
    "ic_add": "M12,5 L12,19 M5,12 L19,12",
    "ic_wave": "M3,12 C5,5 8,5 10,12 C12,19 15,19 17,12 C18.5,7 20,8 21,12",
    "ic_open3d": "M12,3 L20,7.5 L20,16.5 L12,21 L4,16.5 L4,7.5 Z M12,3 L12,12 M4,7.5 L12,12 L20,7.5",
    "ic_diagram": "M6,4 L18,4 L18,20 L6,20 Z M9,8 a1.6,1.6 0 1,0 0.01,0 M14,12 a1.6,1.6 0 1,0 0.01,0 M9,16 a1.6,1.6 0 1,0 0.01,0",
    "ic_layers": "M12,4 L21,9 L12,14 L3,9 Z M3,13.5 L12,18.5 L21,13.5 M3,17.5 L12,22.5 L21,17.5",
}

def make_vector_icons():
    for name, path in ICON_PATHS.items():
        xml = ('<?xml version="1.0" encoding="utf-8"?>\n'
               '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
               '    android:width="24dp" android:height="24dp"\n'
               '    android:viewportWidth="24" android:viewportHeight="24"\n'
               '    android:tint="?attr/colorControlNormal">\n'
               f'    <path android:pathData="{path}" android:strokeWidth="1.8"\n'
               '        android:strokeColor="#FFFFFFFF" android:fillColor="#00000000"\n'
               '        android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
               '</vector>\n')
        open(os.path.join(RES, "drawable", f"{name}.xml"), "w").write(xml)
    print(f"  {len(ICON_PATHS)} vector icons")

def make_chord_thumbs():
    """Minimal geometric chord diagrams for the catalogue (PNG)."""
    samples = {"C": ([-1,3,2,0,1,0],[0,3,2,0,1,0]), "G": ([3,2,0,0,0,3],[3,2,0,0,0,3]),
               "D": ([-1,-1,0,2,3,2],[0,0,0,1,3,2]), "Em": ([0,2,2,0,0,0],[2,3,0,0,0,0]),
               "Am": ([-1,0,2,2,1,0],[0,0,2,3,1,0]), "F": ([1,3,3,2,1,1],[1,3,4,2,1,1]),
               "A": ([-1,0,2,2,2,0],[0,0,1,2,3,0]), "E": ([0,2,2,1,0,0],[0,2,3,1,0,0])}
    for nm, (frets, fingers) in samples.items():
        S = 240
        img = Image.new("RGBA", (S, S), (18, 22, 30, 255))
        d = ImageDraw.Draw(img)
        x0, y0, cw, rh, rows = 45, 55, 30, 26, 4
        d.rounded_rectangle([x0-12, y0-22, x0+6*cw+12, y0+rows*rh+14], 14, fill=(24,30,42,255))
        for r in range(rows+1):
            d.line([x0, y0+r*rh, x0+5*cw, y0+r*rh], fill=(141,151,168,255), width=2)
        for s in range(6):
            d.line([x0+s*cw, y0, x0+s*cw, y0+rows*rh], fill=(141,151,168,255), width=2)
        colors = {1:(59,130,246),2:(16,185,129),3:(245,158,11),4:(239,68,68),0:(34,211,238)}
        for s, f in enumerate(frets):
            x = x0+s*cw
            if f == -1:
                d.text((x-6, y0-22), "x", fill=(100,116,139,255))
            elif f == 0:
                d.ellipse([x-7, y0-20, x+7, y0-6], outline=(34,211,238,255), width=2)
            else:
                d.ellipse([x-10, y0+(f-1)*rh+2, x+10, y0+(f-1)*rh+22], fill=colors.get(fingers[s], (59,130,246,255)))
        img.save(os.path.join(ASSETS, "chord_thumbs", f"{nm}.png"))

def main():
    make_textures()
    make_guitar()
    make_hand()
    make_audio()
    make_icons()
    make_vector_icons()
    make_chord_thumbs()
    print("Asset pipeline complete.")

if __name__ == "__main__":
    main()
