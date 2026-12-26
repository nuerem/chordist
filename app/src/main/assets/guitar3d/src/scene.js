// Renderer, studio lighting rig, ground shadow catcher and resize handling.
import * as THREE from 'three';

export function createScene(canvas) {
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: false, powerPreference: 'high-performance' });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.12;
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.type = THREE.PCFSoftShadowMap;

  const scene = new THREE.Scene();
  scene.background = new THREE.Color(0x0a0c10);
  scene.fog = new THREE.Fog(0x0a0c10, 2.6, 5.5);

  const camera = new THREE.PerspectiveCamera(42, 1, 0.01, 30);
  camera.position.set(0.34, 1.32, 0.62);
  camera.lookAt(0, 0.78, 0.02);

  // Studio softbox rig: warm key, cool rim, overhead strip (matches env map).
  const key = new THREE.DirectionalLight(0xffe2b6, 2.6);
  key.position.set(0.85, 1.45, 0.9);
  key.castShadow = true;
  key.shadow.mapSize.set(2048, 2048);
  key.shadow.camera.left = -0.9; key.shadow.camera.right = 0.9;
  key.shadow.camera.top = 1.6; key.shadow.camera.bottom = -0.4;
  key.shadow.camera.near = 0.2; key.shadow.camera.far = 4;
  key.shadow.bias = -0.0004; key.shadow.normalBias = 0.004;
  scene.add(key);

  const rim = new THREE.DirectionalLight(0x96beff, 1.5);
  rim.position.set(-1.1, 0.9, -0.7);
  scene.add(rim);

  const strip = new THREE.SpotLight(0xffffff, 55, 6, 0.7, 0.65, 1.6);
  strip.position.set(0, 1.9, 0.3);
  strip.target.position.set(0, 0.55, 0);
  scene.add(strip); scene.add(strip.target);

  const fill = new THREE.PointLight(0x2e8bff, 0.35, 4);
  fill.position.set(-0.5, 0.25, 0.8);
  scene.add(fill);
  scene.add(new THREE.AmbientLight(0x334155, 0.5));

  // Shadow-catcher floor with radial falloff disc.
  const floor = new THREE.Mesh(
    new THREE.CircleGeometry(2.4, 48),
    new THREE.ShadowMaterial({ opacity: 0.42 })
  );
  floor.rotation.x = -Math.PI / 2;
  floor.position.y = -0.02;
  floor.receiveShadow = true;
  scene.add(floor);
  const disc = new THREE.Mesh(
    new THREE.CircleGeometry(1.15, 48),
    new THREE.MeshBasicMaterial({ color: 0x10151f, transparent: true, opacity: 0.85 })
  );
  disc.rotation.x = -Math.PI / 2; disc.position.y = -0.021;
  scene.add(disc);

  function resize() {
    const w = canvas.clientWidth || window.innerWidth;
    const h = canvas.clientHeight || window.innerHeight;
    renderer.setSize(w, h, false);
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
  }
  window.addEventListener('resize', resize);
  resize();
  return { renderer, scene, camera, key, strip, resize };
}

// Smooth exponential easing helpers shared across rigs.
export const easeInOutCubic = (t) => (t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2);
export const clamp01 = (v) => Math.max(0, Math.min(1, v));
export const lerp = (a, b, t) => a + (b - a) * t;
