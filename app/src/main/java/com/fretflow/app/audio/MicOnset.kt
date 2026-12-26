package com.fretflow.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Lightweight microphone onset detector for Wait-For-Me mode: polls RMS
 * energy and fires when a fresh strum-like transient rises above an adaptive
 * threshold. Deliberately separate from the YIN tuner path so both can run
 * without fighting over the mic in different screens.
 */
class MicOnsetDetector {
    private var recorder: AudioRecord? = null
    private var job: Job? = null
    @Volatile var running: Boolean = false
        private set

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope, onOnset: () -> Unit) {
        if (running) return
        val sampleRate = 22050
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC, sampleRate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer, 4096),
            )
        } catch (e: Exception) {
            null
        } ?: return
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { rec.release() }
            return
        }
        recorder = rec
        running = true
        job = scope.launch(Dispatchers.IO) {
            rec.startRecording()
            val buffer = ShortArray(1024)
            var rollingRms = 0.0
            var lastFire = 0L
            while (running) {
                val read = rec.read(buffer, 0, buffer.size)
                if (read > 0) {
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val v = buffer[i].toDouble() / 32768.0
                        sumSq += v * v
                    }
                    val rms = sqrt(sumSq / read)
                    rollingRms = rollingRms * 0.92 + rms * 0.08
                    val now = System.currentTimeMillis()
                    // Fire on a clear transient: well above the rolling floor
                    // and comfortably audible in absolute terms.
                    if (rms > 0.045 && rms > rollingRms * 2.4 && now - lastFire > 260) {
                        lastFire = now
                        launch(Dispatchers.Main) { onOnset() }
                    }
                } else {
                    delay(20)
                }
            }
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
    }

    fun stop() {
        running = false
        job?.cancel()
        job = null
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
    }
}
