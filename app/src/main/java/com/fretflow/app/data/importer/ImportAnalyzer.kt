package com.fretflow.app.data.importer

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.fretflow.app.audio.ChordChromaMatcher
import com.fretflow.app.domain.model.ImportAnalysis
import com.fretflow.app.domain.model.ImportSegment
import com.fretflow.app.domain.model.ImportSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * Mode A importer: fully offline analysis of a shared/picked audio or video
 * file. Decodes with MediaExtractor+MediaCodec, resamples to 22050 Hz mono,
 * runs chroma chord recognition per ~93 ms frame, segments runs into chord
 * blocks and estimates tempo from the onset envelope. No network, no keys.
 */
object ImportAnalyzer {

    private const val TARGET_SR = 22050
    private const val WINDOW = 2048
    private const val HOP = 2048
    private const val MAX_SECONDS = 150

    suspend fun analyzeAudio(
        context: Context,
        uri: Uri,
        onProgress: (Float) -> Unit = {},
    ): ImportAnalysis = withContext(Dispatchers.Default) {
        try {
            val pcm = decodeToMonoPcm(context, uri, onProgress)
            if (pcm.size < TARGET_SR * 2) {
                return@withContext ImportAnalysis(source = ImportSource.OFFLINE_CHROMA,
                    error = "Audio too short or could not be decoded. Try a music video or MP3 with clear guitar.")
            }
            val frameRate = TARGET_SR.toDouble() / HOP
            val frameCount = (pcm.size - WINDOW) / HOP + 1
            val hann = ChordChromaMatcher.hann(WINDOW)
            val frameChords = arrayOfNulls<ChordChromaMatcher.Match>(frameCount)
            val onset = DoubleArray(frameCount)
            var prevChroma: DoubleArray? = null
            var prevEnergy = 0.0
            val totalForProgress = frameCount.coerceAtLeast(1)
            for (i in 0 until frameCount) {
                currentCoroutineContext().ensureActive()
                val start = i * HOP
                val buf = DoubleArray(WINDOW)
                var energy = 0.0
                for (j in 0 until WINDOW) {
                    val v = pcm[start + j].toDouble() / 32768.0
                    buf[j] = v * hann[j]
                    energy += v * v
                }
                val chroma = ChordChromaMatcher.chroma(buf, TARGET_SR)
                frameChords[i] = ChordChromaMatcher.match(chroma)
                // Spectral-flux style onset: chroma movement + energy jump.
                var flux = 0.0
                prevChroma?.let { pc ->
                    for (k in 0..11) flux += abs(chroma[k] - pc[k])
                }
                onset[i] = flux + maxOf(0.0, energy - prevEnergy) * 8.0
                prevChroma = chroma
                prevEnergy = energy
                if (i % 40 == 0) onProgress(i.toFloat() / totalForProgress)
            }
            onProgress(1f)
            val bpm = ChordChromaMatcher.estimateBpm(onset, frameRate)
            val segments = segmentFrames(frameChords, frameRate, pcm.size.toDouble() / TARGET_SR)
            ImportAnalysis(
                title = "Imported lesson (offline analysis)",
                bpm = bpm,
                durationSec = (pcm.size.toDouble() / TARGET_SR).toFloat(),
                segments = segments,
                source = ImportSource.OFFLINE_CHROMA,
                error = if (segments.isEmpty()) "No clear chord progression detected - the recording may be too noisy. Mode C manual tagging still works." else null,
            )
        } catch (e: Exception) {
            ImportAnalysis(source = ImportSource.OFFLINE_CHROMA, error = "Analysis failed: ${e.message ?: "decode error"}")
        }
    }

    private fun segmentFrames(
        frames: Array<ChordChromaMatcher.Match?>,
        frameRate: Double,
        durationSec: Double,
    ): List<ImportSegment> {
        // Median filter (by chord name) to kill single-frame flicker.
        val names = frames.map { it?.chordName }
        val smoothed = names.mapIndexed { i, _ ->
            val window = (-2..2).mapNotNull { names.getOrNull(i + it) }
            window.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        }
        val scores = frames.map { it?.score ?: 0f }
        val raw = mutableListOf<ImportSegment>()
        var runStart = 0
        var runName: String? = smoothed.firstOrNull()
        var scoreSum = 0.0
        var scoreCount = 0
        fun closeRun(endExclusive: Int) {
            val name = runName ?: return
            val startSec = (runStart / frameRate).toFloat()
            val endSec = (endExclusive / frameRate).toFloat().coerceAtMost(durationSec.toFloat())
            val conf = if (scoreCount > 0) (scoreSum / scoreCount).toFloat() else 0f
            raw += ImportSegment(startSec, endSec, name, conf)
        }
        for (i in names.indices) {
            val n = smoothed[i]
            if (n == runName) {
                scoreSum += scores[i]; scoreCount++
                continue
            }
            closeRun(i)
            runStart = i; runName = n; scoreSum = scores[i].toDouble(); scoreCount = 1
        }
        closeRun(names.size)

        // Drop null runs, merge tiny gaps, absorb sub-0.5s fragments.
        val kept = raw.filter { it.chordName.isNotBlank() && it.endSec > it.startSec }
        val merged = mutableListOf<ImportSegment>()
        for (seg in kept) {
            val last = merged.lastOrNull()
            if (last != null && last.chordName == seg.chordName && seg.startSec - last.endSec < 0.45f) {
                merged[merged.lastIndex] = last.copy(endSec = seg.endSec, confidence = maxOf(last.confidence, seg.confidence))
            } else {
                merged += seg
            }
        }
        val result = mutableListOf<ImportSegment>()
        for (seg in merged) {
            if (seg.endSec - seg.startSec < 0.5f && result.isNotEmpty()) {
                val prev = result.last()
                result[result.lastIndex] = prev.copy(endSec = seg.endSec)
            } else {
                result += seg
            }
        }
        // Cap at 48 segments by folding the shortest into its neighbours.
        val capped = result.toMutableList()
        while (capped.size > 48) {
            var shortest = 0
            var shortestLen = Float.MAX_VALUE
            capped.forEachIndexed { idx, s ->
                val len = s.endSec - s.startSec
                if (len < shortestLen) { shortestLen = len; shortest = idx }
            }
            val victim = capped.removeAt(shortest)
            if (shortest > 0) {
                val prev = capped[shortest - 1]
                capped[shortest - 1] = prev.copy(endSec = victim.endSec)
            } else if (capped.isNotEmpty()) {
                capped[0] = capped[0].copy(startSec = victim.startSec)
            }
        }
        return capped
    }

    /** Renders an analysis as a playable alphaTex practice track. */
    fun toAlphaTex(analysis: ImportAnalysis): String {
        val bpm = analysis.bpm.coerceIn(50, 180).takeIf { it > 0 } ?: 80
        val sb = StringBuilder()
        sb.append("\\title \"").append(analysis.title.replace("\"", "'")).append("\"\n")
        sb.append("\\tempo ").append(bpm).append("\n.\n")
        val segs = analysis.segments.ifEmpty { listOf(ImportSegment(0f, 4f, "Em")) }
        segs.take(48).forEach { seg ->
            val bars = maxOf(1, ((seg.endSec - seg.startSec) / (240f / bpm)).toInt())
            val token = ChordChromaMatcher.alphaTexChord(seg.chordName)
            repeat(bars) {
                sb.append(":4 ").append(token).append(' ').append(token).append(' ')
                    .append(token).append(' ').append(token).append('\n')
            }
        }
        return sb.toString()
    }

    /** Copies an arbitrary content/file URI into the app cache for analysis. */
    suspend fun copyUriToCache(context: Context, uri: Uri, name: String): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "imports").apply { mkdirs() }
            val out = File(dir, name)
            context.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { input.copyTo(it) }
            } ?: return@runCatching null
            out
        }.getOrNull()
    }

    // ------------------------------------------------------------------ decode
    private fun decodeToMonoPcm(context: Context, uri: Uri, onProgress: (Float) -> Unit): ShortArray {
        val extractor = MediaExtractor()
        val chunks = mutableListOf<ShortArray>()
        var inputSr = TARGET_SR
        var inputChannels = 1
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            var mime: String? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val m = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (m.startsWith("audio/")) { audioTrack = i; mime = m; break }
            }
            if (audioTrack < 0) throw IllegalArgumentException("No audio track found in this file")
            extractor.selectTrack(audioTrack)
            val format = extractor.getTrackFormat(audioTrack)
            inputSr = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            inputChannels = runCatching { format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(1).coerceIn(1, 2)
            val codec = MediaCodec.createDecoderByType(mime!!)
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            val maxFrames = TARGET_SR * MAX_SECONDS
            var done = false
            var inputDone = false
            val decoded = mutableListOf<Short>()
            while (!done) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)!!
                        val size = extractor.readSampleData(inBuf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                if (outIndex >= 0) {
                    val outBuf = codec.getOutputBuffer(outIndex)!!
                    val bytes = ByteArray(info.size)
                    outBuf.position(info.offset); outBuf.limit(info.offset + info.size)
                    outBuf.get(bytes)
                    var p = 0
                    while (p + 1 < bytes.size) {
                        val lo = bytes[p].toInt() and 0xFF
                        val hi = bytes[p + 1].toInt()
                        val sample = ((hi shl 8) or lo).toShort()
                        decoded += sample
                        p += 2
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (decoded.size / inputChannels > maxFrames * 2) done = true
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    // Format already captured from extractor; continue.
                } else if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                    done = true
                }
                if (decoded.size / inputChannels > maxFrames) done = true
            }
            codec.stop(); codec.release()
            // Downmix to mono, then linear-resample to TARGET_SR.
            val mono = ShortArray(decoded.size / inputChannels)
            for (i in mono.indices) {
                var sum = 0
                for (c in 0 until inputChannels) sum += decoded[i * inputChannels + c].toInt()
                mono[i] = (sum / inputChannels).toShort()
            }
            if (inputSr == TARGET_SR) return mono.take(maxFrames).toShortArray()
            val ratio = inputSr.toDouble() / TARGET_SR
            val outSize = minOf(maxFrames, (mono.size / ratio).toInt())
            val out = ShortArray(outSize)
            for (i in 0 until outSize) {
                val pos = i * ratio
                val lo = pos.toInt().coerceIn(0, mono.lastIndex)
                val hi = minOf(lo + 1, mono.lastIndex)
                val frac = (pos - lo).toFloat()
                out[i] = (mono[lo] * (1 - frac) + mono[hi] * frac).toInt().toShort()
            }
            return out
        } finally {
            extractor.release()
        }
    }
}
