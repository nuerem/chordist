// FretFlow Tab Bridge.
// Kotlin -> JS: window.FretFlowTab.* commands (loadAlphaTex, playPause,
// seekFraction, setLoop, setTranspose, setCapo, setSpeed).
// JS -> Kotlin: window.FretFlowTabBridge.postEvent(json) with typed events:
//   {type:'tabReady', engine:'alphaTab'|'fallback'}
//   {type:'tabPosition', tick, timeMs, endMs, fraction}
//   {type:'tabNotes', notes:[{string,fret,tick}]}     (string: 1=high E .. 6=low E)
//   {type:'tabState', playing:bool}
// The alphaTab engine (vendored, MPL-2.0) is primary; a monospace fallback
// renderer keeps practice alive on any failure, including missing fonts.
(function () {
  'use strict';

  const $ = (id) => document.getElementById(id);
  const host = $('alphaTabHost');
  const fallbackHost = $('fallbackHost');
  const fallbackText = $('fallbackText');
  const badge = $('engineBadge');
  const titleEl = $('scoreTitle');
  const progressFill = $('progressFill');
  const nowPlaying = $('nowPlaying');
  const btnPlay = $('btnPlay');
  const btnLoop = $('btnLoop');

  let api = null;
  let engine = 'starting'; // 'alphaTab' | 'fallback'
  let playing = false;
  let currentText = '';
  let currentTitle = 'Untitled practice';
  let loopRange = null; // {startMs, endMs}
  let transposeSemis = 0;
  let capoFret = 0;
  let speed = 1.0;
  let endTimeMs = 0;
  let fallbackBeats = []; // {tokenIndex, startMs}
  let fallbackTimer = null;
  let fallbackStartAt = 0;

  function emit(type, payload) {
    const msg = JSON.stringify(Object.assign({ type: type }, payload || {}));
    const b = window.FretFlowTabBridge;
    if (b && typeof b.postEvent === 'function') {
      try { b.postEvent(msg); return; } catch (e) { /* fall through */ }
    }
    window.dispatchEvent(new CustomEvent('ff-tab-event', { detail: JSON.parse(msg) }));
  }

  function setBadge(mode) {
    badge.textContent = 'ENGINE: ' + mode.toUpperCase();
    badge.className = mode === 'alphaTab' ? 'live' : mode === 'fallback' ? 'fallback' : '';
    badge.id = 'engineBadge';
  }

  // ---------------------------------------------------------------- fallback
  function tokenizeFallback(text) {
    const lines = text.split('\n').filter((l) => {
      const t = l.trim();
      return t.length && !t.startsWith('\\') && t !== '.';
    });
    const tokens = [];
    lines.forEach((line) => {
      line.split(/\s+/).forEach((tok) => { if (tok) tokens.push(tok); });
    });
    return tokens;
  }

  function renderFallback(activeIndex) {
    const tokens = fallbackBeats.map((b) => b.token);
    // Group into rows of 8 tokens for readability.
    const rows = [];
    for (let i = 0; i < tokens.length; i += 8) rows.push(tokens.slice(i, i + 8));
    let flat = 0;
    const html = rows.map((row) => row.map((tok) => {
      const idx = flat++;
      const cls = idx === activeIndex ? ' class="active"' : '';
      return '<span' + cls + '>' + escapeHtml(tok) + '</span>';
    }).join(' ')).join('\n');
    fallbackText.innerHTML = html || 'Empty tab.';
  }

  function escapeHtml(s) {
    return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  }

  function startFallback() {
    engine = 'fallback';
    setBadge('fallback');
    host.classList.add('hidden');
    fallbackHost.classList.remove('hidden');
    if (api) { try { api.destroy(); } catch (e) { /* ignore */ } api = null; }
    const tokens = tokenizeFallback(currentText);
    const bpm = 72;
    const beatMs = 60000 / bpm / 2; // eighth-note steps
    fallbackBeats = tokens.map((token, i) => ({ token: token, startMs: i * beatMs }));
    endTimeMs = Math.max(1, tokens.length * beatMs);
    renderFallback(-1);
    emit('tabReady', { engine: 'fallback', durationMs: endTimeMs });
    emitNotesFromTokens();
  }

  function emitNotesFromTokens() {
    const notes = [];
    fallbackBeats.forEach((b, i) => {
      const re = /(\d+)\.(\d+)/g;
      let m;
      while ((m = re.exec(b.token)) !== null) {
        notes.push({ fret: parseInt(m[1], 10), string: parseInt(m[2], 10), tick: i * 480 });
      }
    });
    emit('tabNotes', { notes: notes.slice(0, 4000) });
  }

  function fallbackTick() {
    if (!playing) return;
    const elapsed = (performance.now() - fallbackStartAt) * speed;
    const pos = elapsed % (endTimeMs || 1);
    let active = -1;
    for (let i = 0; i < fallbackBeats.length; i++) {
      if (fallbackBeats[i].startMs <= elapsed) active = i; else break;
    }
    if (loopRange && elapsed >= loopRange.endMs) {
      fallbackStartAt = performance.now() - loopRange.startMs / speed;
    }
    renderFallback(active);
    const frac = endTimeMs ? pos / endTimeMs : 0;
    progressFill.style.width = (frac * 100).toFixed(1) + '%';
    nowPlaying.textContent = (elapsed / 1000).toFixed(1) + 's / ' + (endTimeMs / 1000).toFixed(1) + 's';
    emit('tabPosition', { tick: active * 480, timeMs: Math.round(elapsed), endMs: endTimeMs, fraction: frac });
    fallbackTimer = setTimeout(fallbackTick, 90);
  }

  // ---------------------------------------------------------------- alphaTab
  function collectNotes(score) {
    const out = [];
    try {
      const mtq = (api && api.midiTicksPerQuarter) || 960;
      score.tracks.forEach((track) => {
        track.staves.forEach((staff) => {
          let cursor = 0;
          staff.bars.forEach((bar) => {
            const voices = bar.voices || [bar];
            const mainVoice = voices[0];
            if (!mainVoice || !mainVoice.beats) return;
            mainVoice.beats.forEach((beat) => {
              const dur = beat.duration || 4;
              const dots = beat.dots || 0;
              let ticks = mtq * (4 / dur);
              let add = ticks;
              for (let d = 0; d < dots; d++) { add /= 2; ticks += add; }
              (beat.notes || []).forEach((n) => {
                out.push({ fret: n.fret, string: n.string, tick: Math.round(cursor) });
              });
              cursor += ticks;
            });
          });
        });
      });
    } catch (e) { /* model shapes vary; positions still stream */ }
    return out.slice(0, 8000);
  }

  function applyTranspose() {
    if (!api) return;
    try {
      if (typeof api.transpositionPitches !== 'undefined') {
        api.transpositionPitches = transposeSemis;
      } else if (api.settings && api.settings.display) {
        api.settings.display.transpositionPitches = transposeSemis;
      }
      if (typeof api.updateSettings === 'function') api.updateSettings();
      if (typeof api.render === 'function') api.render();
    } catch (e) { /* engraving stays; audio transposition is advisory */ }
  }

  function applySpeed() {
    if (!api) return;
    try {
      if (typeof api.playbackSpeed !== 'undefined') api.playbackSpeed = speed;
      else if (api.settings && api.settings.player) api.settings.player.playbackSpeed = speed;
    } catch (e) { /* ignore */ }
  }

  function initAlphaTab() {
    if (typeof window.alphaTab === 'undefined') { startFallback(); return; }
    try {
      const settings = new window.alphaTab.Settings();
      settings.core.engine = 'svg';
      settings.core.useWorkers = false;
      settings.core.fontDirectory = './vendor/font/';
      settings.core.logLevel = 0;
      settings.display.scale = 0.92;
      settings.display.layoutMode = window.alphaTab.LayoutMode.Page;
      settings.notation.notationMode = window.alphaTab.NotationMode.GuitarPro;
      settings.player.enablePlayer = true;
      settings.player.enableCursor = true;
      settings.player.enableAnimatedBeatCursor = true;
      api = new window.alphaTab.AlphaTabApi(host, settings);

      api.scoreLoaded.on((score) => {
        engine = 'alphaTab';
        setBadge('alphaTab');
        fallbackHost.classList.add('hidden');
        host.classList.remove('hidden');
        emit('tabReady', { engine: 'alphaTab' });
        emit('tabNotes', { notes: collectNotes(score) });
        applyTranspose();
        applySpeed();
      });
      api.error.on(() => { if (engine !== 'alphaTab') startFallback(); });
      api.playerStateChanged.on((e) => {
        playing = !!(e && e.state === 1);
        btnPlay.textContent = playing ? 'Pause' : 'Play';
        emit('tabState', { playing: playing });
      });
      api.playerPositionChanged.on((e) => {
        const cur = e.currentTime || 0;
        const end = e.endTime || endTimeMs || 0;
        if (end > 0) endTimeMs = end;
        if (loopRange && cur >= loopRange.endMs) {
          try { api.seekTime(loopRange.startMs); } catch (err) { /* ignore */ }
        }
        const frac = end > 0 ? cur / end : 0;
        progressFill.style.width = (frac * 100).toFixed(1) + '%';
        nowPlaying.textContent = (cur / 1000).toFixed(1) + 's' + (end ? ' / ' + (end / 1000).toFixed(1) + 's' : '');
        emit('tabPosition', { tick: e.currentTick || 0, timeMs: Math.round(cur), endMs: endTimeMs, fraction: frac });
      });
      api.tex(currentText);
    } catch (e) {
      startFallback();
    }
  }

  // ---------------------------------------------------------------- commands
  function loadAlphaTex(text, title) {
    currentText = String(text || '');
    currentTitle = title || 'Untitled practice';
    titleEl.textContent = currentTitle;
    playing = false;
    btnPlay.textContent = 'Play';
    btnLoop.textContent = 'Loop: Off';
    loopRange = null;
    if (fallbackTimer) { clearTimeout(fallbackTimer); fallbackTimer = null; }
    if (api) {
      try { api.tex(currentText); return; } catch (e) { /* re-init below */ }
      try { api.destroy(); } catch (e) { /* ignore */ }
      api = null;
    }
    initAlphaTab();
  }

  function playPause() {
    if (engine === 'fallback') {
      playing = !playing;
      btnPlay.textContent = playing ? 'Pause' : 'Play';
      emit('tabState', { playing: playing });
      if (playing) {
        fallbackStartAt = performance.now() - (fallbackSeekMs || 0) / speed;
        fallbackTick();
      } else if (fallbackTimer) {
        fallbackSeekMs = (performance.now() - fallbackStartAt) * speed;
        clearTimeout(fallbackTimer);
      }
      return;
    }
    if (api && typeof api.playPause === 'function') api.playPause();
  }
  let fallbackSeekMs = 0;

  function setLoop(startFrac, endFrac) {
    if (startFrac == null || endFrac == null || !(endFrac > startFrac)) {
      loopRange = null;
      btnLoop.textContent = 'Loop: Off';
      return;
    }
    loopRange = {
      startMs: Math.round(startFrac * (endTimeMs || 0)),
      endMs: Math.round(endFrac * (endTimeMs || 0)),
    };
    btnLoop.textContent = 'Loop: On';
  }

  window.FretFlowTab = {
    loadAlphaTex: loadAlphaTex,
    playPause: playPause,
    play: function () { if (!playing) playPause(); },
    pause: function () { if (playing) playPause(); },
    setLoop: setLoop,
    setTranspose: function (semis) { transposeSemis = Math.round(semis || 0); applyTranspose(); },
    setCapo: function (fret) { capoFret = Math.max(0, Math.round(fret || 0)); emit('tabCapo', { capo: capoFret }); },
    setSpeed: function (v) {
      speed = Math.min(2.0, Math.max(0.2, parseFloat(v) || 1.0));
      if (engine === 'fallback' && playing) fallbackStartAt = performance.now() - (performance.now() - fallbackStartAt) * (speed / speed);
      applySpeed();
    },
    seekFraction: function (f) {
      const frac = Math.min(1, Math.max(0, parseFloat(f) || 0));
      if (engine === 'fallback') {
        fallbackSeekMs = frac * endTimeMs;
        if (playing) { fallbackStartAt = performance.now() - fallbackSeekMs / speed; }
        return;
      }
      if (api && endTimeMs > 0 && typeof api.seekTime === 'function') api.seekTime(Math.round(frac * endTimeMs));
    },
    ready: function () { return engine; },
  };

  btnPlay.addEventListener('click', playPause);
  $('btnTransposeDown').addEventListener('click', () => { transposeSemis -= 1; applyTranspose(); });
  $('btnTransposeUp').addEventListener('click', () => { transposeSemis += 1; applyTranspose(); });
  btnLoop.addEventListener('click', () => {
    if (loopRange) setLoop(null, null);
    else setLoop(0, 1);
  });

  // Boot with a gentle welcome exercise so the page is never empty.
  setBadge('starting');
  loadAlphaTex(
    '\\title "Welcome to the Tab Engine"\n\\tempo 72\n.\n:8 0.6 2.5 2.4 0.3 0.2 0.1 x.6 3.5 2.4 0.3 1.2 0.1\n',
    'Welcome exercise'
  );
})();
