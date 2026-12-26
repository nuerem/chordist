// Animated strum-direction ribbon sweeping across the soundhole on each beat.
import * as THREE from 'three';
import { GUITAR } from './guitarModel.js';

export class StrumRibbon {
  constructor() {
    this.group = new THREE.Group();
    this.group.name = 'strum_ribbon';
    this.t = 1; // animation progress 0..1 (1 = idle hidden)
    this.direction = 'down';

    const z = GUITAR.bodyDepth / 2 + 0.010;
    const cx = GUITAR.soundhole.x, cy = GUITAR.soundhole.y;
    // Curved ribbon path (down: top->bottom wave; up: reverse).
    this.curve = new THREE.QuadraticBezierCurve3(
      new THREE.Vector3(cx - 0.055, cy + 0.055, z),
      new THREE.Vector3(cx + 0.030, cy, z),
      new THREE.Vector3(cx - 0.055, cy - 0.055, z)
    );
    const pts = this.curve.getPoints(40);
    const geo = new THREE.BufferGeometry().setFromPoints(pts);
    this.line = new THREE.Line(geo, new THREE.LineBasicMaterial({
      color: 0xf5a623, transparent: true, opacity: 0.0 }));
    this.group.add(this.line);

    // Arrow head: cone + shaft riding the curve.
    this.arrow = new THREE.Group();
    const cone = new THREE.Mesh(
      new THREE.ConeGeometry(0.008, 0.020, 14),
      new THREE.MeshBasicMaterial({ color: 0xf5a623, transparent: true, opacity: 0.95 })
    );
    cone.name = 'arrow_head';
    const shaft = new THREE.Mesh(
      new THREE.CylinderGeometry(0.0028, 0.0028, 0.034, 10),
      new THREE.MeshBasicMaterial({ color: 0xffd28a, transparent: true, opacity: 0.9 })
    );
    shaft.name = 'arrow_shaft';
    this.arrow.add(cone, shaft);
    this.arrow.visible = false;
    this.group.add(this.arrow);
    this.pulse = 0;
  }

  sweep(direction = 'down') {
    this.direction = direction;
    this.t = 0;
    this.arrow.visible = true;
    this.pulse = 1;
  }

  update(dt) {
    const dur = 0.55;
    if (this.t < 1) {
      this.t = Math.min(1, this.t + dt / dur);
      const raw = this.direction === 'down' ? this.t : 1 - this.t;
      const pos = this.curve.getPoint(raw);
      const tan = this.curve.getTangent(raw);
      if (this.direction === 'up') tan.multiplyScalar(-1);
      this.arrow.position.copy(pos).add(new THREE.Vector3(0, 0, 0.012));
      const look = pos.clone().add(tan);
      this.arrow.lookAt(look.x, look.y, look.z + 0.012);
      this.arrow.rotateX(Math.PI / 2);
      const fade = Math.sin(Math.PI * Math.min(1, this.t * 1.15));
      this.arrow.traverse((o) => { if (o.isMesh) o.material.opacity = 0.95 * fade; });
      this.line.material.opacity = 0.55 * fade;
      if (this.t >= 1) this.arrow.visible = false;
    }
    if (this.pulse > 0.01) {
      this.pulse *= Math.exp(-dt * 3.2);
      const s = 1 + this.pulse * 0.35;
      this.arrow.scale.setScalar(s);
    }
  }
}
