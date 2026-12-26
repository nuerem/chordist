package com.fretflow.app.ui.importer

import android.content.Intent
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.fretflow.app.core.components.ChipLabel
import com.fretflow.app.core.components.GlassCard
import com.fretflow.app.core.components.PrimaryButton
import com.fretflow.app.core.components.StudioTopBar
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.data.importer.GeminiClient
import com.fretflow.app.data.importer.ImportAnalyzer
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.ImportAnalysis
import com.fretflow.app.domain.model.ImportSegment
import com.fretflow.app.domain.model.ImportSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Holder for share-intent payloads (TikTok share sheet, browser, files). */
object PendingImport {
    @Volatile var uri: Uri? = null
    @Volatile var text: String? = null
    @Volatile var mime: String? = null
    @Volatile var displayName: String? = null

    fun clear() { uri = null; text = null; mime = null; displayName = null }
    val hasPayload: Boolean get() = uri != null || !text.isNullOrBlank()
}

/**
 * Tutorial importer (v2.0). Three ways to turn a shared video/link into a
 * playable 3D lesson:
 *  A) Offline chroma/beat analysis of the shared audio (on-device only)
 *  B) Optional AI breakdown via Gemini with the user's own key
 *  C) Manual timestamp tagging while the video plays
 * Results render as alphaTex and save into the tab library.
 */
@Composable
fun ImportScreen(container: AppContainer, onBack: () -> Unit, onOpenTabFile: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(ImportSource.OFFLINE_CHROMA) }
    var pickedUri by remember { mutableStateOf<Uri?>(PendingImport.uri) }
    var sharedText by remember { mutableStateOf(PendingImport.text ?: "") }
    var analyzing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var result by remember { mutableStateOf<ImportAnalysis?>(null) }
    var manualSegments by remember { mutableStateOf<List<ImportSegment>>(emptyList()) }
    var manualChord by remember { mutableStateOf("Em") }
    var manualTitle by remember { mutableStateOf("My tagged lesson") }
    var geminiKey by remember { mutableStateOf("") }
    var geminiModel by remember { mutableStateOf("gemini-2.5-flash") }
    var status by remember { mutableStateOf("") }
    var savedFile by remember { mutableStateOf<String?>(null) }

    val v2prefs by container.v2Prefs.prefs.collectAsState(initial = com.fretflow.app.data.prefs.V2Prefs())
    LaunchedEffect(v2prefs.geminiApiKey, v2prefs.geminiModel) {
        if (geminiKey.isBlank()) geminiKey = v2prefs.geminiApiKey
        geminiModel = v2prefs.geminiModel
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pickedUri = uri
            status = "Picked: ${uri.lastPathSegment ?: "media file"}"
        }
    }

    fun saveAlphaTex(analysis: ImportAnalysis): String? {
        val safe = analysis.title.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifBlank { "imported-lesson" }
        val dir = File(context.filesDir, "tabs").apply { mkdirs() }
        val file = File(dir, "${safe.replace(' ', '_')}_${System.currentTimeMillis() % 100000}.alphatex")
        file.writeText(ImportAnalyzer.toAlphaTex(analysis))
        return file.name
    }

    fun shareAlphaTex(analysis: ImportAnalysis) {
        scope.launch(Dispatchers.IO) {
          runCatching {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(dir, "fretflow-import.alphatex")
            file.writeText(ImportAnalyzer.toAlphaTex(analysis))
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, analysis.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(Intent.createChooser(intent, "Share alphaTex lesson"))
            }
          }.onFailure {
            withContext(Dispatchers.Main) {
                android.widget.Toast.makeText(context, "Could not share the file. It is saved in your tab library instead.", android.widget.Toast.LENGTH_LONG).show()
            }
          }
        }
    }

    fun runModeA() {
        val uri = pickedUri ?: run { status = "Pick or share a video/audio file first."; return }
        analyzing = true; progress = 0f; result = null; savedFile = null
        status = "Analyzing offline on this device..."
        scope.launch {
            val copied = ImportAnalyzer.copyUriToCache(context, uri, "import-${System.currentTimeMillis()}.media")
            val analysis = if (copied != null) {
                ImportAnalyzer.analyzeAudio(context, Uri.fromFile(copied)) { progress = it }
            } else {
                ImportAnalyzer.analyzeAudio(context, uri) { progress = it }
            }
            analyzing = false
            result = analysis
            status = analysis.error ?: "Offline analysis complete."
        }
    }

    fun runModeB() {
        if (sharedText.isBlank()) { status = "Paste a tutorial link, description or transcript first."; return }
        analyzing = true; result = null; savedFile = null
        status = "Asking Gemini (your key)..."
        scope.launch {
            container.v2Prefs.setGemini(geminiKey, geminiModel)
            val urlHint = sharedText.lineSequence().firstOrNull { it.contains("http") } ?: ""
            val analysis = GeminiClient.analyzeWithGemini(geminiKey, geminiModel, sharedText, urlHint)
            analyzing = false
            result = analysis
            status = analysis.error ?: "Gemini breakdown complete."
        }
    }

    Column(Modifier.fillMaxSize().background(StudioColors.Canvas)) {
        StudioTopBar(title = "Import tutorial", onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Share a TikTok or any tutorial video to FretFlow, or pick a file. We turn it into a chord timeline you can practice in 3D.",
                style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChipLabel("A - Offline AI", mode == ImportSource.OFFLINE_CHROMA) { mode = ImportSource.OFFLINE_CHROMA }
                ChipLabel("B - Gemini (my key)", mode == ImportSource.GEMINI) { mode = ImportSource.GEMINI }
                ChipLabel("C - Tag myself", mode == ImportSource.MANUAL) { mode = ImportSource.MANUAL }
            }

            if (pickedUri != null) {
                Box(
                    Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(16.dp))
                        .background(Color.Black).border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(16.dp)),
                ) {
                    AndroidView(factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(pickedUri)
                            setOnPreparedListener { mp -> mp.isLooping = true; mp.setVolume(0f, 0f); start() }
                        }
                    }, modifier = Modifier.fillMaxSize())
                }
            }

            when (mode) {
                ImportSource.OFFLINE_CHROMA -> {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Mode A - on-device analysis", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "Decodes the audio, recognizes chords frame-by-frame and estimates BPM. Nothing leaves the phone. Best with clear guitar and vocals.",
                                style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary,
                            )
                            PrimaryButton(text = "Pick video / audio file", onClick = {
                                picker.launch(arrayOf("video/*", "audio/*"))
                            }, modifier = Modifier.fillMaxWidth())
                            PrimaryButton(text = "Analyze offline", onClick = { runModeA() }, enabled = true, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                ImportSource.GEMINI -> {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Mode B - optional Gemini breakdown", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "Uses YOUR Google AI key, stored only on this device. Send a tutorial link plus its description/transcript; Gemini returns a chord timeline. Skip this entirely - Mode A is free and private.",
                                style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary,
                            )
                            ImportField(
                                value = geminiKey, onValueChange = { geminiKey = it },
                                label = "Gemini API key (Google AI Studio)", password = true,
                            )
                            ImportField(
                                value = geminiModel, onValueChange = { geminiModel = it },
                                label = "Model", password = false,
                            )
                            ImportField(
                                value = sharedText, onValueChange = { sharedText = it },
                                label = "Tutorial link / description / transcript", password = false, minLines = 3,
                            )
                            PrimaryButton(text = "Analyze with Gemini", onClick = { runModeB() }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                ImportSource.MANUAL -> {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Mode C - manual tagging", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "Watch/listen and tap in each chord as it changes. Entries are 4 seconds each unless you remove and re-add to adjust.",
                                style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary,
                            )
                            PrimaryButton(text = "Pick video to tag along", onClick = {
                                picker.launch(arrayOf("video/*", "audio/*"))
                            }, modifier = Modifier.fillMaxWidth())
                            ImportField(value = manualTitle, onValueChange = { manualTitle = it }, label = "Lesson title", password = false)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.weight(1f)) {
                                    ImportField(value = manualChord, onValueChange = { manualChord = it }, label = "Chord name", password = false)
                                }
                                Box(
                                    Modifier.clip(RoundedCornerShape(12.dp)).background(StudioColors.Sapphire)
                                        .clickable {
                                            val start = manualSegments.lastOrNull()?.endSec ?: 0f
                                            manualSegments = manualSegments + ImportSegment(start, start + 4f, manualChord.trim().ifBlank { "Em" }, 1f)
                                            container.haptics.tick()
                                        }.padding(horizontal = 16.dp, vertical = 12.dp),
                                ) { Text("Add", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                            }
                            manualSegments.forEachIndexed { idx, seg ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${formatSec(seg.startSec)} - ${formatSec(seg.endSec)}  ${seg.chordName}",
                                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f),
                                    )
                                    Text("Remove", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StudioColors.Error,
                                        modifier = Modifier.clickable { manualSegments = manualSegments.filterIndexed { i, _ -> i != idx } }.padding(6.dp))
                                }
                            }
                            PrimaryButton(text = "Build lesson from tags", onClick = {
                                val analysis = ImportAnalysis(
                                    title = manualTitle.ifBlank { "My tagged lesson" },
                                    bpm = 84,
                                    durationSec = manualSegments.lastOrNull()?.endSec ?: 0f,
                                    segments = manualSegments,
                                    source = ImportSource.MANUAL,
                                    error = if (manualSegments.isEmpty()) "Add at least one chord tag first." else null,
                                )
                                result = analysis
                                savedFile = null
                                status = analysis.error ?: "Lesson built from ${manualSegments.size} tags."
                            }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            if (analyzing) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = StudioColors.Sapphire, modifier = Modifier.width(22.dp).height(22.dp))
                    LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, color = StudioColors.Sapphire, modifier = Modifier.weight(1f))
                    Text("${(progress * 100).toInt()}%", fontSize = 12.sp, color = StudioColors.TextSecondary)
                }
            }
            if (status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
            }

            val r = result
            if (r != null && r.segments.isNotEmpty()) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(r.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "${r.source.label}" + if (r.bpm > 0) " - ~${r.bpm} BPM" else "",
                            fontSize = 12.sp, color = StudioColors.SpruceAmber,
                        )
                        r.segments.take(24).forEach { seg ->
                            Row {
                                Text(formatSec(seg.startSec), fontSize = 12.sp, color = StudioColors.TextTertiary, modifier = Modifier.width(52.dp))
                                Text(seg.chordName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                if (seg.confidence > 0f) {
                                    Text("  ${(seg.confidence * 100).toInt()}%", fontSize = 11.sp, color = StudioColors.TextTertiary)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        PrimaryButton(text = if (savedFile != null) "Saved - open in tab player" else "Save to tab library", onClick = {
                            val name = savedFile ?: saveAlphaTex(r).also { savedFile = it }
                            if (name != null) onOpenTabFile(name)
                        }, modifier = Modifier.fillMaxWidth())
                        Box(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StudioColors.SurfaceElevated)
                                .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                                .clickable { shareAlphaTex(r) }.padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Share .alphatex file", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ImportField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    password: Boolean,
    minLines: Int = 1,
) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange, label = { Text(label) },
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text),
        minLines = minLines,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = StudioColors.Sapphire, unfocusedBorderColor = StudioColors.GlassBorder,
            focusedLabelColor = StudioColors.Sapphire, focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

private fun formatSec(sec: Float): String {
    val total = sec.toInt().coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return if (m > 0) "$m:${s.toString().padStart(2, '0')}" else "${s}s"
}
