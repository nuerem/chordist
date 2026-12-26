// Live string vibration: each string is a subdivided tube whose vertices are
// displaced by a decaying standing wave when plucked. Also owns 3D picking.
import * as THREE from 'three';
import { GUITAR, fretY, stringXAt } from './guitarModel.js';

const STRING_RADII = [0.00085, 0.00072, 0.00060, 0.00042, 0.00034, 0.00028];
const SEGMENTS = 48;

export class StringPhysics {
  constructor(mats) {
    this.strings = [];
    this.group = new THREE.Group();
    this.group.name = 'vibrating_strings';
    for (let s = 0; s < 6; s++) {
      const mat = s < 3 ? mats.bronze : mats.steel;
      const geo = new THREE.CylinderGeometry(STRING_RADII[s], STRING_RADII[s],
        GUITAR.nutY - GUITAR.bridgeY, 6, SEGMENTS, true);
      geo.rotateX(Math.PI / 2); // length along +Y
      const mesh = new THREE.Mesh(geo, mat);
      mesh.position.set(0, (GUITAR.nutY + GUITAR.bridgeY) / 2, GUITAR.fretboardZ + 0.004);
      mesh.castShadow = true;
      mesh.userData.stringIndex = s;
      const base = geo.attributes.position.array.slice();
      this.strings.push({ mesh, base, amp: 0, phase: 0, exposedLen: 1 });
      this.group.add(mesh);
    }
    this.applyRestPose();
  }

  applyRestPose() {
    const nutY = GUITAR.nutY, bridgeY = GUITAR.bridgeY;
    for (let s = 0; s < 6; s++) {
      const st = this.strings[s];
      const pos = st.mesh.geometry.attributes.position;
      const midY = (nutY + bridgeY) / 2;
      const xNut = -0.021 + s * 0.0084, xBridge = -0.030 + s * 0.012;
      for (let i = 0; i < pos.count; i++) {
        const ly = st.base[i * 3 + 1];
        const worldY = midY + ly;
        const t = (nutY - worldY) / (nutY - bridgeY);
        pos.setX(i, ly * 0 + (xNut + (xBridge - xNut) * t) + st.base[i * 3]);
      }
      pos.needsUpdate = true;
      st.mesh.geometry.computeVertexNormals();
    }
  }

  pluck(stringIdx, velocity = 1.0) {
    const st = this.strings[stringIdx];
    if (!st) return;
    st.amp = 0.0028 * velocity;
    st.phase = Math.random() * Math.PI * 2;
  }

  strum(direction = 'down', currentFrets = null, onStep = null, speedRatio = 1) {
    const order = direction === 'down' ? [0, 1, 2, 3, 4, 5] : [5, 4, 3, 2, 1, 0];
    const stepMs = 42 / Math.max(0.1, speedRatio);
    order.forEach((s, k) => {
      window.setTimeout(() => {
        const fret = currentFrets ? currentFrets[s] : 0;
        if (fret !== -1) this.pluck(s, 0.9);
        if (onStep) onStep(s, fret, direction);
      }, k * stepMs);
    });
  }

  update(time, dt) {
    const nutY = GUITAR.nutY, bridgeY = GUITAR.bridgeY;
    for (let s = 0; s < 6; s++) {
      const st = this.strings[s];
      if (st.amp < 0.00002) continue;
      st.amp *= Math.exp(-dt * 2.6);
      const pos = st.mesh.geometry.attributes.position;
      const midY = (nutY + bridgeY) / 2;
      const freqVis = 9 + s * 1.7; // visible shimmer rate (scaled-down audio freq)
      for (let i = 0; i < pos.count; i++) {
        const by = st.base[i * 3 + 1];
        const worldY = midY + by;
        const t = (worldY - bridgeY) / (nutY - bridgeY); // 0 bridge .. 1 nut
        const env = Math.sin(Math.PI * t);
        const wave = Math.sin(time * freqVis * 6.28 + st.phase) * env * st.amp
          + 0.35 * Math.sin(Math.PI * 2 * t) * Math.sin(time * freqVis * 12.5) * st.amp;
        pos.setZ(i, st.base[i * 3 + 2] + wave);
        pos.setX(i, pos.getX(i) + wave * 0.12 * Math.sin(Math.PI * t));
      }
      pos.needsUpdate = true;
    }
  }

  // Raycast a tap against strings; returns {stringIndex, fret} or null.
  pick(raycaster) {
    const hits = raycaster.intersectObjects(this.strings.map((s) => s.mesh), false);
    if (!hits.length) return null;
    const s = hits[0].object.userData.stringIndex;
    const y = hits[0].point.y;
    let fret = 0;
    for (let f = 22; f >= 1; f--) {
      if (y <= fretY(f - 1) && y >= fretY(f)) { fret = f; break; }
      if (y > fretY(1)) { fret = 0; break; }
      if (y < fretY(22)) { fret = 22; break; }
    }
    return { stringIndex: s, fret, point: hits[0].point };
  }

  fretYFor(fret) { return fretY(fret); }
  xAt(s, y) { return stringXAt(s, y); }
}
