// FretFlow 3D boot: scene, guitar, hand, markers, strings, ribbon, camera,
// picking, auto-strum loop, HUD wiring and the Kotlin bridge handlers.
import * as THREE from 'three';
import { createScene } from './scene.js';
import { buildMaterials } from './materials.js';
import { loadGuitar, fretboardPoint, GUITAR } from './guitarModel.js';
import { StringPhysics } from './stringPhysics.js';
import { HandRig } from './handRig.js';
import { FretMarkers } from './fretMarkers.js';
import { StrumRibbon } from './strumRibbon.js';
import { CameraRig } from './cameraRig.js';
import { installBridge, emit } from './bridge.js';
import { initV2 } from './v2bridge.js';

const $ = (id) => document.getElementById(id);
const OPEN_AUDIO = [
  '../audio/strings/open_s1_E2.wav', '../audio/strings/open_s2_A2.wav',
  '../audio/strings/open_s3_D3.wav', '../audio/strings/open_s4_G3.wav',
  '../audio/strings/open_s5_B3.wav', '../audio/strings/open_s6_E4.wav',
];

async function boot() {
  $('loadStatus').textContent = 'Setting up the studio lights...';
  const canvas = $('gl');
  let renderer;
  try {
    const ctx = createScene(canvas);
    renderer = ctx.renderer;
    var { scene, camera } = ctx;
  } catch (err) {
    console.error('[FretFlow] WebGL unavailable', err);
    $('loading').classList.add('hidden');
    $('fallbackBanner').classList.remove('hidden');
    emit('webglUnavailable', { message: String(err && err.message || err) });
    return;
  }

  $('loadFill').style.width = '35%';
  $('loadStatus').textContent = 'Polishing rosewood and spruce...';
  const { mats } = buildMaterials(renderer);

  const guitar = await loadGuitar(mats);
  const guitarGroup = new THREE.Group();
  guitarGroup.name = 'guitar_root';
  guitarGroup.add(guitar.root);
  scene.add(guitarGroup);
  $('loadFill').style.width = '62%';

  $('loadStatus').textContent = 'Stringing the guitar...';
  const stringsFx = new StringPhysics(mats);
  guitarGroup.add(stringsFx.group);
  // Hide the static GLB strings since animated ones replace them visually.
  guitar.root.traverse((o) => {
    if (o.isMesh && /^string_\d$/.test(o.name)) o.visible = false;
  });

  const hand = new HandRig(mats);
  guitarGroup.add(hand.root);
  await hand.load();
  hand.setMode('ghost');

  const markers = new FretMarkers();
  guitarGroup.add(markers.group);

  const ribbon = new StrumRibbon();
  guitarGroup.add(ribbon.group);
  const v2 = initV2({ mats, hand, guitarGroup, emit });

  const rig = new CameraRig(camera, canvas);
  rig.goTo('player', true);

  // Standalone-web audio fallback (Kotlin engine owns audio in-app).
  let audioCtx = null;
  const buffers = [];
  async function ensureAudio() {
    if (window.FretFlowBridge) return; // native audio engine handles sound
    if (audioCtx) return;
    try {
      audioCtx = new (window.AudioContext || window.webkitAudioContext)();
      for (const url of OPEN_AUDIO) {
        const resp = await fetch(url);
        const buf = await resp.arrayBuffer();
        buffers.push(await audioCtx.decodeAudioData(buf));
      }
    } catch (e) { audioCtx = null; }
  }
  function playPluck(stringIdx, fret) {
    // In the Android app Kotlin owns audio via the bridge; the WebAudio
    // fallback only sounds when the page runs standalone in a browser.
    if (window.FretFlowBridge) return;
    if (!audioCtx || !buffers[stringIdx]) return;
    const src = audioCtx.createBufferSource();
    src.buffer = buffers[stringIdx];
    src.playbackRate.value = Math.pow(2, (fret || 0) / 12);
    const g = audioCtx.createGain();
    g.gain.value = 0.8;
    src.connect(g).connect(audioCtx.destination);
    src.start();
  }

  const state = {
    chord: null, frets: [0, 2, 2, 0, 0, 0], fingers: [0, 2, 3, 0, 0, 0],
    notes: ['E', 'B', 'E', 'G', 'B', 'E'], degrees: ['1', '5', '1', 'b3', '5', '1'],
    barreFret: 0, highlight: 'finger', auto: null, focusLight: null,
  };
  const focus = new THREE.SpotLight(0x9cc8ff, 0.0, 2.5, 0.5, 0.7, 1.4);
  focus.position.set(0, 1.25, 0.45);
  guitarGroup.add(focus); guitarGroup.add(focus.target);
  state.focusLight = focus;

  function refreshHud() {
    if (!state.chord) return;
    $('hudChordName').textContent = state.chord.name || 'Chord';
    $('hudChordNotes').textContent = state.notes.map((n) => n || 'x').join(' - ');
    $('hudVoicing').textContent = state.chord.voicingLabel || 'Open position';
  }

  function showChord(p) {
    if (!p) return;
    state.chord = { name: p.name, voicingLabel: p.voicingLabel };
    if (p.frets) state.frets = p.frets.slice();
    if (p.fingers) state.fingers = p.fingers.slice();
    if (p.notes) state.notes = p.notes.slice();
    if (p.degrees) state.degrees = p.degrees.slice();
    state.barreFret = p.barreFret || 0;
    markers.showChord(state.frets, state.fingers, state.notes, {
      barreFret: state.barreFret, highlightMode: state.highlight, degrees: state.degrees,
    });
    hand.poseForChord(state.frets, state.fingers, state.barreFret);
    if (state.barreFret) {
      const pt = fretboardPoint(2, state.barreFret);
      focus.target.position.copy(pt);
    }
    refreshHud();
  }

  function doPluck(stringIdx, fret, velocity = 1) {
    stringsFx.pluck(stringIdx, velocity);
    markers.flashString(stringIdx);
    playPluck(stringIdx, fret);
    emit('stringPlucked', { stringIndex: stringIdx, fret: fret, velocity });
  }

  function doStrum(p = {}) {
    ensureAudio();
    if (audioCtx && audioCtx.state === 'suspended') audioCtx.resume();
    const dir = p.direction === 'up' ? 'up' : 'down';
    const speed = p.speedRatio || p.speed || 1;
    ribbon.sweep(dir);
    stringsFx.strum(dir, state.frets, (s, fret) => {
      markers.flashString(s);
      playPluck(s, fret);
      emit('strumStep', { stringIndex: s, fret, direction: dir });
    }, speed);
    emit('strummed', { direction: dir });
    toast(dir === 'down' ? 'DOWN STRUM' : 'UP STRUM');
  }

  const toastEl = $('strumToast');
  let toastTimer = null;
  function toast(text) {
    toastEl.textContent = text;
    toastEl.classList.remove('hidden');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toastEl.classList.add('hidden'), 700);
  }

  // Auto-strum loop driven by the practice engine (Kotlin sends tempo).
  function setAutoStrum(p) {
    if (state.auto && state.auto.timer) clearTimeout(state.auto.timer);
    state.auto = null;
    if (!p || !p.enabled) return;
    const bpm = p.bpm || 72;
    const beatMs = 60000 / bpm / (p.subdivision || 1);
    const tick = () => {
      if (!state.auto) return;
      doStrum({ direction: p.direction === 'up' ? 'up' : 'down', speedRatio: p.speedRatio || 1 });
      state.auto.timer = setTimeout(tick, beatMs);
    };
    state.auto = { timer: null, bpm };
    tick();
    $('hudBpm').textContent = bpm + ' BPM';
  }

  installBridge({
    setChord: (p) => showChord(p || {}),
    setCamera: (name) => setCamera(name),
    setHandMode: (mode) => { hand.setMode(mode || 'ghost'); syncHudButtons(); },
    setMirror: (v) => { guitarGroup.scale.x = v ? -1 : 1; rig.setMirror(v); syncHudButtons(); },
    setHighlight: (mode) => {
      state.highlight = mode || 'finger';
      showChord({ ...state.chord, frets: state.frets, fingers: state.fingers, notes: state.notes, degrees: state.degrees, barreFret: state.barreFret, voicingLabel: state.chord && state.chord.voicingLabel });
    },
    setExposure: (v) => { if (typeof v === 'number') renderer.toneMappingExposure = v; },
    setFretFocus: (on) => { focus.intensity = on ? 14 : 0; },
    strum: (p) => doStrum(p),
    pluckString: (idx, vel) => {
      const s = Number(idx); const f = state.frets[s] || 0;
      doPluck(s, f === -1 ? 0 : f, vel || 1);
    },
    playTabStep: (p) => {
      if (!p) return;
      const s = (p.string || 1) - 1;
      const f = p.fret || 0;
      doPluck(Math.max(0, Math.min(5, s)), f, p.velocity || 1);
      if (typeof p.fretOverride === 'number') { /* visual only */ }
    },
    setAutoStrum: (p) => setAutoStrum(p),
  });

  function setCamera(name) {
    const n = ['player', 'front', 'macroNut', 'orbit'].includes(name) ? name : 'player';
    rig.goTo(n);
    document.querySelectorAll('#cameraBar .cam').forEach((b) => {
      b.classList.toggle('active', b.dataset.camera === n);
    });
    emit('cameraChanged', { camera: n });
  }

  function syncHudButtons() {
    const b = document.querySelector('[data-action="toggleMirror"]');
    if (b) b.classList.toggle('on', guitarGroup.scale.x === -1);
    const h = document.querySelector('[data-action="toggleHand"]');
    if (h) h.classList.toggle('on', hand.mode !== 'full');
  }

  document.querySelectorAll('#hud [data-action]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      await ensureAudio();
      if (audioCtx && audioCtx.state === 'suspended') audioCtx.resume();
      const a = btn.dataset.action;
      if (a === 'strum') doStrum({ direction: 'down' });
      else if (a === 'strumUp') doStrum({ direction: 'up' });
      else if (a === 'toggleHand') {
        const next = hand.mode === 'full' ? 'ghost' : hand.mode === 'ghost' ? 'markers' : 'full';
        hand.setMode(next); syncHudButtons(); toast('HAND: ' + next.toUpperCase());
      } else if (a === 'toggleMirror') {
        const v = guitarGroup.scale.x !== -1;
        guitarGroup.scale.x = v ? -1 : 1; rig.setMirror(v); syncHudButtons();
        toast(v ? 'LEFT-HANDED MIRROR' : 'RIGHT-HANDED');
      } else if (a === 'resetCamera') setCamera('player');
    });
  });
  document.querySelectorAll('#cameraBar .cam').forEach((btn) => {
    btn.addEventListener('click', () => setCamera(btn.dataset.camera));
  });

  // Tap-to-pluck picking (and tap a marker to hear its note).
  const raycaster = new THREE.Raycaster();
  const pointer = new THREE.Vector2();
  let downAt = 0, downX = 0, downY = 0;
  canvas.addEventListener('pointerdown', (e) => { downAt = performance.now(); downX = e.clientX; downY = e.clientY; });
  canvas.addEventListener('pointerup', (e) => {
    const moved = Math.hypot(e.clientX - downX, e.clientY - downY);
    if (moved > 10 || performance.now() - downAt > 450) return;
    await0();
    async function await0() {
      await ensureAudio();
      const r = canvas.getBoundingClientRect();
      pointer.x = ((e.clientX - r.left) / r.width) * 2 - 1;
      pointer.y = -((e.clientY - r.top) / r.height) * 2 + 1;
      raycaster.setFromCamera(pointer, camera);
      const hit = stringsFx.pick(raycaster);
      if (hit) {
        const fret = state.frets[hit.stringIndex];
        doPluck(hit.stringIndex, fret === -1 ? hit.fret : fret, 1);
      }
    }
  });

  // Default chord so the studio opens alive (Em).
  showChord({
    name: 'Em', voicingLabel: 'Open position',
    frets: [0, 2, 2, 0, 0, 0], fingers: [0, 2, 3, 0, 0, 0],
    notes: ['E', 'B', 'E', 'G', 'B', 'E'], degrees: ['1', '5', '1', 'b3', '5', '1'], barreFret: 0,
  });
  syncHudButtons();
  $('loadFill').style.width = '100%';
  setTimeout(() => {
    $('loading').classList.add('hidden');
    $('hud').classList.remove('hidden');
  }, 260);

  const clock = new THREE.Clock();
  function loop() {
    requestAnimationFrame(loop);
    const dt = Math.min(0.05, clock.getDelta());
    const t = clock.elapsedTime;
    stringsFx.update(t, dt);
    hand.update(dt);
    markers.update(t);
    ribbon.update(dt);
    rig.update(dt);
    v2.update(dt, t);
    renderer.render(scene, camera);
  }
  loop();
  emit('sceneReady', { guitar: guitar.source });
}

boot().catch((err) => {
  console.error('[FretFlow] boot failed', err);
  const b = document.getElementById('fallbackBanner');
  if (b) b.classList.remove('hidden');
  const l = document.getElementById('loading');
  if (l) l.classList.add('hidden');
});
