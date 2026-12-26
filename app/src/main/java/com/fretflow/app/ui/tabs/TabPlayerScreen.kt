package com.fretflow.app.ui.tabs

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.fretflow.app.core.components.ChipLabel
import com.fretflow.app.core.components.PrimaryButton
import com.fretflow.app.core.components.StudioTopBar
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.TabSampleInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

private data class TabNote(val stringNo: Int, val fret: Int, val tick: Int)

class TabEventBridge(private val callback: (JSONObject) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun postEvent(json: String) {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return
        handler.post { callback(obj) }
    }
}

/**
 * Interactive tab player (v2.0): hosts the vendored alphaTab engine
 * (assets/tabengine) with a VexFlow-backed monospace fallback, transport
 * controls (play/pause, speed 0.2x-2x, transpose, capo, loop) and 3D
 * fretboard sync - every sounded note lights and plucks on the guitar.
 *
 * Source scheme: "sample:<file.alphatex>" | "song:<songId>" | "file:<name>"
 * where files live in filesDir/tabs (importer output).
 */
@Composable
fun TabPlayerScreen(
    container: AppContainer,
    source: String,
    onBack: () -> Unit,
    onOpenStudio: () -> Unit = {},
) {
    val context = LocalContext.current
    var scoreText by remember { mutableStateOf("") }
    var scoreTitle by remember { mutableStateOf("Tab") }
    var engineReady by remember { mutableStateOf(false) }
    var engineName by remember { mutableStateOf("starting") }
    var playing by remember { mutableStateOf(false) }
    var fraction by remember { mutableStateOf(0f) }
    var speed by remember { mutableStateOf(1f) }
    var transpose by remember { mutableStateOf(0) }
    var capo by remember { mutableStateOf(0) }
    var loopOn by remember { mutableStateOf(false) }
    var sync3d by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf<List<TabNote>>(emptyList()) }
    var lastTick by remember { mutableStateOf(-1) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun evalJs(script: String) {
        webViewRef?.post { webViewRef?.evaluateJavascript(script, null) }
    }

    fun jsCall(call: String) = evalJs("window.FretFlowTab && window.FretFlowTab.$call; true")

    LaunchedEffect(source) {
        withContext(Dispatchers.IO) {
            try {
                when {
                    source.startsWith("sample:") -> {
                        val file = source.removePrefix("sample:")
                        val info = container.tabSampleRepo.list().firstOrNull { it.fileName == file }
                        scoreTitle = info?.title ?: file
                        scoreText = container.tabSampleRepo.read(file)
                    }
                    source.startsWith("song:") -> {
                        val song = container.beginnerSongRepo.byId(source.removePrefix("song:"))
                        if (song != null) {
                            scoreTitle = song.title
                            scoreText = song.alphaTex
                        }
                    }
                    source.startsWith("file:") -> {
                        val file = File(context.filesDir, "tabs/${source.removePrefix("file:")}")
                        if (file.exists()) {
                            scoreTitle = file.nameWithoutExtension
                            scoreText = file.readText()
                        }
                    }
                }
            } catch (e: Exception) {
                scoreText = ""
            }
        }
    }

    val tabCallback: (JSONObject) -> Unit = remember {
        { obj: JSONObject ->
            when (obj.optString("type")) {
                "tabReady" -> {
                    engineReady = true
                    engineName = obj.optString("engine", "alphaTab")
                }
                "tabState" -> playing = obj.optBoolean("playing")
                "tabPosition" -> {
                    fraction = obj.optDouble("fraction", 0.0).toFloat()
                    val tick = obj.optInt("tick", 0)
                    if (sync3d && tick > lastTick) {
                        val due = notes.filter { it.tick in (lastTick + 1)..tick }.take(6)
                        due.forEach { note ->
                            val stringIdx = (6 - note.stringNo).coerceIn(0, 5)
                            container.bridge3d.playTabStep(stringIdx, note.fret, 0.95f)
                            container.guitarAudio.playString(stringIdx, note.fret, 0.9f)
                        }
                        lastTick = tick
                    }
                }
                "tabNotes" -> {
                    val arr = obj.optJSONArray("notes")
                    if (arr != null) {
                        notes = (0 until arr.length()).mapNotNull { i ->
                            val n = arr.optJSONObject(i) ?: return@mapNotNull null
                            TabNote(n.optInt("string"), n.optInt("fret"), n.optInt("tick"))
                        }.sortedBy { it.tick }
                        lastTick = -1
                    }
                }
            }
        }
    }

    val webView = remember(context) {
        @SuppressLint("SetJavaScriptEnabled")
        WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                allowContentAccess = false
                builtInZoomControls = true
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = false
            }
            setBackgroundColor(0xFF0A0C10.toInt())
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (scoreText.isNotBlank()) {
                        val quoted = JSONObject.quote(scoreText)
                        val quotedTitle = JSONObject.quote(scoreTitle)
                        view?.post {
                            view.evaluateJavascript(
                                "window.FretFlowTab && window.FretFlowTab.loadAlphaTex($quoted, $quotedTitle); true", null
                            )
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(webView) {
        webView.addJavascriptInterface(TabEventBridge(tabCallback), "FretFlowTabBridge")
        webViewRef = webView
        webView.loadUrl("file:///android_asset/tabengine/index.html")
        onDispose {
            runCatching { webView.removeJavascriptInterface("FretFlowTabBridge") }
            webView.stopLoading()
            webView.destroy()
            webViewRef = null
        }
    }

    LaunchedEffect(scoreText, engineReady) {
        if (scoreText.isNotBlank() && engineReady) {
            val quoted = JSONObject.quote(scoreText)
            val quotedTitle = JSONObject.quote(scoreTitle)
            jsCall("loadAlphaTex($quoted, $quotedTitle)")
        }
    }

    Column(Modifier.fillMaxSize().background(StudioColors.Canvas)) {
        StudioTopBar(title = scoreTitle.ifBlank { "Tab player" }, onBack = onBack)
        Text(
            "Engine: $engineName - alphaTab (MPL-2.0) + VexFlow fallback engraving, fully offline.",
            fontSize = 11.sp, color = StudioColors.TextTertiary,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(StudioColors.GlassFill)
                .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    text = if (playing) "Pause" else "Play",
                    onClick = { jsCall("playPause()"); container.haptics.tick() },
                    modifier = Modifier.weight(1f),
                )
                ChipLabel("Loop", loopOn) {
                    loopOn = !loopOn
                    jsCall("setLoop(${if (loopOn) "0" else "null"}, ${if (loopOn) "1" else "null"})")
                }
                ChipLabel("3D sync", sync3d) { sync3d = !sync3d; lastTick = -1 }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Seek", fontSize = 11.sp, color = StudioColors.TextSecondary, modifier = Modifier.width(44.dp))
                Slider(
                    value = fraction,
                    onValueChange = { fraction = it },
                    onValueChangeFinished = { jsCall("seekFraction($fraction)") },
                    colors = SliderDefaults.colors(thumbColor = StudioColors.SpruceAmber, activeTrackColor = StudioColors.SpruceAmber),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Speed", fontSize = 11.sp, color = StudioColors.TextSecondary)
                listOf(0.2f, 0.5f, 0.75f, 1f, 1.5f, 2f).forEach { v ->
                    ChipLabel("${v}x", speed == v) { speed = v; jsCall("setSpeed($v)") }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Transpose", fontSize = 11.sp, color = StudioColors.TextSecondary)
                ChipLabel("-1", transpose == -1) { transpose = -1; jsCall("setTranspose(-1)") }
                ChipLabel("0", transpose == 0) { transpose = 0; jsCall("setTranspose(0)") }
                ChipLabel("+1", transpose == 1) { transpose = 1; jsCall("setTranspose(1)") }
                ChipLabel("+2", transpose == 2) { transpose = 2; jsCall("setTranspose(2)") }
                Spacer(Modifier.weight(1f))
                Text("Capo", fontSize = 11.sp, color = StudioColors.TextSecondary)
                (0..4).forEach { c -> ChipLabel("$c", capo == c) { capo = c; jsCall("setCapo($c)") } }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Cursor sync lights notes on the 3D fretboard while this plays.",
                    fontSize = 11.sp, color = StudioColors.TextTertiary, modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(StudioColors.SurfaceElevated)
                        .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(10.dp))
                        .clickable { onOpenStudio() }.padding(horizontal = 12.dp, vertical = 8.dp),
                ) { Text("Open 3D studio", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            }
        }
    }
}

/** Tab library: bundled exercises + imported lessons from filesDir/tabs. */
@Composable
fun TabLibraryScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSample: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onOpenImporter: () -> Unit,
) {
    val context = LocalContext.current
    var samples by remember { mutableStateOf<List<TabSampleInfo>>(emptyList()) }
    var files by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(Unit) {
        samples = container.tabSampleRepo.list()
        files = withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "tabs")
            dir.listFiles()?.filter { it.isFile }?.map { it.name }?.sorted() ?: emptyList()
        }
    }

    Column(Modifier.fillMaxSize().background(StudioColors.Canvas)) {
        StudioTopBar(title = "Tab Library", onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Interactive notation powered by alphaTab with 3D fretboard sync. Share any .alphatex, .gp or .musicxml file to FretFlow to open it here.",
                style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary,
            )
            Spacer(Modifier.height(2.dp))
            Text("Bundled exercises", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            samples.forEach { sample ->
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StudioColors.SurfacePrimary)
                        .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                        .clickable { onOpenSample(sample.fileName) }.padding(14.dp),
                ) {
                    Column {
                        Text(sample.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text(sample.fileName, fontSize = 11.sp, color = StudioColors.TextTertiary)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Your imported tabs", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (files.isEmpty()) {
                Text("Nothing imported yet. Use the TikTok/import flow to create your first tab lesson.",
                    fontSize = 12.5.sp, color = StudioColors.TextSecondary)
            } else {
                files.forEach { file ->
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StudioColors.SurfacePrimary)
                            .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                            .clickable { onOpenFile(file) }.padding(14.dp),
                    ) {
                        Column {
                            Text(file.removeSuffix(".alphatex"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(file, fontSize = 11.sp, color = StudioColors.TextTertiary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            PrimaryButton(text = "Import a tutorial video", onClick = onOpenImporter, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(20.dp))
        }
    }
}
