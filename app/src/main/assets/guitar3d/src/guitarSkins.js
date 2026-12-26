// Guitar finish skins (v2.0).
// Rebinds the shared PBR materials to alternate generated texture sets:
// sitka spruce (default), amber sunburst, dark mahogany, matte obsidian and
// pale nylon cedar. The rosette picks up the HD generated ring texture.
import * as THREE from 'three';

const texLoader = new THREE.TextureLoader();

const FINISHES = {
  sitka:     { top: 'spruce',   tint: 0xffffff, roughness: 0.95, rosetteTint: 0x8a5a2b },
  sunburst:  { top: 'mahogany', tint: 0xd99a4e, roughness: 0.62, rosetteTint: 0xa8763a },
  mahogany:  { top: 'mahogany', tint: 0xffffff, roughness: 0.85, rosetteTint: 0x6e4525 },
  obsidian:  { top: 'rosewood', tint: 0x39404e, roughness: 0.55, rosetteTint: 0x2E8BFF },
  nylon:     { top: 'maple',    tint: 0xe8cf9f, roughness: 0.9,  rosetteTint: 0x9a7b4f },
};

function tryLoad(path, srgb) {
  const t = texLoader.load(path, undefined, undefined, () => {});
  t.wrapS = t.wrapT = THREE.RepeatWrapping;
  t.anisotropy = 8;
  if (srgb) t.colorSpace = THREE.SRGBColorSpace;
  return t;
}

export class GuitarSkins {
  constructor(mats) {
    this.mats = mats;
    this.current = 'sitka';
    this.rosetteTex = tryLoad('../textures/rosette_hd.png', true);
  }

  available() { return Object.keys(FINISHES); }

  applyFinish(finishId) {
    const f = FINISHES[finishId] || FINISHES.sitka;
    this.current = FINISHES[finishId] ? finishId : 'sitka';
    const top = this.mats.spruce;
    if (top) {
      top.map = tryLoad(`../textures/${f.top}_albedo.png`, true);
      top.roughnessMap = tryLoad(`../textures/${f.top}_rough.png`, false);
      top.normalMap = tryLoad(`../textures/${f.top}_normal.png`, false);
      top.color = new THREE.Color(f.tint);
      top.roughness = f.roughness;
      top.metalness = finishId === 'obsidian' ? 0.12 : 0.0;
      top.envMapIntensity = finishId === 'obsidian' ? 0.85 : 0.55;
      top.needsUpdate = true;
    }
    const ros = this.mats.rosette;
    if (ros) {
      ros.map = this.rosetteTex;
      ros.color = new THREE.Color(f.rosetteTint);
      ros.roughness = 0.5;
      ros.needsUpdate = true;
    }
    // Nylon finish lightens the fretboard to a warm cedar-adjacent tone.
    const board = this.mats.rosewood;
    if (board) {
      board.color = new THREE.Color(finishId === 'nylon' ? 0xb99a72 : 0xffffff);
      board.needsUpdate = true;
    }
    return this.current;
  }
}
