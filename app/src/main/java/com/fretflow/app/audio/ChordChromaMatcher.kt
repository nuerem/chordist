package com.fretflow.app.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-math chord recognition for the importer (Mode A).
 * Input is a 12-bin chroma vector (C..B). Matching uses cosine similarity
 * against quality templates with a penalty for energy outside the chord so
 * passing tones do not fake a match. No Android dependencies: unit-testable.
 */
object ChordChromaMatcher {

    data class Match(val rootPitchClass: Int, val quality: String, val chordName: String, val score: Float)

    val NOTE_NAMES = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")

    /** quality key -> semitone intervals from root (pitch-class set). */
    val QUALITY_INTERVALS: Map<String, IntArray> = mapOf(
        "maj" to intArrayOf(0, 4, 7),
        "min" to intArrayOf(0, 3, 7),
        "7" to intArrayOf(0, 4, 7, 10),
        "maj7" to intArrayOf(0, 4, 7, 11),
        "m7" to intArrayOf(0, 3, 7, 10),
        "m7b5" to intArrayOf(0, 3, 6, 10),
        "dim" to intArrayOf(0, 3, 6),
        "dim7" to intArrayOf(0, 3, 6, 9),
        "aug" to intArrayOf(0, 4, 8),
        "sus2" to intArrayOf(0, 2, 7),
        "sus4" to intArrayOf(0, 5, 7),
        "7sus4" to intArrayOf(0, 5, 7, 10),
        "6" to intArrayOf(0, 4, 7, 9),
        "m6" to intArrayOf(0, 3, 7, 9),
        "9" to intArrayOf(0, 4, 7, 10, 2),
        "add9" to intArrayOf(0, 4, 7, 2),
        "5" to intArrayOf(0, 7),
    )

    fun suffixFor(quality: String): String = when (quality) {
        "maj" -> ""
        "min" -> "m"
        else -> quality
    }

    fun chordName(rootPitchClass: Int, quality: String): String =
        NOTE_NAMES[((rootPitchClass % 12) + 12) % 12] + suffixFor(quality)

    /**
     * @param chroma 12 values (any scale; normalized internally)
     * @param bassPitchClass optional detected bass note (-1 = unknown)
     * @return best match, or null when the frame is too quiet/ambiguous
     */
    fun match(chroma: DoubleArray, bassPitchClass: Int = -1): Match? {
        if (chroma.size != 12) return null
        var energy = 0.0
        for (v in chroma) energy += v * v
        if (energy < 1e-9) return null
        val norm = sqrt(energy)
        val c = DoubleArray(12) { chroma[it] / norm }

        var best: Match? = null
        for (root in 0..11) {
            for ((quality, intervals) in QUALITY_INTERVALS) {
                val template = DoubleArray(12)
                for (iv in intervals) template[(root + iv) % 12] = 1.0
                val tNorm = sqrt(template.sumOf { it * it })
                var dot = 0.0
                var inside = 0.0
                for (i in 0..11) {
                    dot += c[i] * template[i] / tNorm
                    if (template[i] > 0) inside += c[i] * c[i]
                }
                // Reward energy concentrated in the chord; penalize sprawl.
                var score = (dot * 0.72 + inside * 0.28).toFloat()
                // Root must be present and reasonably strong.
                if (c[root] < 0.08) score -= 0.25f
                // Bass agreement is a strong tiebreaker (first inversion etc.).
                if (bassPitchClass in 0..11) {
                    val rel = ((bassPitchClass - root) % 12 + 12) % 12
                    if (rel == 0) score += 0.06f
                    else if (intervals.contains(rel)) score += 0.02f
                    else score -= 0.05f
                }
                // Prefer simpler chords on ties (Occam): tiny penalty per note.
                score -= intervals.size * 0.004f
                if (best == null || score > best.score) {
                    best = Match(root, quality, chordName(root, quality), score)
                }
            }
        }
        return if (best != null && best.score > 0.42f) best else null
    }

    /**
     * Estimates tempo (BPM) from an onset envelope sampled at [frameRate] Hz
     * via autocorrelation over the 50..180 BPM range. Returns 0 when no
     * confident periodicity exists.
     */
    fun estimateBpm(onsetEnvelope: DoubleArray, frameRate: Double): Int {
        if (onsetEnvelope.size < 64 || frameRate <= 0) return 0
        val mean = onsetEnvelope.average()
        val x = DoubleArray(onsetEnvelope.size) { onsetEnvelope[it] - mean }
        var energy = 0.0
        for (v in x) energy += v * v
        if (energy < 1e-9) return 0
        var bestLag = -1
        var bestScore = -1.0
        val minLag = (60.0 / 180.0 * frameRate).toInt().coerceAtLeast(2)
        val maxLag = (60.0 / 50.0 * frameRate).toInt().coerceAtMost(x.size - 1)
        for (lag in minLag..maxLag) {
            var acc = 0.0
            for (i in 0 until x.size - lag) acc += x[i] * x[i + lag]
            val normalized = acc / (energy - acc * 0.0 + 1e-9) // raw autocorr is fine for ranking
            if (normalized > bestScore) { bestScore = normalized; bestLag = lag }
        }
        if (bestLag <= 0) return 0
        val bpm = 60.0 * frameRate / bestLag
        // Fold into 70..160 by octave correction when the raw estimate is extreme.
        var folded = bpm
        while (folded < 70) folded *= 2
        while (folded > 170) folded /= 2
        return folded.toInt().coerceIn(40, 200)
    }

    /** Builds a Hann window of the given size. */
    fun hann(size: Int): DoubleArray = DoubleArray(size) { i ->
        0.5 - 0.5 * cos(2 * PI * i / (size - 1).coerceAtLeast(1))
    }

    /** Single-bin Goertzel magnitude for [freq] at sample rate [sampleRate]. */
    fun goertzel(samples: DoubleArray, freq: Double, sampleRate: Int): Double {
        if (samples.isEmpty() || freq <= 0) return 0.0
        val w = 2 * PI * freq / sampleRate
        val coeff = 2 * cos(w)
        var s0 = 0.0; var s1 = 0.0; var s2 = 0.0
        for (v in samples) {
            s0 = v + coeff * s1 - s2
            s2 = s1; s1 = s0
        }
        val power = s1 * s1 + s2 * s2 - coeff * s1 * s2
        return sqrt(maxOf(0.0, power))
    }

    /** Chroma for one window: sums Goertzel magnitudes per pitch class over
     *  the guitar-relevant range (E2..E6 fundamentals + first harmonics). */
    fun chroma(samples: DoubleArray, sampleRate: Int): DoubleArray {
        val out = DoubleArray(12)
        for (midi in 40..88) {
            val freq = 440.0 * Math.pow(2.0, (midi - 69) / 12.0)
            val mag = goertzel(samples, freq, sampleRate)
            val pc = ((midi % 12) + 12) % 12
            out[pc] += mag
        }
        // Gentle octave compression keeps power chords from dominating.
        for (i in 0..11) out[i] = sqrt(out[i])
        return out
    }

    /** Common open-position shapes used to render Mode A results as alphaTex. */
    val COMMON_FRETS: Map<String, List<Int>> = mapOf(
        "E" to listOf(0, 2, 2, 1, 0, 0), "Em" to listOf(0, 2, 2, 0, 0, 0),
        "A" to listOf(-1, 0, 2, 2, 2, 0), "Am" to listOf(-1, 0, 2, 2, 1, 0),
        "D" to listOf(-1, -1, 0, 2, 3, 2), "Dm" to listOf(-1, -1, 0, 2, 3, 1),
        "G" to listOf(3, 2, 0, 0, 0, 3), "C" to listOf(-1, 3, 2, 0, 1, 0),
        "F" to listOf(1, 3, 3, 2, 1, 1), "A7" to listOf(-1, 0, 2, 0, 2, 0),
        "E7" to listOf(0, 2, 0, 1, 0, 0), "D7" to listOf(-1, -1, 0, 2, 1, 2),
        "B7" to listOf(-1, 2, 1, 2, 0, 2), "G7" to listOf(3, 2, 0, 0, 0, 1),
        "Dsus4" to listOf(-1, -1, 0, 2, 3, 3), "Asus2" to listOf(-1, 0, 2, 2, 0, 0),
        "Asus4" to listOf(-1, 0, 2, 2, 3, 0), "Cadd9" to listOf(-1, 3, 2, 0, 3, 3),
        "G/B" to listOf(-1, 2, 0, 0, 0, 3), "Bm" to listOf(-1, 2, 4, 4, 3, 2),
        "F#m" to listOf(2, 4, 4, 2, 2, 2), "Cmaj7" to listOf(-1, 3, 2, 0, 0, 0),
        "Am7" to listOf(-1, 0, 2, 0, 1, 0), "Em7" to listOf(0, 2, 0, 0, 0, 0),
    )

    /** alphaTex chord token "(f.s f.s ...)" for a chord name; alphaTab
     *  string numbering is 6=low E .. 1=high E. Unknown chords fall back to
     *  a root power shape built from the parsed root pitch class. */
    fun alphaTexChord(chordName: String): String {
        val frets = COMMON_FRETS[chordName] ?: powerShape(chordName)
        val parts = frets.mapIndexed { idx, fret ->
            val stringNo = 6 - idx
            if (fret < 0) "x.$stringNo" else "$fret.$stringNo"
        }
        return "(" + parts.joinToString(" ") + ")"
    }

    private fun powerShape(chordName: String): List<Int> {
        // Parse root letter + accidental to pick a one-finger power grip.
        val roots = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
        val first = chordName.firstOrNull()?.uppercaseChar() ?: return listOf(0, 2, 2, 0, 0, 0)
        var pc = roots[first] ?: return listOf(0, 2, 2, 0, 0, 0)
        if (chordName.length > 1 && chordName[1] == '#') pc += 1
        if (chordName.length > 1 && chordName[1] == 'b') pc -= 1
        pc = ((pc % 12) + 12) % 12
        // Open E-string root positions: E=4 -> fret0, F=5 -> fret1, F#=6 -> 2 ...
        val fret = ((pc - 4) % 12 + 12) % 12
        return if (fret <= 7) {
            listOf(fret, fret + 2, fret + 2, fret, -1, -1).let { shape ->
                // Keep within first position for readability.
                if (shape.any { it > 9 }) listOf(0, 2, 2, 0, 0, 0) else shape
            }
        } else listOf(0, 2, 2, 0, 0, 0)
    }
}
