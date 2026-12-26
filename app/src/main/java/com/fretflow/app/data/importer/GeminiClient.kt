package com.fretflow.app.data.importer

import com.fretflow.app.domain.model.ImportAnalysis
import com.fretflow.app.domain.model.ImportSegment
import com.fretflow.app.domain.model.ImportSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mode B (optional): sends a tutorial link/transcript to Gemini using the
 * user's own API key (never bundled, stored only on-device in V2PrefsStore).
 * The model is asked for a strict JSON chord timeline which we parse
 * defensively. Any failure degrades to a clear error; Modes A/C always work.
 */
object GeminiClient {

    suspend fun analyzeWithGemini(
        apiKey: String,
        model: String,
        sourceText: String,
        urlHint: String = "",
    ): ImportAnalysis = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext ImportAnalysis(
                source = ImportSource.GEMINI,
                error = "No Gemini API key saved. Add your own key in the importer (optional) - offline analysis works without one.",
            )
        }
        try {
            val prompt = buildString {
                append("You are a guitar teacher. Analyze this guitar tutorial source and ")
                append("extract a chord progression timeline for a beginner. Source: ")
                append(urlHint.ifBlank { "(pasted text)" })
                append("\n\nTranscript/comments:\n")
                append(sourceText.take(12000))
                append(
                    "\n\nRespond with ONLY valid JSON, no markdown, in exactly this shape:\n" +
                        "{\"title\":\"short title\",\"bpm\":96,\"segments\":[{\"start\":0.0,\"end\":4.0,\"chord\":\"Em\"}]}"
                )
                append("\nRules: chords must be simple guitar chord names like Em, Am, G, C, D, F, Bm, A7. ")
                append("Times are seconds from the start. Keep at most 24 segments, cover the whole song, no lyrics.")
            }
            val body = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                }))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.2)
                    put("responseMimeType", "application/json")
                })
            }
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 30_000
                readTimeout = 60_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", apiKey.trim())
            }
            OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() } ?: ""
            conn.disconnect()
            if (code !in 200..299) {
                val hint = when (code) {
                    400 -> "Gemini rejected the request (400). Check the model name."
                    401, 403 -> "Gemini rejected the API key ($code). Paste a valid key from Google AI Studio."
                    404 -> "Model not found (404). Try gemini-2.5-flash."
                    429 -> "Gemini rate limit reached (429). Wait a minute or use offline Mode A."
                    else -> "Gemini error $code."
                }
                return@withContext ImportAnalysis(source = ImportSource.GEMINI, error = hint)
            }
            parseResponse(response)
        } catch (e: Exception) {
            ImportAnalysis(source = ImportSource.GEMINI, error = "Gemini request failed: ${e.message ?: "network error"}")
        }
    }

    private fun parseResponse(response: String): ImportAnalysis {
        val root = JSONObject(response)
        val candidates = root.optJSONArray("candidates") ?: return err("Empty Gemini response.")
        val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return err("Malformed Gemini response.")
        val parts = content.optJSONArray("parts") ?: return err("No text in Gemini response.")
        val text = (0 until parts.length()).joinToString("") { parts.optJSONObject(it)?.optString("text") ?: "" }
        val jsonText = extractJson(text) ?: return err("Gemini did not return JSON. Try offline Mode A instead.")
        val parsed = JSONObject(jsonText)
        val segsArr = parsed.optJSONArray("segments") ?: return err("No chord segments in Gemini response.")
        val segments = (0 until segsArr.length()).mapNotNull { i ->
            val s = segsArr.optJSONObject(i) ?: return@mapNotNull null
            val chord = s.optString("chord").trim()
            if (chord.isBlank()) return@mapNotNull null
            ImportSegment(
                startSec = s.optDouble("start", 0.0).toFloat(),
                endSec = s.optDouble("end", 0.0).toFloat(),
                chordName = chord,
                confidence = 0.85f,
            )
        }.filter { it.endSec > it.startSec }.sortedBy { it.startSec }
        if (segments.isEmpty()) return err("Gemini found no usable chord segments.")
        return ImportAnalysis(
            title = parsed.optString("title", "Imported lesson (AI breakdown)"),
            bpm = parsed.optInt("bpm", 0),
            durationSec = segments.last().endSec,
            segments = segments.take(24),
            source = ImportSource.GEMINI,
        )
    }

    private fun err(msg: String) = ImportAnalysis(source = ImportSource.GEMINI, error = msg)

    private fun extractJson(text: String): String? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return text.substring(start, end + 1)
    }
}
