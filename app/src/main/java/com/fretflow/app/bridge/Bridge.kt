package com.fretflow.app.bridge

import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.fretflow.app.domain.model.Chord
import com.fretflow.app.domain.model.MusicTheory
import com.fretflow.app.domain.model.Voicing
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import org.json.JSONArray
import org.json.JSONObject

/** Typed events emitted from the 3D page into Kotlin. */
sealed interface WebEvent {
    data object Ready : WebEvent
    data object SceneReady : WebEvent
    data class StrumStep(val stringIndex: Int, val fret: Int, val direction: String) : WebEvent
    data class StringPlucked(val stringIndex: Int, val fret: Int, val velocity: Float) : WebEvent
    data class CameraChanged(val camera: String) : WebEvent
    data class WebglUnavailable(val message: String) : WebEvent
    // v2.0 right-hand rig + finger-order animator events (JS -> Kotlin)
    data class RightHandString(val stringIndex: Int, val velocity: Float) : WebEvent
    data class FingerPlaced(val stringIndex: Int, val finger: Int) : WebEvent
    data object FingerOrderDone : WebEvent
    data class FinishApplied(val finish: String) : WebEvent
}

/**
 * @JavascriptInterface endpoint. The page calls FretFlowBridge.onWebEvent(json)
 * for ready/pluck/strum/camera events; everything here is payload-typed JSON.
 */
class FretFlowBridge(private val onEvent: (WebEvent) -> Unit) {
    @JavascriptInterface
    fun onWebEvent(json: String) {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return
        when (obj.optString("type")) {
            "ready" -> onEvent(WebEvent.Ready)
            "sceneReady" -> onEvent(WebEvent.SceneReady)
            "strumStep" -> onEvent(WebEvent.StrumStep(obj.optInt("stringIndex"), obj.optInt("fret"), obj.optString("direction", "down")))
            "stringPlucked" -> onEvent(WebEvent.StringPlucked(obj.optInt("stringIndex"), obj.optInt("fret"), obj.optDouble("velocity", 1.0).toFloat()))
            "cameraChanged" -> onEvent(WebEvent.CameraChanged(obj.optString("camera", "player")))
            "webglUnavailable" -> onEvent(WebEvent.WebglUnavailable(obj.optString("message")))
            "rightHandString" -> onEvent(WebEvent.RightHandString(obj.optInt("stringIndex"), obj.optDouble("velocity", 1.0).toFloat()))
            "fingerPlaced" -> onEvent(WebEvent.FingerPlaced(obj.optInt("stringIndex"), obj.optInt("finger")))
            "fingerOrderDone" -> onEvent(WebEvent.FingerOrderDone)
            "finishApplied" -> onEvent(WebEvent.FinishApplied(obj.optString("finish", "sitka")))
        }
    }
}

/** Kotlin -> JS command channel over evaluateJavascript (queued until ready). */
class Guitar3DBridge {
    private val _events = MutableSharedFlow<WebEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<WebEvent> = _events
    private var webView: WebView? = null
    @Volatile var ready: Boolean = false
        private set
    private val pending = ArrayDeque<String>()

    val jsInterface = FretFlowBridge { ev ->
        if (ev is WebEvent.Ready || ev is WebEvent.SceneReady) ready = true
        _events.tryEmit(ev)
        if (ready) flushPending()
    }

    fun attach(webView: WebView) {
        this.webView = webView
        webView.addJavascriptInterface(jsInterface, "FretFlowBridge")
    }

    fun detach(webView: WebView) {
        runCatching { webView.removeJavascriptInterface("FretFlowBridge") }
        if (this.webView === webView) this.webView = null
        ready = false
    }

    private fun flushPending() {
        val wv = webView ?: return
        while (pending.isNotEmpty()) {
            val script = pending.removeFirst()
            wv.post { wv.evaluateJavascript(script, null) }
        }
    }

    private fun dispatch(json: String) {
        val script = "window.__ffDispatch && window.__ffDispatch($json); true"
        val wv = webView
        if (wv == null || !ready) { pending.addLast(script); return }
        wv.post { wv.evaluateJavascript(script, null) }
    }

    fun setChord(name: String, voicing: Voicing, rootPitchClass: Int, voicingLabel: String) {
        val notes = JSONArray()
        voicing.frets.forEachIndexed { i, f -> notes.put(f.let { if (it < 0) JSONObject.NULL else MusicTheory.noteAt(i, it) } ?: JSONObject.NULL) }
        val degrees = JSONArray()
        MusicTheory.degreesFor(voicing.frets, rootPitchClass).forEach { degrees.put(it) }
        val obj = JSONObject().apply {
            put("type", "setChord"); put("name", name); put("voicingLabel", voicingLabel)
            put("frets", JSONArray(voicing.frets)); put("fingers", JSONArray(voicing.fingers))
            put("notes", notes); put("degrees", degrees); put("barreFret", voicing.barreFret)
        }
        dispatch(obj.toString())
    }

    fun setChord(chord: Chord, voicingIndex: Int = 0) {
        if (chord.voicings.isEmpty()) return
        val v = chord.voicings[voicingIndex.coerceIn(0, chord.voicings.lastIndex)]
        setChord(chord.name, v, MusicTheory.parseRoot(chord.root)?.first ?: 0, v.label)
    }

    fun setCamera(wire: String) = dispatch(JSONObject().put("type", "camera").put("camera", wire).toString())
    fun setHandMode(mode: String) = dispatch(JSONObject().put("type", "handMode").put("mode", mode).toString())
    fun setMirror(on: Boolean) = dispatch(JSONObject().put("type", "mirror").put("value", on).toString())
    fun setHighlight(mode: String) = dispatch(JSONObject().put("type", "highlight").put("mode", mode).toString())
    fun setExposure(value: Float) = dispatch(JSONObject().put("type", "exposure").put("value", value.toDouble()).toString())
    fun setFretFocus(on: Boolean) = dispatch(JSONObject().put("type", "fretFocus").put("value", on).toString())
    fun strum(directionDown: Boolean, speedRatio: Float = 1f) =
        dispatch(JSONObject().put("type", "strum").put("direction", if (directionDown) "down" else "up").put("speedRatio", speedRatio.toDouble()).toString())
    fun pluckString(stringIdx: Int, velocity: Float = 1f) =
        dispatch(JSONObject().put("type", "pluck").put("stringIndex", stringIdx).put("velocity", velocity.toDouble()).toString())
    fun playTabStep(stringIdx: Int, fret: Int, velocity: Float = 0.95f) =
        dispatch(JSONObject().put("type", "tabStep").put("string", stringIdx + 1).put("fret", fret).put("velocity", velocity.toDouble()).toString())
    // ---- v2.0 commands (handled by window.FretFlowV2 in v2bridge.js) ----
    fun setFinish(finish: String) =
        dispatch(JSONObject().put("type", "finish").put("finish", finish).toString())

    fun rightHandGesture(gesture: String, velocity: Float = 1f, duration: Float = 0.34f) =
        dispatch(JSONObject().apply {
            put("type", "rightHand"); put("gesture", gesture)
            put("velocity", velocity.toDouble()); put("duration", duration.toDouble())
        }.toString())

    fun setNextChord(frets: List<Int>, fingers: List<Int>, barreFret: Int = 0) =
        dispatch(JSONObject().apply {
            put("type", "nextChord")
            put("frets", JSONArray(frets)); put("fingers", JSONArray(fingers))
            put("barreFret", barreFret)
        }.toString())

    fun clearNextChord() =
        dispatch(JSONObject().put("type", "clearNext").toString())

    fun animateFingerOrder(frets: List<Int>, fingers: List<Int>, barreFret: Int = 0, speedScale: Float = 1f) =
        dispatch(JSONObject().apply {
            put("type", "animateOrder")
            put("frets", JSONArray(frets)); put("fingers", JSONArray(fingers))
            put("barreFret", barreFret); put("speedScale", speedScale.toDouble())
        }.toString())

    fun cancelFingerOrder() =
        dispatch(JSONObject().put("type", "cancelOrder").toString())

    fun setAutoStrum(enabled: Boolean, bpm: Int, directionDown: Boolean = true, speedRatio: Float = 1f, subdivision: Int = 1) =
        dispatch(JSONObject().apply {
            put("type", "autoStrum"); put("enabled", enabled); put("bpm", bpm)
            put("direction", if (directionDown) "down" else "up")
            put("speedRatio", speedRatio.toDouble()); put("subdivision", subdivision)
        }.toString())
}
