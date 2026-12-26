// Articulated left-hand rig: loads hand_rig.glb (named joint nodes) and poses
// every finger with eased FK toward its string/fret target for any chord.
import * as THREE from 'three';
import { GLTFLoader } from '../vendor/GLTFLoader.js';
import { fretboardPoint } from './guitarModel.js';

const FINGERS = ['thumb', 'index', 'middle', 'ring', 'pinky'];
const JOINTS = ['mcp', 'pip', 'dip'];
const SEG_LEN = { thumb: [0.038, 0.030, 0.024], index: [0.040, 0.026, 0.020],
  middle: [0.045, 0.030, 0.022], ring: [0.042, 0.028, 0.021], pinky: [0.032, 0.022, 0.017] };

export class HandRig {
  constructor(mats) {
    this.mats = mats;
    this.root = new THREE.Group();
    this.root.name = 'hand_root';
    this.joints = {};       // finger -> {root, mcp, pip, dip}
    this.currentTargets = {}; // finger -> {pos, curl...}
    this.poseFrom = null; this.poseTo = null; this.poseT = 1; this.poseDur = 0.55;
    this.mode = 'ghost';    // full | ghost | markers
    this.ready = false;
  }

  async load() {
    const loader = new GLTFLoader();
    try {
      const gltf = await loader.loadAsync('../models/hand_rig.glb');
      this.root.add(gltf.scene);
      this._index(gltf.scene);
      this.ready = true;
    } catch (err) {
      console.warn('[FretFlow] hand_rig.glb failed, ghost capsules fallback', err);
      this._buildFallback();
      this.ready = true;
    }
    this.setMode(this.mode);
  }

  _index(scene) {
    scene.traverse((o) => {
      if (o.isMesh) {
        o.material = this.mats.skinGhost;
        o.castShadow = false;
      }
      for (const f of FINGERS) {
        if (o.name === f + '_root') {
          this.joints[f] = this.joints[f] || {};
          this.joints[f].root = o;
        }
        for (const j of JOINTS) {
          if (o.name === `${f}_${j}`) {
            this.joints[f] = this.joints[f] || {};
            this.joints[f][j === 'mcp' ? 'mcp' : j === 'pip' ? 'pip' : 'dip'] = o;
          }
        }
      }
    });
  }

  _buildFallback() {
    const palm = new THREE.Mesh(new THREE.BoxGeometry(0.075, 0.09, 0.028), this.mats.skinGhost);
    palm.name = 'palm_fallback';
    this.root.add(palm);
    FINGERS.forEach((f, i) => {
      const bx = -0.032 + i * 0.016;
      const root = new THREE.Group(); root.name = f + '_root';
      root.position.set(bx, 0.045, 0);
      let parent = root;
      JOINTS.forEach((j, k) => {
        const len = SEG_LEN[f][k];
        const grp = new THREE.Group(); grp.name = `${f}_${j}`;
        grp.position.set(0, k === 0 ? 0 : SEG_LEN[f][k - 1], 0);
        const seg = new THREE.Mesh(new THREE.CylinderGeometry(0.008, 0.007, len, 10), this.mats.skinGhost);
        seg.position.y = len / 2;
        grp.add(seg);
        parent.add(grp);
        parent = grp;
      });
      this.joints[f] = { root, mcp: root.children[0], pip: root.children[0].children[0], dip: root.children[0].children[0].children[0] };
      this.root.add(root);
    });
  }

  setMode(mode) {
    this.mode = mode;
    const visible = mode !== 'markers';
    this.root.visible = visible;
    this.root.traverse((o) => {
      if (o.isMesh) {
        o.material = mode === 'full' ? this.mats.skin : this.mats.skinGhost;
        o.castShadow = mode === 'full';
      }
    });
  }

  // Pose from a chord voicing: frets[i]/fingers[i] arrays low-E..high-e.
  poseForChord(frets, fingers, barreFret = 0) {
    const targets = {};
    const byFinger = { 1: [], 2: [], 3: [], 4: [], T: [] };
    frets.forEach((f, s) => {
      if (f > 0) {
        const fg = fingers && fingers[s] ? fingers[s] : 0;
        const fname = fg === 1 ? 'index' : fg === 2 ? 'middle' : fg === 3 ? 'ring' : fg === 4 ? 'pinky' : 'index';
        byFinger[fname === 'index' ? 1 : fname === 'middle' ? 2 : fname === 'ring' ? 3 : 4].push({ s, f });
      }
    });
    const barreStrings = barreFret ? frets.map((f, s) => (f === barreFret ? s : -1)).filter((s) => s >= 0) : [];

    for (const fname of FINGERS) {
      const key = fname === 'thumb' ? 'T' : fname === 'index' ? 1 : fname === 'middle' ? 2 : fname === 'ring' ? 3 : 4;
      const hits = byFinger[key] || [];
      if (fname === 'index' && barreStrings.length >= 3) {
        const midS = barreStrings[Math.floor(barreStrings.length / 2)];
        targets[fname] = { point: fretboardPoint(midS, barreFret), flat: true, spread: [barreStrings[0], barreStrings[barreStrings.length - 1]] };
        continue;
      }
      if (hits.length) {
        const h = hits[0];
        targets[fname] = { point: fretboardPoint(h.s, h.f), flat: false };
      } else if (fname === 'thumb') {
        // Thumb anchors behind the neck opposite the middle finger.
        const ref = targets.middle || { point: fretboardPoint(2, 2) };
        targets[fname] = { point: ref.point.clone().add(new THREE.Vector3(-0.004, 0.018, -0.052)), flat: false, thumb: true };
      } else {
        // Hover pose: finger curled above its home string region.
        const homeS = { index: 4, middle: 3, ring: 2, pinky: 1 }[fname];
        const p = fretboardPoint(homeS, 3);
        targets[fname] = { point: p.add(new THREE.Vector3(0, 0.02, 0.045)), flat: false, hover: true };
      }
    }
    this._animateTo(targets);
  }

  _capturePose() {
    const snap = {};
    for (const f of FINGERS) {
      const j = this.joints[f];
      if (!j || !j.root) continue;
      snap[f] = {
        rootPos: j.root.position.clone(), rootQuat: j.root.quaternion.clone(),
        mcp: j.mcp ? j.mcp.rotation.x : 0, pip: j.pip ? j.pip.rotation.x : 0, dip: j.dip ? j.dip.rotation.x : 0,
      };
    }
    return snap;
  }

  _animateTo(targets) {
    this.poseFrom = this._capturePose();
    // Compute desired joint angles: aim root at target, curl by reach deficit.
    const desired = {};
    for (const f of FINGERS) {
      const t = targets[f];
      const j = this.joints[f];
      if (!t || !j || !j.root) continue;
      const reach = SEG_LEN[f].reduce((a, b) => a + b, 0) * (f === 'thumb' ? 0.8 : 0.92);
      const rootPos = this._knucklePosition(f, t);
      const toTarget = t.point.clone().sub(rootPos);
      const dist = toTarget.length();
      const straightness = Math.max(0.15, Math.min(1, dist / reach));
      let mcp, pip, dip;
      if (t.flat) { mcp = 1.25; pip = 0.12; dip = 0.1; }
      else if (t.thumb) { mcp = 0.55; pip = 0.5; dip = 0.35; }
      else if (t.hover) { mcp = 0.95; pip = 0.8; dip = 0.55; }
      else {
        const curl = (1 - straightness) * 1.5;
        mcp = 0.55 + curl * 0.4; pip = 0.5 + curl * 0.7; dip = 0.4 + curl * 0.5;
      }
      // Root yaw: swing the finger across the fretboard toward its string.
      const yaw = Math.atan2(toTarget.x, Math.max(Math.abs(toTarget.y), 0.001)) * 0.45;
      const pitch = Math.atan2(toTarget.z, Math.max(Math.abs(toTarget.y), 0.001));
      desired[f] = { rootPos, yaw, pitch: t.flat ? 0 : pitch * 0.35, mcp, pip, dip, flat: !!t.flat };
    }
    this.poseTo = desired;
    this.poseT = 0;
    this.currentTargets = targets;
  }

  _knucklePosition(finger, target) {
    // Knuckles sit behind/above the neck; palm hovers behind fretboard plane.
    const anchorFretY = target.point.y;
    const offsets = {
      thumb: new THREE.Vector3(-0.030, 0.010, -0.058),
      index: new THREE.Vector3(-0.006, 0.055, -0.046),
      middle: new THREE.Vector3(-0.002, 0.062, -0.048),
      ring: new THREE.Vector3(0.002, 0.060, -0.048),
      pinky: new THREE.Vector3(0.006, 0.050, -0.044),
    };
    const off = offsets[finger].clone();
    if (target.flat) off.y = 0.012; // flattened barre index reaches across from the side
    return new THREE.Vector3(target.point.x * 0.35 + off.x, anchorFretY + off.y, 0.012 + off.z);
  }

  update(dt) {
    if (!this.poseTo || this.poseT >= 1) return;
    this.poseT = Math.min(1, this.poseT + dt / this.poseDur);
    const t = this.poseT < 0.5 ? 2 * this.poseT * this.poseT : 1 - Math.pow(-2 * this.poseT + 2, 2) / 2;
    for (const f of FINGERS) {
      const from = this.poseFrom && this.poseFrom[f];
      const to = this.poseTo[f];
      const j = this.joints[f];
      if (!to || !j || !j.root) continue;
      if (from) j.root.position.lerpVectors(from.rootPos, to.rootPos, t);
      else j.root.position.copy(to.rootPos);
      j.root.rotation.set(to.pitch * t, 0, -to.yaw * t);
      if (to.flat) j.root.rotation.z = THREE.MathUtils.lerp(j.root.rotation.z, -1.25, t);
      const fm = from ? from.mcp : 0, fp = from ? from.pip : 0, fd = from ? from.dip : 0;
      if (j.mcp) j.mcp.rotation.x = THREE.MathUtils.lerp(fm, to.mcp, t);
      if (j.pip) j.pip.rotation.x = THREE.MathUtils.lerp(fp, to.pip, t);
      if (j.dip) j.dip.rotation.x = THREE.MathUtils.lerp(fd, to.dip, t);
    }
  }
}
