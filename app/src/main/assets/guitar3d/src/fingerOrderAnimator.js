// Step-by-Step finger placement animator (v2.0).
// When a new chord arrives during Freeze mode, fingers are placed one at a
// time in playing order (index -> middle -> ring -> pinky -> thumb) with a
// 120 ms beat between placements, so beginners can mirror each move. Ghost
// capsules drop in, then the real hand rig poses to the final shape.
import * as THREE from 'three';
import { fretboardPoint } from './guitarModel.js';
import { FINGER_COLORS } from './materials.js';

const STEP_SECONDS = 0.12;

export class FingerOrderAnimator {
  constructor(hand) {
    this.hand = hand;
    this.group = new THREE.Group();
    this.group.name = 'finger_order_ghosts';
    this.steps = []; // [{stringIndex, finger, point, mesh, placedAt}]
    this.timer = 0;
    this.nextIndex = 0;
    this.onStep = null; // (stringIndex, finger) => void (haptics/audio tick)
    this.onDone = null;
    this.active = false;
    this.finalPose = null;
  }

  cancel() {
    this.steps.forEach((s) => {
      if (s.mesh) { this.group.remove(s.mesh); s.mesh.geometry.dispose(); s.mesh.material.dispose(); }
    });
    this.steps = [];
    this.active = false;
    this.finalPose = null;
  }

  // frets/fingers: 6-arrays low-E..high-e. Barre handled by hand rig pose.
  animateTo(frets, fingers, barreFret = 0, speedScale = 1) {
    this.cancel();
    if (!frets || frets.length !== 6) return;
    const order = [];
    for (let s = 0; s < 6; s++) {
      const f = frets[s];
      const finger = fingers && fingers[s] ? fingers[s] : 0;
      if (f > 0) order.push({ stringIndex: s, finger: Math.max(1, finger), fret: f });
    }
    order.sort((a, b) => (a.finger - b.finger) || (a.stringIndex - b.stringIndex));
    order.forEach((o) => {
      const p = fretboardPoint(o.stringIndex, o.fret);
      const color = FINGER_COLORS[o.finger] || FINGER_COLORS[1];
      const mat = new THREE.MeshPhysicalMaterial({
        color, transparent: true, opacity: 0.0, roughness: 0.12,
        emissive: color.clone().multiplyScalar(0.6), emissiveIntensity: 0.9,
        depthWrite: false, envMapIntensity: 1.4,
      });
      const mesh = new THREE.Mesh(new THREE.CapsuleGeometry(0.0095, 0.030, 4, 12), mat);
      mesh.position.set(p.x, p.y + 0.05, p.z + 0.035);
      mesh.rotation.x = 0.45;
      mesh.renderOrder = 26;
      mesh.visible = false;
      this.group.add(mesh);
      this.steps.push({ ...o, point: p, mesh, delay: 0 });
    });
    this.finalPose = { frets: frets.slice(), fingers: (fingers || []).slice(), barreFret };
    this.timer = 0;
    this.nextIndex = 0;
    this.stepSeconds = STEP_SECONDS / Math.max(0.25, Math.min(2.0, speedScale || 1));
    this.active = true;
    if (!this.steps.length) this._finish();
  }

  _finish() {
    const pose = this.finalPose;
    this.cancel();
    if (pose && this.hand && typeof this.hand.poseForChord === 'function') {
      this.hand.poseForChord(pose.frets, pose.fingers, pose.barreFret || 0);
    }
    if (this.onDone) { const cb = this.onDone; cb(); }
  }

  update(dt) {
    if (!this.active) return;
    this.timer += dt;
    // Fade the current-step ghost in while it "lands" between beats.
    this.steps.forEach((s, i) => {
      if (!s.mesh || !s.mesh.visible) return;
      const startAt = i * this.stepSeconds;
      const local = Math.min(1, Math.max(0, (this.timer - startAt) / (this.stepSeconds * 0.9)));
      s.mesh.material.opacity = 0.75 * local;
      s.mesh.position.y = s.point.y + 0.05 * (1 - local);
      s.mesh.position.z = s.point.z + 0.035 - 0.013 * local;
    });
    while (this.nextIndex < this.steps.length && this.timer >= this.nextIndex * this.stepSeconds) {
      const s = this.steps[this.nextIndex];
      if (s.mesh) s.mesh.visible = true;
      if (this.onStep) this.onStep(s.stringIndex, s.finger);
      this.nextIndex++;
    }
    if (this.nextIndex >= this.steps.length && this.timer >= this.steps.length * this.stepSeconds + 0.08) {
      this._finish();
    }
  }
}
