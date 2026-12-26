// PBR material factory: binds the generated texture sets to MeshStandardMaterial
// instances shared by the guitar, hand and marker systems.
import * as THREE from 'three';

const texLoader = new THREE.TextureLoader();

function loadTex(path, { srgb = false, repeat = 1 } = {}) {
  const t = texLoader.load(path);
  t.wrapS = t.wrapT = THREE.RepeatWrapping;
  t.repeat.set(repeat, repeat);
  if (srgb) t.colorSpace = THREE.SRGBColorSpace;
  t.anisotropy = 8;
  return t;
}

export const FINGER_COLORS = {
  1: new THREE.Color('#3B82F6'), 2: new THREE.Color('#10B981'),
  3: new THREE.Color('#F59E0B'), 4: new THREE.Color('#EF4444'),
  T: new THREE.Color('#A855F7'), O: new THREE.Color('#22D3EE'),
  X: new THREE.Color('#64748B'),
};

export function buildMaterials(renderer) {
  const base = '../textures/';
  const envTex = loadTex(base + 'studio_env.png', { srgb: true });
  envTex.mapping = THREE.EquirectangularReflectionMapping;
  const pmrem = new THREE.PMREMGenerator(renderer);
  const envRT = pmrem.fromEquirectangular(envTex);
  const envMap = envRT.texture;

  const wood = (name, roughScale = 1) => ({
    map: loadTex(base + name + '_albedo.png', { srgb: true }),
    roughnessMap: loadTex(base + name + '_rough.png'),
    normalMap: loadTex(base + name + '_normal.png'),
    roughness: roughScale, metalness: 0.0, envMapIntensity: 0.55,
  });

  const mats = {
    spruce: new THREE.MeshStandardMaterial(wood('spruce', 0.95)),
    mahogany: new THREE.MeshStandardMaterial(wood('mahogany', 0.85)),
    rosewood: new THREE.MeshStandardMaterial(wood('rosewood', 1.0)),
    maple: new THREE.MeshStandardMaterial(wood('maple', 0.7)),
    nickel: new THREE.MeshStandardMaterial({
      map: loadTex(base + 'nickel_albedo.png', { srgb: true }),
      metalnessMap: loadTex(base + 'nickel_metal.png'),
      roughnessMap: loadTex(base + 'nickel_rough.png'),
      normalMap: loadTex(base + 'nickel_normal.png'),
      metalness: 1.0, roughness: 1.0, envMapIntensity: 1.35,
    }),
    bone: new THREE.MeshStandardMaterial({
      map: loadTex(base + 'bone_albedo.png', { srgb: true }),
      normalMap: loadTex(base + 'bone_normal.png'),
      roughness: 0.45, metalness: 0.0, envMapIntensity: 0.5,
    }),
    pearl: new THREE.MeshStandardMaterial({
      map: loadTex(base + 'inlay_pearl.png', { srgb: true }),
      roughness: 0.18, metalness: 0.15, envMapIntensity: 1.2,
      iridescence: 0.65, iridescenceIOR: 1.3,
    }),
    dark: new THREE.MeshStandardMaterial({ color: 0x07080a, roughness: 1.0, metalness: 0.0 }),
    rosette: new THREE.MeshStandardMaterial({
      color: 0x8a5a2b, roughness: 0.6, metalness: 0.1, envMapIntensity: 0.7 }),
    steel: new THREE.MeshStandardMaterial({
      color: 0xd7dce4, metalness: 1.0, roughness: 0.28, envMapIntensity: 1.3 }),
    bronze: new THREE.MeshStandardMaterial({
      color: 0xb0793f, metalness: 1.0, roughness: 0.42, envMapIntensity: 1.15,
      bumpMap: loadTex(base + 'woundstring_bump.png'), bumpScale: 0.6 }),
    skin: new THREE.MeshStandardMaterial({
      color: 0xdca97e, roughness: 0.62, metalness: 0.0, envMapIntensity: 0.35,
      sheen: 0.35, sheenColor: new THREE.Color(0xffd9b0) }),
    skinGhost: new THREE.MeshStandardMaterial({
      color: 0x9fd4ff, roughness: 0.25, metalness: 0.0, transparent: true, opacity: 0.32,
      envMapIntensity: 0.9, depthWrite: false }),
    nail: new THREE.MeshStandardMaterial({ color: 0xe8cdb4, roughness: 0.35, envMapIntensity: 0.6 }),
  };
  Object.values(mats).forEach((m) => { m.envMap = envMap; m.envMapIntensity = m.envMapIntensity ?? 0.6; });
  return { mats, envMap };
}

export function glassCapsuleMaterial(finger) {
  const c = FINGER_COLORS[finger] || FINGER_COLORS[1];
  return new THREE.MeshPhysicalMaterial({
    color: c, transparent: true, opacity: 0.72, roughness: 0.12, metalness: 0.0,
    emissive: c.clone().multiplyScalar(0.55), emissiveIntensity: 0.85,
    clearcoat: 1.0, clearcoatRoughness: 0.12, envMapIntensity: 1.4,
  });
}

export function textSprite(text, { color = '#F4F7FB', size = 128, font = '700 84px system-ui', pad = 26 } = {}) {
  const cv = document.createElement('canvas');
  const ctx = cv.getContext('2d');
  ctx.font = font;
  const tw = Math.ceil(ctx.measureText(text).width);
  cv.width = tw + pad * 2; cv.height = size + pad;
  const g = cv.getContext('2d');
  g.font = font; g.textAlign = 'center'; g.textBaseline = 'middle';
  g.shadowColor = 'rgba(0,0,0,0.85)'; g.shadowBlur = 10;
  g.fillStyle = color;
  g.fillText(text, cv.width / 2, cv.height / 2 + 2);
  const tex = new THREE.CanvasTexture(cv);
  tex.colorSpace = THREE.SRGBColorSpace;
  const mat = new THREE.SpriteMaterial({ map: tex, transparent: true, depthTest: false });
  const sp = new THREE.Sprite(mat);
  const h = 0.016;
  sp.scale.set(h * cv.width / cv.height, h, 1);
  sp.renderOrder = 30;
  return sp;
}
