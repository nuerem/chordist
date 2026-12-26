// Loads the baked dreadnought GLB and rebinds its primitives to the PBR
// material set. Falls back to a procedural primitive build if the GLB fails.
import * as THREE from 'three';
import { GLTFLoader } from '../vendor/GLTFLoader.js';

// Geometry constants mirror tools/generate_assets.py exactly.
export const GUITAR = {
  scaleLength: 0.65, nutY: 1.07, bridgeY: 0.42, bodyDepth: 0.115,
  fretboardZ: 0.115 / 2 + 0.012, soundhole: new THREE.Vector2(0, 0.66),
};
export function fretY(fret) {
  const L = GUITAR.scaleLength;
  return GUITAR.nutY - (L - L / Math.pow(2, fret / 12));
}
export function stringXAt(stringIdx, y) {
  // Strings run from nut (x -0.021..0.021) to bridge (-0.030..0.030).
  const t = (GUITAR.nutY - y) / (GUITAR.nutY - GUITAR.bridgeY);
  const xNut = -0.021 + stringIdx * 0.0084;
  const xBridge = -0.030 + stringIdx * 0.012;
  return xNut + (xBridge - xNut) * Math.max(0, Math.min(1, t));
}
export function fretboardPoint(stringIdx, fret) {
  const f = Math.max(0, fret);
  const y = fret === 0 ? GUITAR.nutY - 0.004 : (fretY(f) + fretY(Math.max(0, f - 1))) / 2;
  const x = stringXAt(stringIdx, y);
  // 0.24 m radius curve lifts the centre strings slightly.
  const R = 0.24, halfW = 0.026;
  const zc = Math.sqrt(Math.max(R * R - x * x, 0)) - Math.sqrt(Math.max(R * R - halfW * halfW, 0));
  return new THREE.Vector3(x, y, GUITAR.fretboardZ + 0.0015 + zc);
}

const MATERIAL_BY_NAME = [
  [/spruce/i, 'spruce'], [/mahogany|back|sides|body_back/i, 'mahogany'],
  [/rosewood|fretboard|bridge|headstock/i, 'rosewood'], [/maple|neck/i, 'maple'],
  [/nickel|fret_|tuner_post/i, 'nickel'], [/bone|nut|saddle|pin/i, 'bone'],
  [/pearl|inlay|tuner_key/i, 'pearl'], [/soundhole/i, 'dark'],
  [/rosette/i, 'rosette'], [/string/i, 'steel'],
];

export async function loadGuitar(mats) {
  const loader = new GLTFLoader();
  try {
    const gltf = await loader.loadAsync('../models/guitar_body.glb');
    const root = gltf.scene;
    root.traverse((o) => {
      if (o.isMesh) {
        const name = (o.name || '') + ' ' + (o.parent ? o.parent.name : '');
        let mat = mats.spruce;
        for (const [re, key] of MATERIAL_BY_NAME) {
          if (re.test(name)) { mat = mats[key]; break; }
        }
        // Material override wins correctly for bronze wound strings.
        if (/string_[0-2]\b/.test(name)) mat = mats.bronze;
        o.material = mat;
        o.castShadow = true; o.receiveShadow = true;
      }
    });
    return { root, source: 'glb' };
  } catch (err) {
    console.warn('[FretFlow] guitar_body.glb failed, building fallback', err);
    return { root: buildFallback(mats), source: 'fallback' };
  }
}

function buildFallback(mats) {
  const g = new THREE.Group();
  const body = new THREE.Mesh(new THREE.CylinderGeometry(0.24, 0.24, 0.11, 40), mats.mahogany);
  body.rotation.x = Math.PI / 2; body.position.set(0, 0.62, 0); body.scale.set(0.92, 1, 1);
  const top = new THREE.Mesh(new THREE.CylinderGeometry(0.235, 0.235, 0.112, 40), mats.spruce);
  top.rotation.x = Math.PI / 2; top.position.set(0, 0.62, 0.001); top.scale.set(0.92, 1, 1);
  const hole = new THREE.Mesh(new THREE.CircleGeometry(0.052, 36), mats.dark);
  hole.position.set(0, 0.66, 0.058);
  const neck = new THREE.Mesh(new THREE.BoxGeometry(0.054, 0.62, 0.04), mats.maple);
  neck.position.set(0, 0.76, 0.01);
  const fb = new THREE.Mesh(new THREE.BoxGeometry(0.052, 0.62, 0.008), mats.rosewood);
  fb.position.set(0, 0.76, 0.035);
  g.add(body, top, hole, neck, fb);
  g.traverse((o) => { if (o.isMesh) { o.castShadow = true; o.receiveShadow = true; } });
  return g;
}
