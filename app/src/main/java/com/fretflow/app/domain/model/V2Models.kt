package com.fretflow.app.domain.model

/** v2.0 domain models: Beginner Songs Library, mega chords, onboarding,
 *  changelog and the importer. Kept separate from v1 Models.kt so the
 *  original surface stays untouched. */

// ---------------------------------------------------------------- songs
data class TempoStage(val stage: Int, val label: String, val bpmFactor: Float)

data class SongBar(val chord: String, val beats: Int = 4)

data class SongSection(val name: String, val bars: List<SongBar>)

data class TransitionTip(val from: String, val to: String, val anchorFinger: Int, val tip: String)

data class BeginnerSong(
    val id: String,
    val title: String,
    val styleNote: String,
    val difficulty: Int, // 1 beginner .. 3 intermediate+
    val targetBpm: Int,
    val starterBpm: Int,
    val capo: Int,
    val strumPatternId: String,
    val coverAsset: String,
    val xp: Int,
    val minutes: Int,
    val progressionLoop: List<String>,
    val sections: List<SongSection>,
    val coaching: List<String>,
    val transitions: List<TransitionTip>,
    val alphaTex: String,
    val tempoStages: List<TempoStage>,
)

// ---------------------------------------------------------------- mega chords
data class MegaVoicing(
    val chordName: String,
    val root: String,
    val quality: String,
    val tuning: String, // standard | dropd | halfstep | openg | dadgad
    val frets: List<Int>,
    val fingers: List<Int>,
    val barreFret: Int = 0,
    val baseFret: Int = 1,
    val capo: Boolean = false,
    val midi: List<Int> = emptyList(),
    val source: String = "chords-db",
) {
    fun toVoicing(label: String = ""): Voicing = Voicing(
        label = label.ifBlank { chordName },
        frets = frets,
        fingers = fingers.ifEmpty { List(6) { 0 } },
        barreFret = barreFret,
        notes = midi.map { MusicTheory.midiToName(it) },
    )
}

data class MegaChordIndex(
    val generatedFrom: String,
    val attribution: String,
    val tunings: List<String>,
    val voicingCount: Int,
    val voicings: List<MegaVoicing>,
)

// ---------------------------------------------------------------- changelog
data class ChangelogRelease(
    val version: String,
    val date: String,
    val codename: String,
    val groups: Map<String, List<String>>, // New Features / Improvements / Bug Fixes / Assets
)

// ---------------------------------------------------------------- onboarding
data class OnboardingOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val artwork: String? = null,
    val skillLevel: String? = null,
    val startLessonId: String? = null,
    val bodyTone: String? = null,
    val leftHanded: Boolean? = null,
    val dailyGoalMinutes: Int? = null,
)

data class OnboardingStep(
    val id: String,
    val title: String,
    val subtitle: String,
    val multiSelect: Boolean,
    val options: List<OnboardingOption>,
)

data class OnboardingScoring(
    val skill: String,
    val firstSongId: String,
    val dailyTargetMinutes: Int,
)

data class OnboardingData(
    val steps: List<OnboardingStep>,
    val scoring: List<OnboardingScoring>,
) {
    fun scoringFor(skill: String): OnboardingScoring? = scoring.firstOrNull { it.skill == skill }
}

// ---------------------------------------------------------------- importer
enum class ImportSource(val label: String) {
    OFFLINE_CHROMA("Offline chord analysis"),
    GEMINI("AI breakdown (your key)"),
    MANUAL("Manual tagging"),
}

data class ImportSegment(
    val startSec: Float,
    val endSec: Float,
    val chordName: String,
    val confidence: Float = 0f,
)

data class ImportAnalysis(
    val title: String = "Imported lesson",
    val bpm: Int = 0,
    val durationSec: Float = 0f,
    val segments: List<ImportSegment> = emptyList(),
    val source: ImportSource = ImportSource.MANUAL,
    val error: String? = null,
)

// ---------------------------------------------------------------- tabs
data class TabSampleInfo(val id: String, val fileName: String, val title: String)

// ---------------------------------------------------------------- embedded roadmap
data class RoadmapWeek(val week: Int, val title: String, val detail: String, val songId: String?)
