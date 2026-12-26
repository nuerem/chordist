package com.fretflow.app.domain.model

/** Core domain models. Frets/fingers arrays are indexed low-E (idx 0) .. high-e (idx 5). */

data class Voicing(
    val label: String,
    val frets: List<Int>,
    val fingers: List<Int>,
    val barreFret: Int = 0,
    val barreFromString: Int = -1,
    val barreToString: Int = -1,
    val notes: List<String?> = emptyList(),
    val intervals: List<String> = emptyList(),
) {
    val primaryFinger: Int get() = fingers.firstOrNull { it in 1..4 } ?: 1
}

data class Chord(
    val id: String,
    val name: String,
    val root: String,
    val quality: String,
    val suffix: String,
    val category: String,
    val difficulty: Int,
    val tip: String,
    val voicings: List<Voicing>,
    val notes: List<String> = emptyList(),
) {
    val primary: Voicing get() = voicings.first()
}

data class ScaleBoxNote(val string: Int, val fret: Int, val degree: String)
data class ScaleBox(val name: String, val anchorFret: Int, val notes: List<ScaleBoxNote>)
data class GuitarScale(
    val id: String,
    val name: String,
    val root: String,
    val type: String,
    val intervals: List<String>,
    val pitchClasses: List<Int>,
    val boxes: List<ScaleBox>,
    val tip: String,
)

data class LessonDrill(
    val type: String = "",
    val chordId: String = "",
    val patternId: String = "",
    val scaleId: String = "",
    val camera: String = "player",
)
data class LessonStep(
    val title: String,
    val body: String,
    val minutes: Int,
    val drill: LessonDrill? = null,
)
data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val answerIndex: Int,
    val explanation: String,
)
data class Lesson(
    val id: String,
    val title: String,
    val module: String,
    val minutes: Int,
    val xp: Int,
    val difficulty: Int,
    val summary: String,
    val chordRefs: List<String>,
    val steps: List<LessonStep>,
    val quiz: List<QuizQuestion>,
)

data class ProgressionBar(val chord: String, val beats: Int = 4, val strumPatternId: String = "island")
data class Progression(
    val id: String,
    val title: String,
    val genre: String,
    val defaultBpm: Int,
    val difficulty: Int,
    val description: String,
    val bars: List<ProgressionBar>,
    val custom: Boolean = false,
)

data class StrumStep(val slot: Int, val hit: String)
data class StrumPattern(val id: String, val name: String, val description: String, val steps: List<StrumStep>) {
    fun hitAt(slot: Int): String = steps.firstOrNull { it.slot == slot % 16 }?.hit ?: "."
}

data class Tuning(
    val id: String,
    val name: String,
    val description: String,
    val openMidi: List<Int>, // low -> high
) {
    val openNoteNames: List<String> get() = openMidi.map { MusicTheory.midiToName(it) }
}

object MusicTheory {
    val NOTE_NAMES = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    val STANDARD_TUNING_MIDI = listOf(40, 45, 50, 55, 59, 64)

    fun midiToName(midi: Int): String = NOTE_NAMES[((midi % 12) + 12) % 12]
    fun midiToFreq(midi: Int): Double = 440.0 * Math.pow(2.0, (midi - 69) / 12.0)
    fun freqToMidi(freq: Double): Double = 69.0 + 12.0 * Math.log(freq / 440.0) / Math.log(2.0)
    fun centsBetween(freq: Double, targetFreq: Double): Double {
        if (freq <= 0 || targetFreq <= 0) return 0.0
        return 1200.0 * Math.log(freq / targetFreq) / Math.log(2.0)
    }
    fun degreeLabel(semitonesFromRoot: Int): String = when (((semitonesFromRoot % 12) + 12) % 12) {
        0 -> "1"; 2 -> "9"; 3 -> "b3"; 4 -> "3"; 5 -> "4"; 6 -> "b5"
        7 -> "5"; 8 -> "#5"; 10 -> "b7"; 11 -> "7"; else -> "?"
    }
    fun noteAt(stringIdx: Int, fret: Int, tuningMidi: List<Int> = STANDARD_TUNING_MIDI): String? {
        if (fret < 0) return null
        return midiToName(tuningMidi[stringIdx] + fret)
    }
    fun pitchClassAt(stringIdx: Int, fret: Int, tuningMidi: List<Int> = STANDARD_TUNING_MIDI): Int =
        ((tuningMidi[stringIdx] + fret) % 12 + 12) % 12

    fun degreesFor(frets: List<Int>, rootPitchClass: Int, tuningMidi: List<Int> = STANDARD_TUNING_MIDI): List<String> =
        frets.mapIndexed { idx, f -> if (f < 0) "x" else degreeLabel(pitchClassAt(idx, f, tuningMidi) - rootPitchClass) }

    fun rootPitchClass(rootName: String): Int {
        val parsed = parseRoot(rootName)
        return parsed?.first ?: 0
    }

    /** Parses "C#", "Bb", "F#m7" style roots. Returns pitch class + consumed length. */
    fun parseRoot(text: String): Pair<Int, Int>? {
        if (text.isEmpty()) return null
        val base = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)[text[0].uppercaseChar()] ?: return null
        var pc = base; var len = 1
        if (text.length > 1 && text[1] == '#') { pc += 1; len = 2 }
        else if (text.length > 1 && text[1] == 'b') { pc -= 1; len = 2 }
        return ((pc % 12) + 12) % 12 to len
    }

    val TUNINGS: List<Tuning> = listOf(
        Tuning("standard", "Standard", "E A D G B E - the home tuning every lesson uses.", listOf(40, 45, 50, 55, 59, 64)),
        Tuning("dropd", "Drop D", "Low E down to D: D A D G B E. Power chords become one-finger grips.", listOf(38, 45, 50, 55, 59, 64)),
        Tuning("halfstep", "Half-Step Down", "Eb Ab Db Gb Bb Eb. Keep strings a semitone slack for a darker voice.", listOf(39, 44, 49, 54, 58, 63)),
        Tuning("openg", "Open G", "D G D G B D: strum one finger across everything for instant open-G blues.", listOf(38, 43, 50, 55, 59, 62)),
        Tuning("opend", "Open D", "D A D F# A D: the slide player's favourite, sweet lap-steel chords.", listOf(38, 45, 50, 54, 57, 62)),
        Tuning("dadgad", "DADGAD", "Suspended, Celtic colours: fingerpicked epics live here.", listOf(38, 45, 50, 55, 57, 62)),
    )
}

enum class CameraView(val label: String) {
    PLAYER("Player"), FRONT("Front"), MACRO_NUT("Macro Nut"), ORBIT("Orbit");
    companion object {
        fun fromWire(s: String?): CameraView = when (s) {
            "front" -> FRONT; "macroNut" -> MACRO_NUT; "orbit" -> ORBIT; else -> PLAYER
        }
        fun toWire(v: CameraView): String = when (v) {
            PLAYER -> "player"; FRONT -> "front"; MACRO_NUT -> "macroNut"; ORBIT -> "orbit"
        }
    }
}

enum class HandStyle(val label: String) { FULL("Full hand"), GHOST("Translucent ghost"), MARKERS("Markers only") }
enum class HighlightMode(val label: String) { FINGER("Colour by finger"), NOTE("Colour by note"), INTERVAL("Colour by interval") }
enum class BodyTone(val label: String) { DREADNOUGHT("Warm Dreadnought"), FOLK("Bright Folk"), NYLON("Nylon") }
enum class AppThemeMode(val label: String) { DARK("Studio Dark"), LIGHT("Studio Light"), SYSTEM("Follow system") }
