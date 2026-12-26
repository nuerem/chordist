// Typed bridge: Kotlin -> JS commands arrive via window.FretFlow3D and
// window.__ffDispatch; JS -> Kotlin events go through the injected
// FretFlowBridge JavascriptInterface (or DOM CustomEvent fallback for web QA).
const native = () => (window.FretFlowBridge || null);

export function emit(type, payload = {}) {
  const msg = JSON.stringify({ type, ...payload });
  const b = native();
  if (b && typeof b.onWebEvent === 'function') {
    try { b.onWebEvent(msg); return; } catch (e) { /* fall through */ }
  }
  window.dispatchEvent(new CustomEvent('ff-event', { detail: JSON.parse(msg) }));
}

export function installBridge(handlers) {
  window.FretFlow3D = {
    setChord: (p) => handlers.setChord(p),
    setCamera: (name) => handlers.setCamera(name),
    setHandMode: (mode) => handlers.setHandMode(mode),
    setMirror: (v) => handlers.setMirror(!!v),
    setHighlight: (mode) => handlers.setHighlight(mode),
    setExposure: (v) => handlers.setExposure(v),
    setFretFocus: (on) => handlers.setFretFocus(!!on),
    strum: (p) => handlers.strum(p || {}),
    pluckString: (idx, vel) => handlers.pluckString(idx, vel),
    playTabStep: (p) => handlers.playTabStep(p),
    setAutoStrum: (p) => handlers.setAutoStrum(p),
  };
  // Kotlin may also call evaluateJavascript("window.__ffDispatch(...)") from
  // older host builds; both paths converge on the same handlers.
  window.__ffDispatch = (json) => {
    let msg = json;
    if (typeof json === 'string') { try { msg = JSON.parse(json); } catch (e) { return; } }
    if (!msg || !msg.type) return;
    switch (msg.type) {
      case 'setChord': handlers.setChord(msg); break;
      case 'camera': handlers.setCamera(msg.camera || msg.view); break;
      case 'handMode': handlers.setHandMode(msg.mode); break;
      case 'mirror': handlers.setMirror(!!msg.value); break;
      case 'highlight': handlers.setHighlight(msg.mode); break;
      case 'exposure': handlers.setExposure(msg.value); break;
      case 'fretFocus': handlers.setFretFocus(!!msg.value); break;
      case 'strum': handlers.strum(msg); break;
      case 'pluck': handlers.pluckString(msg.stringIndex, msg.velocity); break;
      case 'tabStep': handlers.playTabStep(msg); break;
      case 'autoStrum': handlers.setAutoStrum(msg); break;
      default:
        if (window.FretFlowV2) window.FretFlowV2.handle(msg);
        break;
    }
  };
  emit('ready', { version: 1 });
}
