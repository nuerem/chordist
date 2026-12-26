package com.fretflow.app.data.repository

import android.content.Context
import com.fretflow.app.data.local.FretFlowDatabase
import com.fretflow.app.domain.model.Chord
import com.fretflow.app.domain.model.GuitarScale
import com.fretflow.app.domain.model.Lesson
import com.fretflow.app.domain.model.Progression
import com.fretflow.app.domain.model.StrumPattern
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Loads the bundled offline JSON datasets from assets (no network, ever). */
class AssetJsonLoader(private val context: Context) {
    private val cache = mutableMapOf<String, String>()

    suspend fun text(assetPath: String): String = withContext(Dispatchers.IO) {
        synchronized(cache) { cache[assetPath]?.let { return@withContext it } }
        val s = context.assets.open(assetPath).bufferedReader().use { it.readText() }
        synchronized(cache) { cache[assetPath] = s }
        s
    }

    suspend fun chords(): List<Chord> = withContext(Dispatchers.Default) {
        val arr = JSONArray(text("data/chords.json"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val vs = o.getJSONArray("voicings")
            val voicings = (0 until vs.length()).map { j ->
                val v = vs.getJSONObject(j)
                com.fretflow.app.domain.model.Voicing(
                    label = v.getString("label"),
                    frets = v.getJSONArray("frets").toIntList(),
                    fingers = v.getJSONArray("fingers").toIntList(),
                    barreFret = v.optInt("barreFret", 0),
                    barreFromString = v.optInt("barreFromString", -1),
                    barreToString = v.optInt("barreToString", -1),
                    notes = v.optJSONArray("notes")?.toNullableStringList() ?: emptyList(),
                    intervals = v.optJSONArray("intervals")?.toStringList() ?: emptyList(),
                )
            }
            Chord(
                id = o.getString("id"), name = o.getString("name"), root = o.getString("root"),
                quality = o.getString("quality"), suffix = o.optString("suffix"),
                category = o.getString("category"), difficulty = o.getInt("difficulty"),
                tip = o.getString("tip"), voicings = voicings,
                notes = o.optJSONArray("notes")?.toStringList() ?: emptyList(),
            )
        }
    }

    suspend fun scales(): List<GuitarScale> = withContext(Dispatchers.Default) {
        val arr = JSONArray(text("data/scales.json"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val boxesArr = o.optJSONArray("boxes") ?: JSONArray()
            val boxes = (0 until boxesArr.length()).map { j ->
                val b = boxesArr.getJSONObject(j)
                val notesArr = b.getJSONArray("notes")
                val notes = (0 until notesArr.length()).map { k ->
                    val n = notesArr.getJSONObject(k)
                    com.fretflow.app.domain.model.ScaleBoxNote(n.getInt("string"), n.getInt("fret"), n.optString("degree"))
                }
                com.fretflow.app.domain.model.ScaleBox(b.getString("name"), b.optInt("anchorFret"), notes)
            }
            GuitarScale(
                id = o.getString("id"), name = o.getString("name"), root = o.getString("root"),
                type = o.getString("type"),
                intervals = o.optJSONArray("intervals")?.toStringList() ?: emptyList(),
                pitchClasses = o.optJSONArray("pitchClasses")?.toIntList() ?: emptyList(),
                boxes = boxes, tip = o.optString("tip"),
            )
        }
    }

    suspend fun lessons(): List<Lesson> = withContext(Dispatchers.Default) {
        val arr = JSONArray(text("data/lessons.json"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val stepsArr = o.getJSONArray("steps")
            val steps = (0 until stepsArr.length()).map { j ->
                val s = stepsArr.getJSONObject(j)
                val drill = s.optJSONObject("drill")?.let { d ->
                    com.fretflow.app.domain.model.LessonDrill(
                        type = d.optString("type"), chordId = d.optString("chordId"),
                        patternId = d.optString("patternId"), scaleId = d.optString("scaleId"),
                        camera = d.optString("camera", "player"),
                    )
                }
                com.fretflow.app.domain.model.LessonStep(s.getString("title"), s.getString("body"), s.optInt("minutes", 2), drill)
            }
            val quizArr = o.optJSONArray("quiz") ?: JSONArray()
            val quiz = (0 until quizArr.length()).map { j ->
                val q = quizArr.getJSONObject(j)
                com.fretflow.app.domain.model.QuizQuestion(
                    q.getString("question"),
                    q.getJSONArray("options").toStringList(),
                    q.getInt("answerIndex"), q.optString("explanation"),
                )
            }
            Lesson(
                id = o.getString("id"), title = o.getString("title"), module = o.getString("module"),
                minutes = o.getInt("minutes"), xp = o.getInt("xp"), difficulty = o.getInt("difficulty"),
                summary = o.getString("summary"),
                chordRefs = o.optJSONArray("chordRefs")?.toStringList() ?: emptyList(),
                steps = steps, quiz = quiz,
            )
        }
    }

    suspend fun progressions(): List<Progression> = withContext(Dispatchers.Default) {
        val arr = JSONArray(text("data/progressions.json"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val barsArr = o.getJSONArray("bars")
            val bars = (0 until barsArr.length()).map { j ->
                val b = barsArr.getJSONObject(j)
                com.fretflow.app.domain.model.ProgressionBar(
                    b.getString("chord"), b.optInt("beats", 4), b.optString("strumPatternId", "island"),
                )
            }
            Progression(
                id = o.getString("id"), title = o.getString("title"), genre = o.getString("genre"),
                defaultBpm = o.getInt("defaultBpm"), difficulty = o.getInt("difficulty"),
                description = o.getString("description"), bars = bars,
            )
        }
    }

    suspend fun strumPatterns(): List<StrumPattern> = withContext(Dispatchers.Default) {
        val arr = JSONArray(text("data/strum_patterns.json"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val stepsArr = o.getJSONArray("steps")
            val steps = (0 until stepsArr.length()).map { j ->
                val s = stepsArr.getJSONObject(j)
                com.fretflow.app.domain.model.StrumStep(s.getInt("slot"), s.getString("hit"))
            }
            StrumPattern(o.getString("id"), o.getString("name"), o.getString("description"), steps)
        }
    }
}

fun JSONArray.toIntList(): List<Int> = (0 until length()).map { getInt(it) }
fun JSONArray.toStringList(): List<String> = (0 until length()).map { getString(it) }
fun JSONArray.toNullableStringList(): List<String?> = (0 until length()).map { if (isNull(it)) null else getString(it) }

class ChordRepository(private val loader: AssetJsonLoader) {
    private var cache: List<Chord>? = null
    suspend fun all(): List<Chord> = cache ?: loader.chords().also { cache = it }
    suspend fun byId(id: String): Chord? = all().firstOrNull { it.id == id }
    suspend fun byName(name: String): Chord? = all().firstOrNull { it.name.equals(name, ignoreCase = true) }
    fun categories(chords: List<Chord>): List<String> =
        listOf("All") + chords.map { it.category }.distinct().sorted()
}

class ScaleRepository(private val loader: AssetJsonLoader) {
    private var cache: List<GuitarScale>? = null
    suspend fun all(): List<GuitarScale> = cache ?: loader.scales().also { cache = it }
    suspend fun byId(id: String): GuitarScale? = all().firstOrNull { it.id == id }
}

class LessonRepository(private val loader: AssetJsonLoader) {
    private var cache: List<Lesson>? = null
    suspend fun all(): List<Lesson> = cache ?: loader.lessons().also { cache = it }
    suspend fun byId(id: String): Lesson? = all().firstOrNull { it.id == id }
    fun modules(lessons: List<Lesson>): List<String> = lessons.map { it.module }.distinct()
}

class SongRepository(private val loader: AssetJsonLoader, private val db: FretFlowDatabase) {
    private var cache: List<Progression>? = null
    suspend fun all(): List<Progression> = cache ?: loader.progressions().also { cache = it }
    suspend fun strumPatterns(): List<StrumPattern> = loader.strumPatterns()
    fun customFlow() = db.libraryDao().customProgressions()
    fun tabsFlow() = db.libraryDao().tabs()
}

class PracticeRepository(private val db: FretFlowDatabase) {
    fun recent(limit: Int = 50) = db.practiceDao().recentSessions(limit)
    fun totalSeconds() = db.practiceDao().totalSeconds()
    fun secondsSince(since: Long) = db.practiceDao().secondsSince(since)
    fun totalXp() = db.practiceDao().totalXp()
    fun chordProgress() = db.progressDao().allChords()
    fun lessonProgress() = db.progressDao().allLessons()
    fun progressionBests() = db.progressDao().allBests()
    suspend fun logSession(kind: String, refId: String, title: String, seconds: Int, bpm: Int = 0, clean: Int = 0, xp: Int = 0) {
        db.practiceDao().insertSession(
            com.fretflow.app.data.local.PracticeSessionEntity(
                startedAtMillis = System.currentTimeMillis(), durationSeconds = seconds,
                kind = kind, referenceId = refId, referenceTitle = title, bpm = bpm,
                cleanChanges = clean, xpEarned = xp,
            )
        )
    }
}
