// Glowing glass fret capsules + numeric labels, open/muted beacons at the nut,
// barre span bar, and highlight modes (finger / note name / interval).
import * as THREE from 'three';
import { fretboardPoint } from './guitarModel.js';
import { glassCapsuleMaterial, textSprite, FINGER_COLORS } from './materials.js';

const NOTE_COLORS = ['#F87171', '#FB923C', '#FACC15', '#4ADE80', '#2DD4BF', '#38BDF8',
  '#818CF8', '#C084FC', '#F472B6', '#FCA5A5', '#FCD34D', '#6EE7B7'];

export class FretMarkers {
  constructor() {
    this.group = new THREE.Group();
    this.group.name = 'fret_markers';
    this.items = [];
    this.mode = 'finger'; // finger | note | interval
    this.beacons = [];
  }

  clear() {
    this.items.forEach((m) => {
      this.group.remove(m.root);
      m.root.traverse((o) => {
        if (o.isMesh) { o.geometry.dispose(); o.material.dispose(); }
        if (o.isSprite) { o.material.map.dispose(); o.material.dispose(); }
      });
    });
    this.items = [];
    this.beacons.forEach((b) => this.group.remove(b));
    this.beacons = [];
  }

  showChord(frets, fingers, notes, opts = {}) {
    this.clear();
    const { barreFret = 0, highlightMode = this.mode } = opts;
    this.mode = highlightMode;
    const barreStrings = barreFret ? frets.map((f, s) => (f === barreFret ? s : -1)).filter((s) => s >= 0) : [];

    frets.forEach((fret, s) => {
      if (fret === 0) {
        this._beacon(s, 'O', FINGER_COLORS.O);
        return;
      }
      if (fret < 0) {
        this._beacon(s, 'X', FINGER_COLORS.X);
        return;
      }
      const finger = fingers && fingers[s] ? fingers[s] : 1;
      const isBarrePart = barreFret && fret === barreFret && barreStrings.includes(s);
      const pos = fretboardPoint(s, fret);
      const root = new THREE.Group();
      const lift = isBarrePart ? 0.020 : 0.016;
      root.position.set(pos.x, pos.y, pos.z + lift);

      let colorHex;
      let label;
      if (this.mode === 'note') {
        const n = (notes && notes[s]) || '';
        const pcIdx = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B']
          .indexOf(n.replace('b', '#'));
        colorHex = new THREE.Color(NOTE_COLORS[Math.max(0, pcIdx)] || NOTE_COLORS[0]);
        label = n || String(finger);
      } else if (this.mode === 'interval') {
        const deg = opts.degrees && opts.degrees[s];
        const palette = { '1': '#F5A623', '3': '#2DD4BF', 'b3': '#2DD4BF', '5': '#818CF8',
          'b7': '#F472B6', '7': '#C084FC', '9': '#4ADE80', '4': '#38BDF8', '2': '#4ADE80', 'b5': '#F87171' };
        colorHex = new THREE.Color(palette[deg] || '#F5A623');
        label = deg || String(finger);
      } else {
        colorHex = FINGER_COLORS[finger] || FINGER_COLORS[1];
        label = String(finger);
      }

      const mat = glassCapsuleMaterial(finger);
      mat.color.copy(colorHex); mat.emissive.copy(colorHex.clone().multiplyScalar(0.55));
      const cap = new THREE.Mesh(new THREE.CapsuleGeometry(0.0068, 0.011, 6, 18), mat);
      cap.rotation.x = Math.PI / 2; // lie across the string
      if (isBarrePart) cap.scale.set(1.25, 1.25, 1);
      cap.castShadow = false;
      root.add(cap);

      const ring = new THREE.Mesh(
        new THREE.RingGeometry(0.0095, 0.0115, 28),
        new THREE.MeshBasicMaterial({ color: colorHex, transparent: true, opacity: 0.85, side: THREE.DoubleSide, depthWrite: false })
      );
      ring.position.z = -0.010;
      root.add(ring);

      const sp = textSprite(label, { color: '#FFFFFF' });
      sp.position.z = 0.014;
      root.add(sp);

      // Soft glow disc under the capsule.
      const glow = new THREE.Mesh(
        new THREE.CircleGeometry(0.013, 24),
        new THREE.MeshBasicMaterial({ color: colorHex, transparent: true, opacity: 0.16, depthWrite: false })
      );
      glow.position.z = -0.012;
      root.add(glow);

      root.userData = { stringIndex: s, fret, finger };
      this.group.add(root);
      this.items.push({ root, cap, ring, glow, baseLift: lift, stringIndex: s, fret, finger, phase: Math.random() * 6.28 });
    });

    if (barreFret && barreStrings.length >= 2) {
      const a = fretboardPoint(barreStrings[0], barreFret);
      const b = fretboardPoint(barreStrings[barreStrings.length - 1], barreFret);
      const mid = a.clone().add(b).multiplyScalar(0.5);
      const len = a.distanceTo(b) + 0.012;
      const bar = new THREE.Mesh(
        new THREE.CapsuleGeometry(0.0042, len, 4, 12),
        glassCapsuleMaterial(1)
      );
      bar.position.set(mid.x, mid.y, mid.z + 0.012);
      bar.rotation.z = Math.PI / 2;
      this.group.add(bar);
      this.items.push({ root: bar, cap: bar, baseLift: 0.012, stringIndex: -1, fret: barreFret, finger: 1, phase: 0 });
    }
  }

  _beacon(stringIdx, label, color) {
    const base = fretboardPoint(stringIdx, 0);
    const root = new THREE.Group();
    root.position.set(base.x, base.y + 0.045, base.z + 0.030);
    if (label === 'O') {
      const ring = new THREE.Mesh(
        new THREE.RingGeometry(0.0062, 0.0082, 26),
        new THREE.MeshBasicMaterial({ color, transparent: true, opacity: 0.95, side: THREE.DoubleSide, depthWrite: false })
      );
      root.add(ring);
    } else {
      const mk = (rot) => {
        const m = new THREE.Mesh(new THREE.BoxGeometry(0.011, 0.0018, 0.0018),
          new THREE.MeshBasicMaterial({ color, transparent: true, opacity: 0.9, depthWrite: false }));
        m.rotation.z = rot;
        return m;
      };
      root.add(mk(Math.PI / 4), mk(-Math.PI / 4));
    }
    const sp = textSprite(label, { color: label === 'O' ? '#67E8F9' : '#94A3B8' });
    sp.position.set(0.013, 0.004, 0.002);
    root.add(sp);
    this.group.add(root);
    this.beacons.push(root);
  }

  flashString(stringIdx) {
    this.items.forEach((m) => {
      if (m.stringIndex === stringIdx) m.flash = 1;
    });
  }

  update(time) {
    for (const m of this.items) {
      const pulse = 1 + 0.07 * Math.sin(time * 2.4 + m.phase);
      if (m.cap) m.cap.scale.setScalar(pulse * (m.flash ? 1 + 0.45 * m.flash : 1));
      if (m.flash && m.flash > 0.01) m.flash *= 0.88;
    }
  }
}
