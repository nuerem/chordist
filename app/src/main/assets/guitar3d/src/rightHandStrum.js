// Articulated right-hand strumming rig (v2.0).
// A stylised picking hand floats over the soundhole: forearm, wrist, palm
// plate and a tortoiseshell pick. Gestures (down/up strums, palm mute,
// brush, arpeggio hops) are tweened with an internal easing queue and report
// each crossed string through the onString callback so Kotlin can trigger
// the matching Karplus-Strong voices at the exact visual moment.
import * as THREE from 'three';
import { GUITAR } from './guitarModel.js';

const HOME = new THREE.Vector3(0.055, 0.72, 0.115);
const easeInOut = (t) => (t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2);

export class RightHandStrum {
  constructor(mats) {
    this.onString = null; // (stringIndex, velocity) => void
    this.group = new THREE.Group();
    this.group.name = 'right_hand';
    this.queue = [];
    this.active = null;
    this.t = 0;

    const skin = mats && mats.skin ? mats.skin.clone() : new THREE.MeshStandardMaterial({ color: 0xdca97e, roughness: 0.62 });
    skin.color = new THREE.Color(0xdca97e);
    const pickMat = new THREE.MeshPhysicalMaterial({
      color: 0xB5762E, roughness: 0.32, metalness: 0.05, clearcoat: 0.8,
      transparent: true, opacity: 0.94, envMapIntensity: 1.1,
    });

    // Forearm: a tapered capsule arriving from the lower-right edge.
    const forearm = new THREE.Mesh(new THREE.CapsuleGeometry(0.034, 0.30, 6, 14), skin);
    forearm.position.set(0.16, -0.13, -0.02);
    forearm.rotation.z = 0.9;
    this.group.add(forearm);

    // Wrist + palm plate (rotates for palm-mute).
    this.palm = new THREE.Group();
    const palmMesh = new THREE.Mesh(new THREE.SphereGeometry(0.052, 20, 14), skin);
    palmMesh.scale.set(1.25, 0.72, 0.62);
    this.palm.add(palmMesh);
    // Four relaxed finger capsules curled behind the pick.
    for (let i = 0; i < 4; i++) {
      const f = new THREE.Mesh(new THREE.CapsuleGeometry(0.0105, 0.045, 4, 10), skin);
      f.position.set(-0.030 + i * 0.019, 0.026, 0.020);
      f.rotation.x = 1.05;
      f.rotation.z = 0.18 - i * 0.05;
      this.palm.add(f);
    }
    const thumb = new THREE.Mesh(new THREE.CapsuleGeometry(0.012, 0.04, 4, 10), skin);
    thumb.position.set(-0.052, -0.004, 0.026);
    thumb.rotation.z = 0.9;
    thumb.rotation.x = 0.5;
    this.palm.add(thumb);

    // The pick: extruded teardrop held between thumb and index.
    const shape = new THREE.Shape();
    shape.moveTo(0, 0.030);
    shape.bezierCurveTo(0.020, 0.012, 0.016, -0.018, 0, -0.034);
    shape.bezierCurveTo(-0.016, -0.018, -0.020, 0.012, 0, 0.030);
    const pickGeo = new THREE.ExtrudeGeometry(shape, { depth: 0.0018, bevelEnabled: true, bevelThickness: 0.0006, bevelSize: 0.0006, bevelSegments: 2 });
    this.pick = new THREE.Mesh(pickGeo, pickMat);
    this.pick.position.set(-0.038, -0.030, 0.030);
    this.pick.rotation.z = 0.5;
    this.palm.add(this.pick);

    this.group.add(this.palm);
    this.group.position.copy(HOME);
    this.group.rotation.z = -0.35;
    this.homePos = HOME.clone();
    this.homeRotZ = this.group.rotation.z;
  }

  _enqueue(gesture) {
    this.queue.push(gesture);
    if (this.queue.length > 8) this.queue.shift();
  }

  // gesture: { type:'down'|'up'|'mute'|'brush'|'arpeggio'|'palmMute', velocity, duration }
  perform(type, velocity = 1, duration = 0.34) {
    this._enqueue({ type, velocity: Math.max(0.15, Math.min(1.4, velocity || 1)), duration: Math.max(0.12, duration || 0.34), t: 0, fired: new Set() });
  }

  _stringY(stringIndex) {
    const t = stringIndex / 5;
    return 0.575 + t * 0.085; // sweeps from low-E side down to high-E side in body space
  }

  _poseFor(g, phase) {
    const e = easeInOut(phase);
    const v = g.velocity;
    switch (g.type) {
      case 'down':
        this.group.position.y = THREE.MathUtils.lerp(0.775, 0.585, e);
        this.group.position.x = 0.045 + Math.sin(e * Math.PI) * 0.012 * v;
        this.group.rotation.z = this.homeRotZ - 0.22 * Math.sin(e * Math.PI);
        this.palm.rotation.x = -0.5 * e + 0.25;
        break;
      case 'up':
        this.group.position.y = THREE.MathUtils.lerp(0.585, 0.775, e);
        this.group.position.x = 0.045 + Math.sin(e * Math.PI) * 0.010 * v;
        this.group.rotation.z = this.homeRotZ + 0.18 * Math.sin(e * Math.PI);
        this.palm.rotation.x = 0.3 - 0.55 * e;
        break;
      case 'brush':
        this.group.position.y = THREE.MathUtils.lerp(0.70, 0.66, e) + Math.sin(phase * Math.PI * 2) * 0.006;
        this.palm.rotation.x = -0.2 - 0.25 * Math.sin(phase * Math.PI);
        break;
      case 'palmMute':
      case 'mute':
        this.group.position.y = 0.635;
        this.group.position.z = 0.098 - 0.02 * Math.sin(phase * Math.PI);
        this.palm.rotation.x = -0.15 - 0.75 * Math.sin(phase * Math.PI);
        break;
      case 'arpeggio':
        this.group.position.y = 0.615 + (1 - e) * 0.085;
        this.palm.rotation.x = -0.35 - 0.3 * Math.sin(phase * Math.PI * 3);
        break;
      default:
        break;
    }
  }

  _maybeFire(g, phase) {
    if (!this.onString) return;
    if (g.type === 'down' || g.type === 'brush') {
      for (let s = 0; s < 6; s++) {
        const cross = s / 5;
        if (phase >= cross && !g.fired.has('d' + s)) { g.fired.add('d' + s); this.onString(s, g.velocity); }
      }
    } else if (g.type === 'up') {
      for (let s = 5; s >= 0; s--) {
        const cross = (5 - s) / 5;
        if (phase >= cross && !g.fired.has('u' + s)) { g.fired.add('u' + s); this.onString(s, g.velocity * 0.82); }
      }
    } else if (g.type === 'arpeggio') {
      const idx = Math.min(5, Math.floor(phase * 6));
      if (!g.fired.has('a' + idx)) { g.fired.add('a' + idx); this.onString(idx, g.velocity * 0.9); }
    } else if (g.type === 'palmMute' || g.type === 'mute') {
      if (phase >= 0.45 && !g.fired.has('m')) { g.fired.add('m'); for (let s = 0; s < 6; s++) this.onString(s, g.velocity * 0.5); }
    }
  }

  update(dt) {
    if (!this.active && this.queue.length) {
      this.active = this.queue.shift();
      this.active.t = 0;
    }
    if (this.active) {
      const g = this.active;
      g.t += dt;
      const phase = Math.min(1, g.t / g.duration);
      this._poseFor(g, phase);
      this._maybeFire(g, phase);
      if (phase >= 1) {
        this.active = null;
        this.group.position.copy(this.homePos);
        this.group.rotation.z = this.homeRotZ;
        this.palm.rotation.set(0, 0, 0);
      }
    } else {
      // Idle breathing so the hand always feels alive.
      this.t += dt;
      this.group.position.y = this.homePos.y + Math.sin(this.t * 1.6) * 0.0035;
      this.group.position.x = this.homePos.x + Math.sin(this.t * 0.9) * 0.002;
    }
  }

  // Soundhole anchor constants for other modules.
  anchorY() { return GUITAR.soundhole.y; }
}
