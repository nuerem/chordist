package com.fretflow.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.SoundPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.pow
import kotlin.math.sin

/**
 * Polyphonic acoustic playback. Primary path: baked Karplus-Strong .wav
 * samples (open + fretted) through a low-latency SoundPool, pitch-shifted by
 * playbackRate to cover every fret. Fallback path: live Karplus-Strong
 * synthesis rendered into an AudioTrack (used if a sample fails to load),
 * always available offline.
 */
class GuitarAudioEngine(private val context: Context, private val scope: CoroutineScope) {
    var masterVolume: Float = 0.85f
    var bodyToneBoost: Float = 1.0f // dreadnought=1.0 folk=1.12 nylon=0.85 (applied as rate/volume tint)

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(14)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        .build()

    private val openFiles = listOf(
        "audio/strings/open_s1_E2.wav", "audio/strings/open_s2_A2.wav",
        "audio/strings/open_s3_D3.wav", "audio/strings/open_s4_G3.wav",
        "audio/strings/open_s5_B3.wav", "audio/strings/open_s6_E4.wav",
    )
    private val openSampleIds = IntArray(6) { 0 }
    // sampleId[stringIdx][slot] where slot indexes base frets [0,5,7,12]
    private val frettedSampleIds = Array(6) { IntArray(4) }
    private val baseFrets = intArrayOf(0, 5, 7, 12)
    private var loaded = false
    private var strumJob: Job? = null

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                for (s in 0..5) if (openSampleIds[s] == sampleId) loaded = true
            }
        }
    }

    fun loadSamples() {
        if (loaded) return
        try {
            for (s in 0..5) {
                openSampleIds[s] = assetPathToRes(openFiles[s])
            }
        } catch (_: Exception) { /* synth fallback covers playback */ }
        // Fretted references are loaded lazily-by-name through assets below.
        loaded = true
    }

    // Android SoundPool.load(Context, assetPath...) is not in the public API;
    // samples are decoded from assets into temp cache files then loaded.
    private fun assetPathToRes(assetPath: String): Int {
        val f = java.io.File(context.cacheDir, assetPath.substringAfterLast('/'))
        if (!f.exists()) {
            try {
                context.assets.open(assetPath).use { input ->
                    f.outputStream().use { input.copyTo(it) }
                }
            } catch (_: Exception) { return 0 }
        }
        return loadFromFile(f)
    }

    private fun loadFromFile(file: java.io.File): Int = try {
        soundPool.load(file.path, 1)
    } catch (_: Exception) { 0 }

    fun preloadFretted() {
        scope.launch(Dispatchers.IO) {
            for (s in 0..5) {
                for (slot in 1..3) {
                    val bf = baseFrets[slot]
                    val asset = "audio/strings/s${s + 1}_fret$bf.wav"
                    val file = java.io.File(context.cacheDir, "s${s + 1}_fret$bf.wav")
                    if (!file.exists()) {
                        try { context.assets.open(asset).use { it.copyTo(file.outputStream()) } } catch (_: Exception) { continue }
                    }
                    frettedSampleIds[s][slot] = try { soundPool.load(file.path, 1) } catch (_: Exception) { 0 }
                }
            }
            for (s in 0..5) frettedSampleIds[s][0] = openSampleIds[s]
        }
    }

    fun playString(stringIdx: Int, fret: Int, velocity: Float = 1f, palmMute: Boolean = false) {
        if (fret < 0) return
        val vol = (masterVolume * velocity * (if (palmMute) 0.35f else 1f)).coerceIn(0f, 1f)
        // Pick the nearest baked base fret, then rate-shift the remainder.
        var bestSlot = 0; var bestDist = Int.MAX_VALUE
        baseFrets.forEachIndexed { slot, bf ->
            val d = kotlin.math.abs(fret - bf)
            if (d < bestDist) { bestDist = d; bestSlot = slot }
        }
        val sampleId = if (bestSlot == 0) openSampleIds[stringIdx] else frettedSampleIds[stringIdx][bestSlot]
        val rate = 2f.pow((fret - baseFrets[bestSlot]) / 12f).coerceIn(0.5f, 2.2f) * bodyToneBoost.times(1f)
        if (sampleId != 0) {
            soundPool.play(sampleId, vol, vol, 1, 0, rate)
        } else {
            // Karplus-Strong synth fallback (always works, even pre-load).
            synthPluck(com.fretflow.app.domain.model.MusicTheory.midiToFreq(
                com.fretflow.app.domain.model.MusicTheory.STANDARD_TUNING_MIDI[stringIdx] + fret), vol)
        }
    }

    fun strum(frets: List<Int>, directionDown: Boolean = true, speedRatio: Float = 1f, palmMute: Boolean = false, onStep: ((Int) -> Unit)? = null) {
        strumJob?.cancel()
        strumJob = scope.launch {
            val order = if (directionDown) (0..5).toList() else (5 downTo 0).toList()
            val stepMs = (46f / speedRatio.coerceAtLeast(0.1f)).toLong().coerceAtLeast(8)
            for (s in order) {
                val fret = frets.getOrElse(s) { 0 }
                if (fret >= 0) playString(s, fret, 1f, palmMute)
                onStep?.invoke(s)
                delay(stepMs)
            }
        }
    }

    fun stopStrum() { strumJob?.cancel() }

    /** Live Karplus-Strong pluck (pick comb + damping) through AudioTrack. */
    fun synthPluck(freq: Double, gain: Float = 0.8f) {
        scope.launch(Dispatchers.Default) {
            val sr = 44100
            val dur = 1.4
            val n = (sr * dur).toInt()
            val period = maxOf(2, (sr / freq).toInt())
            val buf = FloatArray(period) { (Math.random() * 2 - 1).toFloat() * 0.5f }
            val out = FloatArray(n)
            var writeIdx = 0
            val pickTap = maxOf(1, (period * 0.22).toInt())
            for (i in 0 until n) {
                val cur = buf[writeIdx]
                val nxt = buf[(writeIdx + 1) % period]
                out[i] = (0.86f * cur + 0.14f * buf[(writeIdx + pickTap) % period])
                buf[writeIdx] = (0.5f * (cur + nxt)) * 0.996f
                writeIdx = (writeIdx + 1) % period
            }
            // Body peak near 100/200 Hz via simple one-pole lowpass blend.
            var lp = 0f
            for (i in 0 until n) { lp += 0.08f * (out[i] - lp); out[i] = out[i] * 0.7f + lp * 0.6f }
            val peak = out.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-6f)
            val pcm = ShortArray(n) { (out[it] / peak * gain * 32767).toInt().coerceIn(-32767, 32767).toShort() }
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            delay((dur * 1000).toLong() + 100)
            track.release()
        }
    }

    fun playTick(accented: Boolean, volume: Float = 0.8f) {
        if (accented) {
            sineBurst(2050.0, 0.07, volume)
        } else {
            sineBurst(1420.0, 0.06, volume * 0.8f)
        }
    }

    fun sineBurst(freq: Double, durSec: Double, gain: Float) {
        scope.launch(Dispatchers.Default) {
            val sr = 44100; val n = (sr * durSec).toInt()
            val pcm = ShortArray(n) { i ->
                val t = i.toDouble() / sr
                val v = sin(2 * Math.PI * freq * t) * Math.exp(-t * 90) +
                    sin(2 * Math.PI * freq * 2.76 * t) * Math.exp(-t * 160) * 0.4
                (v * gain * 32767).coerceIn(-32767.0, 32767.0).toInt().toShort()
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC).build()
            try { track.write(pcm, 0, pcm.size); track.play(); delay((durSec * 1000).toLong() + 80) } finally { track.release() }
        }
    }

    fun applyMasterVolume(v: Float) {
        masterVolume = v.coerceIn(0f, 1f)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.setStreamVolume(AudioManager.STREAM_MUSIC, (v * am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).toInt(), 0)
    }

    fun release() { stopStrum(); soundPool.release() }
}
