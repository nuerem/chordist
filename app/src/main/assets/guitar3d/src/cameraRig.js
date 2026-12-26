// Camera POV system: Player / Front / Macro-Nut / free Orbit with eased
// transitions, inertia orbit, pinch zoom (OrbitControls) and double-tap reset.
import * as THREE from 'three';
import { OrbitControls } from '../vendor/OrbitControls.js';
import { easeInOutCubic, clamp01 } from './scene.js';

const VIEWS = {
  player:   { pos: new THREE.Vector3(0.30, 1.38, 0.58), target: new THREE.Vector3(-0.02, 0.80, 0.04), fov: 44 },
  front:    { pos: new THREE.Vector3(0.0, 0.72, 1.55),  target: new THREE.Vector3(0, 0.74, 0.02),      fov: 40 },
  macroNut: { pos: new THREE.Vector3(0.16, 1.02, 0.30), target: new THREE.Vector3(-0.01, 0.93, 0.06),  fov: 38 },
  orbit:    { pos: new THREE.Vector3(0.85, 1.05, 1.15), target: new THREE.Vector3(0, 0.72, 0.03),      fov: 42 },
};

export class CameraRig {
  constructor(camera, canvas) {
    this.camera = camera;
    this.canvas = canvas;
    this.current = 'player';
    this.tween = null;
    this.mirror = false;
    this.controls = new OrbitControls(camera, canvas);
    this.controls.enableDamping = true;
    this.controls.dampingFactor = 0.08;
    this.controls.enabled = false;
    this.controls.minDistance = 0.18;
    this.controls.maxDistance = 3.2;
    this.controls.target.copy(VIEWS.player.target);
    this._lastTap = 0;
    canvas.addEventListener('pointerdown', (e) => this._onTap(e));
  }

  _onTap(e) {
    const now = performance.now();
    if (now - this._lastTap < 320) {
      this.goTo(this.current === 'orbit' ? 'orbit' : this.current, true);
    }
    this._lastTap = now;
  }

  setMirror(mirror) {
    this.mirror = mirror;
    this.goTo(this.current, true);
  }

  goTo(name, snap = false) {
    const v = VIEWS[name] || VIEWS.player;
    this.current = name;
    const pos = v.pos.clone();
    const tgt = v.target.clone();
    if (this.mirror) { pos.x *= -1; tgt.x *= -1; }
    this.controls.enabled = name === 'orbit';
    this.controls.target.copy(tgt);
    if (snap) {
      this.camera.position.copy(pos);
      this.camera.fov = v.fov;
      this.camera.lookAt(tgt);
      this.camera.updateProjectionMatrix();
      this.tween = null;
      this.controls.update();
      return;
    }
    this.tween = {
      t: 0,
      fromPos: this.camera.position.clone(), toPos: pos,
      fromTgt: this.controls.enabled ? this.controls.target.clone() : this.captureTarget(), toTgt: tgt,
      fromFov: this.camera.fov, toFov: v.fov,
    };
  }

  // Capture look target when controls disabled by unprojecting view dir.
  captureTarget() {
    const dir = new THREE.Vector3();
    this.camera.getWorldDirection(dir);
    return this.camera.position.clone().add(dir.multiplyScalar(0.85));
  }

  update(dt) {
    if (this.tween) {
      const tw = this.tween;
      tw.t = clamp01(tw.t + dt / 0.85);
      const e = easeInOutCubic(tw.t);
      this.camera.position.lerpVectors(tw.fromPos, tw.toPos, e);
      const tgt = tw.fromTgt.clone().lerp(tw.toTgt, e);
      this.camera.lookAt(tgt);
      this.camera.fov = tw.fromFov + (tw.toFov - tw.fromFov) * e;
      this.camera.updateProjectionMatrix();
      if (tw.t >= 1) {
        this.tween = null;
        this.controls.target.copy(tw.toTgt);
        this.controls.update();
      }
      return;
    }
    if (this.controls.enabled) this.controls.update();
  }
}
