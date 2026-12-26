package com.fretflow.app.data.repository

import android.content.Context
import com.fretflow.app.domain.model.BeginnerSong
import com.fretflow.app.domain.model.ChangelogRelease
import com.fretflow.app.domain.model.MegaChordIndex
import com.fretflow.app.domain.model.MegaVoicing
import com.fretflow.app.domain.model.OnboardingData
import com.fretflow.app.domain.model.OnboardingOption
import com.fretflow.app.domain.model.OnboardingScoring
import com.fretflow.app.domain.model.OnboardingStep
import com.fretflow.app.domain.model.SongBar
import com.fretflow.app.domain.model.SongSection
import com.fretflow.app.domain.model.TabSampleInfo
import com.fretflow.app.domain.model.TempoStage
import com.fretflow.app.domain.model.TransitionTip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** v2.0 repositories over the bundled datasets. Parsing lives here so the
 *  screens stay declarative; everything is cached after first load. */

class BeginnerSongRepository(private val loader: AssetJsonLoader) {
    private var cache: List<BeginnerSong>? = null

    suspend fun all(): List<BeginnerSong> {
        cache?.let { return it }
        val songs = withContext(Dispatchers.Default) {
            val arr = JSONArray(loader.text("data/beginner_songs.json"))
            (0 until arr.length()).map { i -> parseSong(arr.getJSONObject(i)) }
        }
        cache = songs
        return songs
    }

    suspend fun byId(id: String): BeginnerSong? = all().firstOrNull { it.id == id }

    private fun parseSong(o: JSONObject): BeginnerSong {
        val stages = o.optJSONArray("tempoStages")?.let { a ->
            (0 until a.length()).map { i ->
                val s = a.getJSONObject(i)
                TempoStage(s.optInt("stage", i + 1), s.optString("label"), s.optDouble("bpmFactor", 1.0).toFloat())
            }
        } ?: emptyList()
        val sections = o.optJSONArray("sections")?.let { a ->
            (0 until a.length()).map { i ->
                val s = a.getJSONObject(i)
                val bars = s.optJSONArray("bars")?.let { b ->
                    (0 until b.length()).map { j ->
                        val bar = b.getJSONObject(j)
                        SongBar(bar.optString("chord"), bar.optInt("beats", 4))
                    }
                } ?: emptyList()
                SongSection(s.optString("name"), bars)
            }
        } ?: emptyList()
        val transitions = o.optJSONArray("transitions")?.let { a ->
            (0 until a.length()).map { i ->
                val t = a.getJSONObject(i)
                TransitionTip(t.optString("from"), t.optString("to"), t.optInt("anchorFinger"), t.optString("tip"))
            }
        } ?: emptyList()
        return BeginnerSong(
            id = o.optString("id"),
            title = o.optString("title"),
            styleNote = o.optString("styleNote"),
            difficulty = o.optInt("difficulty", 1),
            targetBpm = o.optInt("targetBpm", 90),
            starterBpm = o.optInt("starterBpm", 50),
            capo = o.optInt("capo", 0),
            strumPatternId = o.optString("strumPatternId", "island"),
            coverAsset = o.optString("coverAsset"),
            xp = o.optInt("xp", 100),
            minutes = o.optInt("minutes", 12),
            progressionLoop = o.optJSONArray("progressionLoop")?.toStrList() ?: emptyList(),
            sections = sections,
            coaching = o.optJSONArray("coaching")?.toStrList() ?: emptyList(),
            transitions = transitions,
            alphaTex = o.optString("alphaTex"),
            tempoStages = stages,
        )
    }
}

class ChangelogRepository(private val loader: AssetJsonLoader) {
    private var cache: List<ChangelogRelease>? = null

    suspend fun bundled(): List<ChangelogRelease> {
        cache?.let { return it }
        val releases = withContext(Dispatchers.Default) {
            val arr = JSONArray(loader.text("data/bundled_changelog.json"))
            (0 until arr.length()).map { i -> parseRelease(arr.getJSONObject(i)) }
        }
        cache = releases
        return releases
    }

    private fun parseRelease(o: JSONObject): ChangelogRelease {
        val groups = linkedMapOf<String, List<String>>()
        val g = o.optJSONObject("groups")
        g?.keys()?.forEach { key ->
            groups[key] = g.optJSONArray(key)?.toStrList() ?: emptyList()
        }
        return ChangelogRelease(
            version = o.optString("version"),
            date = o.optString("date"),
            codename = o.optString("codename"),
            groups = groups,
        )
    }
}

class OnboardingRepository(private val loader: AssetJsonLoader) {
    suspend fun load(): OnboardingData = withContext(Dispatchers.Default) {
        val root = JSONObject(loader.text("data/onboarding_questions.json"))
        val steps = root.optJSONArray("steps")?.let { a ->
            (0 until a.length()).map { i ->
                val s = a.getJSONObject(i)
                val options = s.optJSONArray("options")?.let { ops ->
                    (0 until ops.length()).map { j ->
                        val op = ops.getJSONObject(j)
                        OnboardingOption(
                            id = op.optString("id"),
                            title = op.optString("title"),
                            subtitle = op.optString("subtitle"),
                            artwork = op.optString("artwork").ifBlank { null },
                            skillLevel = op.optString("skillLevel").ifBlank { null },
                            startLessonId = op.optString("startLessonId").ifBlank { null },
                            bodyTone = op.optString("bodyTone").ifBlank { null },
                            leftHanded = if (op.has("leftHanded")) op.optBoolean("leftHanded") else null,
                            dailyGoalMinutes = if (op.has("dailyGoalMinutes")) op.optInt("dailyGoalMinutes") else null,
                        )
                    }
                } ?: emptyList()
                OnboardingStep(s.optString("id"), s.optString("title"), s.optString("subtitle"), s.optBoolean("multiSelect"), options)
            }
        } ?: emptyList()
        val scoring = root.optJSONObject("scoring")?.let { sc ->
            val keyList = ArrayList<String>()
            val kit = sc.keys()
            while (kit.hasNext()) keyList.add(kit.next())
            keyList.map { key ->
                val v = sc.getJSONObject(key)
                OnboardingScoring(key, v.optString("firstSongId"), v.optInt("dailyTargetMinutes", 15))
            }
        } ?: emptyList()
        OnboardingData(steps, scoring)
    }
}

class MegaChordRepository(private val loader: AssetJsonLoader) {
    @Volatile private var cache: MegaChordIndex? = null

    suspend fun index(): MegaChordIndex {
        cache?.let { return it }
        val idx = withContext(Dispatchers.Default) {
            val root = JSONObject(loader.text("data/mega_chords_index.json"))
            val arr = root.optJSONArray("voicings")
            val voicings = if (arr == null) emptyList() else (0 until arr.length()).map { i ->
                val v = arr.getJSONObject(i)
                MegaVoicing(
                    chordName = v.optString("chordName"),
                    root = v.optString("root"),
                    quality = v.optString("quality"),
                    tuning = v.optString("tuning", "standard"),
                    frets = v.optJSONArray("frets")?.toIntList() ?: emptyList(),
                    fingers = v.optJSONArray("fingers")?.toIntList() ?: emptyList(),
                    barreFret = v.optInt("barreFret", 0),
                    baseFret = v.optInt("baseFret", 1),
                    capo = v.optBoolean("capo"),
                    midi = v.optJSONArray("midi")?.toIntList() ?: emptyList(),
                    source = v.optString("source", "chords-db"),
                )
            }
            MegaChordIndex(
                generatedFrom = root.optString("generatedFrom"),
                attribution = root.optString("attribution"),
                tunings = root.optJSONArray("tunings")?.toStrList() ?: listOf("standard"),
                voicingCount = root.optInt("voicingCount", voicings.size),
                voicings = voicings,
            )
        }
        cache = idx
        return idx
    }

    suspend fun voicingsFor(name: String, tuning: String = "standard"): List<MegaVoicing> =
        index().voicings.filter { it.chordName.equals(name, ignoreCase = true) && it.tuning == tuning }

    suspend fun firstFor(name: String): MegaVoicing? =
        index().voicings.firstOrNull { it.chordName.equals(name, ignoreCase = true) }
}

class TabSampleRepository(private val context: Context) {
    suspend fun list(): List<TabSampleInfo> = withContext(Dispatchers.IO) {
        val names = runCatching { context.assets.list("data/tab_samples")?.toList() }.getOrNull() ?: emptyList()
        names.filter { it.endsWith(".alphatex") }.sorted().map { file ->
            val text = runCatching {
                context.assets.open("data/tab_samples/$file").bufferedReader().use { it.readText() }
            }.getOrDefault("")
            val title = Regex("\\\\title\\s+\"([^\"]+)\"").find(text)?.groupValues?.get(1)
                ?: file.removeSuffix(".alphatex")
            TabSampleInfo(id = file.removeSuffix(".alphatex"), fileName = file, title = title)
        }
    }

    suspend fun read(fileName: String): String = withContext(Dispatchers.IO) {
        context.assets.open("data/tab_samples/$fileName").bufferedReader().use { it.readText() }
    }
}

private fun JSONArray.toStrList(): List<String> = (0 until length()).map { optString(it) }
