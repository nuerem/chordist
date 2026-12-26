package com.fretflow.app.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.fretflow.app.domain.model.MusicTheory
import com.fretflow.app.domain.model.Tuning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

data class TunerReading(
    val frequency: Double = 0.0,
    val clarity: Double = 0.0,
    val nearestString: Int = -1,
    val nearestNote: String = "",
    val targetFreq: Double = 0.0,
    val cents: Double = 0.0,
    val locked: Boolean = false,
    val samples: FloatArray = FloatArray(0),
)

/** AudioRecord -> YIN loop with median smoothing and lock-on signalling. */
class TunerAudioController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val audio: GuitarAudioEngine,
    private val onLockOn: () -> Unit = {},
) {
    private val _reading = MutableStateFlow(TunerReading())
    val reading: StateFlow<TunerReading> = _reading
    private val _listening = MutableStateFlow(false)
    val listening: StateFlow<Boolean> = _listening
    private val _tuning = MutableStateFlow(MusicTheory.TUNINGS[0])
    val tuning: StateFlow<Tuning> = _tuning

    private var job: Job? = null
    private val history = mutableListOf<Double>()
    @Volatile private var wasLocked = false

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun setTuning(t: Tuning) {
        _tuning.value = t
        history.clear()
    }

    fun playReference(stringIdx: Int) {
        val midi = _tuning.value.openMidi[stringIdx]
        audio.synthPluck(MusicTheory.midiToFreq(midi), 0.85f)
    }

    @SuppressLint("MissingPermission") // hasPermission() is checked first; revocation mid-session is caught below
    fun start() {
        if (_listening.value || !hasPermission()) return
        _listening.value = true
        job = scope.launch(Dispatchers.IO) {
            val sampleRate = 44100
            val bufferSize = maxOf(
                AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT),
                4096,
            )
            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC, sampleRate,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize,
                )
            } catch (_: Exception) { null }
            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder?.release() }
                _listening.value = false
                return@launch
            }
            val shorts = ShortArray(2048)
            val floats = FloatArray(2048)
            try {
                recorder.startRecording()
                while (isActive && _listening.value) {
                    val read = recorder.read(shorts, 0, shorts.size)
                    if (read <= 0) continue
                    for (i in 0 until read) floats[i] = shorts[i] / 32768f
                    val window = if (read == floats.size) floats else floats.copyOf(read)
                    val result = PitchDetectorYin.detect(window, sampleRate)
                    if (result != null && result.clarity >= 0.6) {
                        history.add(result.frequency)
                        if (history.size > 7) history.removeAt(0)
                        val smoothed = history.sorted()[history.size / 2]
                        val stringIdx = nearestString(smoothed, _tuning.value)
                        val targetMidi = if (stringIdx >= 0) _tuning.value.openMidi[stringIdx] else -1
                        val targetFreq = if (targetMidi >= 0) MusicTheory.midiToFreq(targetMidi) else 0.0
                        val cents = if (targetFreq > 0) PitchDetectorYin.centsOffset(smoothed, targetFreq) else 0.0
                        val locked = abs(cents) <= 3.0 && result.clarity > 0.75
                        if (locked && !wasLocked) onLockOn()
                        wasLocked = locked
                        _reading.value = TunerReading(
                            frequency = smoothed, clarity = result.clarity,
                            nearestString = stringIdx,
                            nearestNote = if (targetMidi >= 0) MusicTheory.midiToName(targetMidi) else "",
                            targetFreq = targetFreq, cents = cents,
                            locked = locked, samples = window.copyOf(),
                        )
                    } else {
                        wasLocked = false
                        _reading.value = TunerReading(samples = window.copyOf())
                    }
                }
            } catch (_: SecurityException) {
                // Permission revoked between check and start: stop cleanly.
            } catch (_: Exception) {
                // Mic interrupted (call, device busy): surface silently.
            } finally {
                try { recorder.stop() } catch (_: Exception) {}
                recorder.release()
                _listening.value = false
            }
        }
    }

    fun stop() { _listening.value = false; job?.cancel(); job = null; wasLocked = false }

    private fun nearestString(freq: Double, tuning: Tuning): Int {
        var best = -1; var bestDist = Double.MAX_VALUE
        tuning.openMidi.forEachIndexed { idx, midi ->
            val target = MusicTheory.midiToFreq(midi)
            val d = abs(PitchDetectorYin.centsOffset(freq, target))
            if (d < bestDist) { bestDist = d; best = idx }
        }
        return best
    }
}
