package com.fretflow.app.core.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View

/** Central haptics: consistent ticks for fret taps, beats, tuner lock-on. */
class Haptics(private val context: Context) {
    var enabled: Boolean = true

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // String lookup: referencing the API-31 VibratorManager class from
            // code that also runs on API 26-30 can trip class verification.
            val manager = context.getSystemService("vibrator_manager")
            runCatching {
                manager?.javaClass?.getMethod("getDefaultVibrator")?.invoke(manager) as? Vibrator
            }.getOrNull()
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun tick(view: View? = null) {
        if (!enabled) return
        view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        vibrator?.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun beat(accented: Boolean) {
        if (!enabled) return
        vibrator?.vibrate(VibrationEffect.createOneShot(if (accented) 26L else 12L, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun lockOn() {
        if (!enabled) return
        val timings = longArrayOf(0, 18, 40, 18)
        vibrator?.vibrate(VibrationEffect.createWaveform(timings, -1))
    }

    fun success() {
        if (!enabled) return
        vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 25, 60, 25, 60, 40), -1))
    }
}

object TimeFormat {
    fun minutesLabel(minutes: Int): String = when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} hr"
        else -> "${minutes / 60} hr ${minutes % 60} min"
    }
    fun durationLabel(seconds: Int): String {
        val m = seconds / 60; val s = seconds % 60
        return if (m > 0) "$m:${s.toString().padStart(2, '0')}" else "${s}s"
    }
    fun bpmLabel(bpm: Int): String = "$bpm BPM"
    fun centsLabel(cents: Double): String {
        val v = Math.round(cents).toInt()
        return when {
            v == 0 -> "0 cents"
            v > 0 -> "+$v cents"
            else -> "$v cents"
        }
    }
    /** Tabular-nums font feature string for Compose TextStyle. */
    const val TABULAR = "tnum"
}

/** Pitch maths shared by tuner, pitch detector and synth fallback. */
object PitchMath {
    const val A4_FREQ = 440.0
    fun freqToCentsFromA4(freq: Double): Double =
        1200.0 * Math.log(freq / A4_FREQ) / Math.log(2.0)
    fun nearestString(freq: Double, tuningMidi: List<Int>): Int {
        if (freq <= 0) return -1
        var best = -1; var bestDist = Double.MAX_VALUE
        tuningMidi.forEachIndexed { idx, midi ->
            val target = MusicTheoryFreq.freqForMidi(midi)
            val d = Math.abs(1200.0 * Math.log(freq / target) / Math.log(2.0))
            if (d < bestDist) { bestDist = d; best = idx }
        }
        return best
    }
}

object MusicTheoryFreq {
    fun freqForMidi(midi: Int): Double = 440.0 * Math.pow(2.0, (midi - 69) / 12.0)
}

/** Main-thread dispatcher without coroutines-android: posts to the UI looper. */
class MainHandlerDispatcher : kotlinx.coroutines.CoroutineDispatcher() {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) block.run()
        else handler.post(block)
    }
    override fun toString(): String = "FretFlowMainDispatcher"
}
