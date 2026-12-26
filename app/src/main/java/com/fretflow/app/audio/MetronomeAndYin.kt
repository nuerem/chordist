package com.fretflow.app.audio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.log
import kotlin.math.sqrt

/** Pro metronome: subdivisions, time signatures, tap tempo, beat callbacks. */
class MetronomeEngine(
    private val scope: CoroutineScope,
    private val audio: GuitarAudioEngine,
    private val onBeat: (beatInBar: Int, accented: Boolean, subdivisionIndex: Int) -> Unit,
) {
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running
    private val _bpm = MutableStateFlow(84)
    val bpm: StateFlow<Int> = _bpm
    private val _subdivision = MutableStateFlow("quarter")
    val subdivision: StateFlow<String> = _subdivision
    private val _timeSignature = MutableStateFlow("4/4")
    val timeSignature: StateFlow<String> = _timeSignature
    private val _accentFirst = MutableStateFlow(true)
    val accentFirst: StateFlow<Boolean> = _accentFirst
    private val _volume = MutableStateFlow(0.8f)
    val volume: StateFlow<Float> = _volume

    private var job: Job? = null
    private val tapTimes = mutableListOf<Long>()

    fun subdivisionFactor(): Int = when (_subdivision.value) {
        "eighth" -> 2; "triplet" -> 3; "sixteenth" -> 4; else -> 1
    }
    fun beatsPerBar(): Int = _timeSignature.value.substringBefore("/").toIntOrNull() ?: 4

    fun start() {
        if (_running.value) return
        _running.value = true
        job = scope.launch {
            var beat = 0; var sub = 0
            while (isActive && _running.value) {
                val perBeat = subdivisionFactor()
                val accented = _accentFirst.value && beat == 0 && sub == 0
                audio.playTick(accented, _volume.value)
                onBeat(beat, accented, sub)
                val beatMs = 60000.0 / _bpm.value.coerceIn(30, 220) / perBeat
                delay(beatMs.toLong().coerceAtLeast(30))
                sub++
                if (sub >= perBeat) { sub = 0; beat = (beat + 1) % beatsPerBar() }
            }
        }
    }

    fun stop() { _running.value = false; job?.cancel(); job = null }
    fun setBpm(v: Int) { _bpm.value = v.coerceIn(30, 220) }
    fun setSubdivision(v: String) { _subdivision.value = v }
    fun setTimeSignature(v: String) { _timeSignature.value = v }
    fun setAccentFirst(v: Boolean) { _accentFirst.value = v }
    fun setVolume(v: Float) { _volume.value = v.coerceIn(0f, 1f) }

    /** Register a tap; returns inferred BPM once 3+ taps fit under 300 BPM. */
    fun tapTempo(): Int? {
        val now = System.currentTimeMillis()
        tapTimes.removeAll { now - it > 2500 }
        tapTimes.add(now)
        if (tapTimes.size < 3) return null
        val intervals = tapTimes.zipWithNext { a, b -> (b - a).toDouble() }
        val avg = intervals.average()
        if (avg <= 0) return null
        val bpm = (60000.0 / avg).toInt().coerceIn(30, 300)
        _bpm.value = bpm.coerceAtMost(220)
        return bpm
    }
}

data class YinResult(val frequency: Double, val clarity: Double, val rms: Double)

/**
 * YIN pitch detector (de Cheveigne & Kawahara): difference function,
 * cumulative mean normalised difference, absolute threshold + parabolic
 * interpolation. Autocorrelation fallback when YIN clarity is low.
 */
object PitchDetectorYin {
    fun detect(samples: FloatArray, sampleRate: Int, minFreq: Double = 55.0, maxFreq: Double = 1400.0): YinResult? {
        if (samples.size < 256) return null
        val rms = sqrt(samples.sumOf { (it * it).toDouble() } / samples.size).toFloat()
        if (rms < 0.004) return null
        val tauMin = (sampleRate / maxFreq).toInt().coerceAtLeast(8)
        val tauMax = (sampleRate / minFreq).toInt().coerceAtMost(samples.size / 2)
        if (tauMax <= tauMin) return null
        val yin = yinFrequency(samples, tauMin, tauMax, sampleRate)
        if (yin != null) return yin.copy(rms = rms.toDouble())
        return autocorrelation(samples, tauMin, tauMax, sampleRate)?.copy(rms = rms.toDouble())
    }

    private fun yinFrequency(s: FloatArray, tauMin: Int, tauMax: Int, sr: Int): YinResult? {
        val n = s.size
        // Difference function for lags tauMin..tauMax (windowed comparison).
        val d = FloatArray(tauMax + 1)
        val win = n - tauMax
        if (win <= 0) return null
        for (tau in tauMin..tauMax) {
            var sum = 0.0
            for (j in 0 until win) {
                val diff = (s[j] - s[j + tau]).toDouble()
                sum += diff * diff
            }
            d[tau] = sum.toFloat()
        }
        // Cumulative mean normalised difference.
        val cmnd = FloatArray(tauMax + 1)
        cmnd[0] = 1f
        var running = 0.0
        for (tau in 1..tauMax) { running += d[tau].toDouble(); cmnd[tau] = if (running > 0) (d[tau] * tau / running).toFloat() else 1f }
        // Absolute threshold search.
        val threshold = 0.15f
        var tau = -1
        var t = tauMin
        while (t <= tauMax) {
            if (cmnd[t] < threshold) {
                while (t + 1 <= tauMax && cmnd[t + 1] < cmnd[t]) t++
                tau = t; break
            }
            t++
        }
        if (tau < 0) {
            // No sub-threshold valley: take global minimum; low clarity gates it.
            tau = (tauMin..tauMax).minByOrNull { cmnd[it] } ?: return null
            if (cmnd[tau] > 0.45f) return null
        }
        // Parabolic interpolation around the minimum.
        val shift = if (tau > 0 && tau < tauMax) {
            val a = cmnd[tau - 1].toDouble(); val b = cmnd[tau].toDouble(); val c = cmnd[tau + 1].toDouble()
            val denom = a + c - 2 * b
            if (abs(denom) > 1e-9) 0.5 * (a - c) / denom else 0.0
        } else 0.0
        val refinedTau = tau + shift
        if (refinedTau <= 0) return null
        val freq = sr.toDouble() / refinedTau
        if (freq < 40.0 || freq > 2000.0) return null
        val clarity = (1.0 - cmnd[tau]).coerceIn(0.0, 1.0)
        if (clarity < 0.55) return null
        return YinResult(freq, clarity, 0.0)
    }

    private fun autocorrelation(s: FloatArray, tauMin: Int, tauMax: Int, sr: Int): YinResult? {
        val n = s.size
        var bestTau = -1; var bestVal = Double.MIN_VALUE
        for (tau in tauMin..tauMax) {
            var sum = 0.0
            for (j in 0 until n - tau) sum += s[j] * s[j + tau]
            if (sum > bestVal) { bestVal = sum; bestTau = tau }
        }
        if (bestTau <= 0) return null
        val norm = sqrt(s.sumOf { (it * it).toDouble() }.let { if (it == 0.0) 1.0 else it })
        val clarity = (bestVal / norm).coerceIn(0.0, 1.0)
        if (clarity < 0.5) return null
        val freq = sr.toDouble() / bestTau
        return YinResult(freq, clarity, 0.0)
    }

    fun centsOffset(freq: Double, targetFreq: Double): Double =
        1200.0 * log(freq / targetFreq) / log(2.0)
}
