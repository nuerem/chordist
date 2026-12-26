package com.fretflow.app.domain.parser

import com.fretflow.app.domain.model.Chord
import com.fretflow.app.domain.model.MusicTheory
import com.fretflow.app.domain.model.Voicing

/** Parses chord symbols like "F#m7", "Bbmaj7", "Dsus4", "C/E", "Aadd9". */
object ChordNameParser {
    data class Parsed(val root: String, val rootPitchClass: Int, val qualityKey: String, val suffix: String, val bass: String? = null)

    private val qualitySuffixes: List<Pair<String, String>> = listOf(
        "m7b5" to "m7b5", "maj7" to "maj7", "add9" to "add9", "sus2" to "sus2",
        "sus4" to "sus4", "dim" to "dim", "aug" to "aug", "m7" to "m7",
        "7" to "7", "5" to "5", "m" to "min", "" to "maj",
    )

    fun parse(name: String): Parsed? {
        val trimmed = name.trim().replace("\u266F", "#").replace("\u266D", "b")
        if (trimmed.isEmpty()) return null
        val slashParts = trimmed.split("/")
        val main = slashParts[0]
        val bass = if (slashParts.size > 1) slashParts[1].takeWhile { it.isLetter() || it == '#' || it == 'b' } else null
        val rootParsed = MusicTheory.parseRoot(main) ?: return null
        val (pc, len) = rootParsed
        val suffix = main.substring(len)
        val (qDisplay, qKey) = qualitySuffixes.firstOrNull { it.first == suffix } ?: return null
        return Parsed(main.substring(0, len), pc, qKey, qDisplay, bass)
    }

    fun intervalsFor(qualityKey: String): List<Int> = when (qualityKey) {
        "maj" -> listOf(0, 4, 7); "min" -> listOf(0, 3, 7); "7" -> listOf(0, 4, 7, 10)
        "maj7" -> listOf(0, 4, 7, 11); "m7" -> listOf(0, 3, 7, 10); "sus2" -> listOf(0, 2, 7)
        "sus4" -> listOf(0, 5, 7); "add9" -> listOf(0, 2, 4, 7); "5" -> listOf(0, 7)
        "dim" -> listOf(0, 3, 6); "aug" -> listOf(0, 4, 8); "m7b5" -> listOf(0, 3, 6, 10)
        else -> listOf(0, 4, 7)
    }

    fun displayName(p: Parsed): String = p.root + p.suffix + (p.bass?.let { "/$it" } ?: "")
}

/** One playable note extracted from an ASCII tab block. */
data class TabStepNote(val stringIdx: Int, val fret: Int, val slot: Int, val velocity: Float = 0.9f)

object AsciiTabParser {
    /**
     * Parses ASCII guitar tab. Lines like:
     *   e|--0--2--3--|
     *   B|------------|
     * Returns notes in playing order (left-to-right columns) with 16th slots
     * derived from column position. Also accepts bare numeric rows.
     */
    fun parse(tabText: String): List<TabStepNote> {
        val rows = mutableListOf<Pair<Int, String>>() // stringIdx (0=lowE) -> content
        val labelToString = mapOf('e' to 5, 'B' to 4, 'G' to 3, 'D' to 2, 'A' to 1, 'E' to 0)
        tabText.lineSequence().forEach { raw ->
            val line = raw.trimEnd()
            if (line.isBlank()) return@forEach
            val bar = line.indexOf('|')
            if (bar >= 0 && line.length > 1) {
                val label = line[0]
                val content = line.substring(bar)
                val sIdx = when {
                    label == 'e' -> 5
                    label == 'E' -> 0
                    label in labelToString -> labelToString[label]!!
                    else -> -1
                }
                if (sIdx >= 0) rows.add(sIdx to content)
            }
        }
        if (rows.size < 2) {
            // Fallback: treat each line as a string row top(high e)..bottom(low E).
            val lines = tabText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            if (lines.size >= 4) {
                lines.takeLast(6).forEachIndexed { i, line ->
                    rows.add((5 - i) to line)
                }
            }
        }
        if (rows.isEmpty()) return emptyList()
        val width = rows.maxOf { it.second.length }
        val notes = mutableListOf<TabStepNote>()
        val seenCols = mutableMapOf<Int, Int>()
        for (col in 0 until width) {
            for ((sIdx, content) in rows) {
                if (col >= content.length) continue
                val c = content[col]
                if (c.isDigit()) {
                    var fretStr = c.toString()
                    var j = col + 1
                    while (j < content.length && content[j].isDigit() && fretStr.length < 2) {
                        fretStr += content[j]; j++
                    }
                    val fret = fretStr.toIntOrNull() ?: continue
                    val slot = seenCols.getOrPut(col) { notes.size }
                    notes.add(TabStepNote(sIdx, fret, slot))
                }
            }
        }
        // Re-slot by column order for stable playback.
        return notes.sortedWith(compareBy({ it.slot }, { it.stringIdx }))
    }

    fun summarize(notes: List<TabStepNote>): String {
        if (notes.isEmpty()) return "No notes found. Check the tab lines use bars and digits."
        val strings = notes.map { it.stringIdx }.distinct().sorted()
        val name = listOf("E", "A", "D", "G", "B", "e")
        return "${notes.size} notes across strings ${strings.joinToString(", ") { name[it] }}"
    }
}

/** Tap-fretboard -> chord identification by exact pitch-set matching. */
object ReverseChordFinder {
    fun identify(frets: List<Int>, library: List<Chord>): List<Chord> {
        val played = frets.mapIndexed { i, f -> if (f < 0) null else MusicTheory.pitchClassAt(i, f) }
            .filterNotNull().toSet()
        if (played.isEmpty()) return emptyList()
        val bassPc = frets.mapIndexed { i, f -> if (f > 0) MusicTheory.pitchClassAt(i, f) else null }.firstOrNull { it != null }
        fun score(chord: Chord): Int {
            var best = Int.MIN_VALUE
            chord.voicings.forEach { v ->
                val pcs = v.frets.mapIndexed { i, f -> if (f < 0) null else MusicTheory.pitchClassAt(i, f) }.filterNotNull().toSet()
                val overlap = pcs.intersect(played).size
                val extra = (pcs - played).size; val missing = (played - pcs).size
                var s = overlap * 10 - extra * 6 - missing * 6
                if (pcs == played) s += 40
                val vBass = v.frets.mapIndexed { i, f -> if (f >= 0) MusicTheory.pitchClassAt(i, f) else null }.firstOrNull { it != null }
                if (vBass == bassPc) s += 4
                if (s > best) best = s
            }
            return best
        }
        return library.map { it to score(it) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(8).map { it.first }
    }

    fun describe(frets: List<Int>): String {
        val notes = frets.mapIndexed { i, f -> MusicTheory.noteAt(i, f) }
        val played = notes.filterNotNull()
        return if (played.isEmpty()) "Tap frets to build a shape." else "Notes: ${played.joinToString(" - ")}"
    }
}
