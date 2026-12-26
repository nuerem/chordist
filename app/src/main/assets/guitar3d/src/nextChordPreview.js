// Look-ahead ghost preview (v2.0 Step-by-Step Freeze support).
// Translucent "next chord" silhouettes float just above the fretboard so the
// player can pre-shape their fingers during the current bar. Finger colours
// match the v1 legend exactly (index blue, middle green, ring amber, pinky
// red, thumb purple, open cyan, muted slate).
import * as THREE from 'three';
import { fretboardPoint, GUITAR } from './guitarModel.js';

const FINGER_HEX = { 1: 0x3B82F6, 2: 0x10B981, 3: 0xF59E0B, 4: 0xEF4444, 5: 0xA855F7, 0: 0x22D3EE };

function ghostMat(colorHex, opacity) {
  return new THREE.MeshPhysicalMaterial({
    color: colorHex, transparent: true, opacity,
    roughness: 0.15, metalness: 0.0, clearcoat: 1.0,
    emissive: new THREE.Color(colorHex).multiplyScalar(0.45),
    emissiveIntensity: 0.7, depthWrite: false, envMapIntensity: 1.2,
  });
}

export class NextChordPreview {
  constructor() {
    this.group = new THREE.Group();
    this.group.name = 'next_chord_preview';
    this.group.visible = false;
    this.mats = [];
    this.ringMat = null;
    this.t = 0;
    this._buildRing();
  }

  _buildRing() {
    // Pulsing look-ahead ring hovering above the nut.
    const geo = new THREE.TorusGeometry(0.055, 0.0035, 8, 40);
    this.ringMat = ghostMat(0x22D3EE, 0.55);
    this.ring = new THREE.Mesh(geo, this.ringMat);
    const p = fretboardPoint(2, 1);
    this.ring.position.set(p.x, GUITAR.nutY + 0.035, p.z + 0.05);
    this.ring.rotation.x = Math.PI / 2.4;
    this.group.add(this.ring);
  }

  clear() {
    while (this.group.children.length > 1) {
      const c = this.group.children[1];
      this.group.remove(c);
      if (c.geometry) c.geometry.dispose();
    }
    this.mats.length = 0;
    this.group.visible = false;
  }

  show(frets, fingers, barreFret = 0) {
    this.clear();
    if (!frets || frets.length !== 6) return;
    this.group.visible = true;
    const fingerGeo = new THREE.CapsuleGeometry(0.0085, 0.026, 4, 12);
    const openGeo = new THREE.TorusGeometry(0.0095, 0.0022, 8, 20);
    for (let s = 0; s < 6; s++) {
      const fret = frets[s];
      const finger = (fingers && fingers[s]) || 0;
      const p = fretboardPoint(s, Math.max(0, fret));
      if (fret > 0) {
        const mat = ghostMat(FINGER_HEX[finger] || FINGER_HEX[1], 0.5);
        this.mats.push(mat);
        const cap = new THREE.Mesh(fingerGeo, mat);
        cap.position.set(p.x, p.y, p.z + 0.020);
        cap.rotation.x = 0.5;
        cap.renderOrder = 24;
        this.group.add(cap);
      } else if (fret === 0) {
        const mat = ghostMat(0x22D3EE, 0.55);
        this.mats.push(mat);
        const ring = new THREE.Mesh(openGeo, mat);
        ring.position.set(p.x, p.y, p.z + 0.014);
        ring.renderOrder = 24;
        this.group.add(ring);
      } else {
        // Muted string: small slate cross.
        const mat = ghostMat(0x64748B, 0.7);
        this.mats.push(mat);
        const g = new THREE.Group();
        const barGeo = new THREE.BoxGeometry(0.016, 0.0035, 0.0035);
        const b1 = new THREE.Mesh(barGeo, mat);
        const b2 = new THREE.Mesh(barGeo, mat);
        b1.rotation.z = 0.7; b2.rotation.z = -0.7;
        g.add(b1, b2);
        const base = fretboardPoint(s, 1);
        g.position.set(base.x, base.y, base.z + 0.014);
        g.renderOrder = 24;
        this.group.add(g);
      }
    }
    if (barreFret && barreFret > 0) {
      const mat = ghostMat(0x3B82F6, 0.42);
      this.mats.push(mat);
      const p0 = fretboardPoint(0, barreFret);
      const p5 = fretboardPoint(5, barreFret);
      const width = Math.abs(p5.x - p0.x) + 0.012;
      const bar = new THREE.Mesh(new THREE.CapsuleGeometry(0.0075, width, 4, 12), mat);
      bar.position.set((p0.x + p5.x) / 2, p0.y, p0.z + 0.020);
      bar.rotation.z = Math.PI / 2;
      bar.rotation.x = 0.5;
      bar.renderOrder = 24;
      this.group.add(bar);
    }
  }

  update(dt) {
    if (!this.group.visible) return;
    this.t += dt;
    const pulse = 0.72 + Math.sin(this.t * 4.2) * 0.28;
    this.mats.forEach((m) => { m.opacity = 0.5 * pulse + 0.12; });
    if (this.ringMat) this.ringMat.opacity = 0.35 + 0.35 * pulse;
    if (this.ring) {
      const s = 1 + Math.sin(this.t * 4.2) * 0.06;
      this.ring.scale.set(s, s, s);
    }
  }
}
