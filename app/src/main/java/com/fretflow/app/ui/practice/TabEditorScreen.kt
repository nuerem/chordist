package com.fretflow.app.ui.practice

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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.R
import com.fretflow.app.core.components.ChipLabel
import com.fretflow.app.core.components.GlassCard
import com.fretflow.app.core.components.PrimaryButton
import com.fretflow.app.core.components.SectionTitle
import com.fretflow.app.core.components.StudioTopBar
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.core.theme.tabularStyle
import com.fretflow.app.data.local.TabSnippetEntity
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.parser.AsciiTabParser
import com.fretflow.app.domain.parser.TabStepNote
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private const val SAMPLE_TAB = """e|--0-----0-----2-----3--2--0-----|
B|----1-----1-----3------------1---|
G|------0-----0-----2--0----------------|
D|--2-----2-----0--------2-----2---|
A|----2-----2--------------------------|
E|--0-----------0-----0-----------------|"""

@Composable
fun TabEditorScreen(container: AppContainer, onBack: () -> Unit) {
    var tabText by remember { mutableStateOf(SAMPLE_TAB) }
    var title by remember { mutableStateOf("My first riff") }
    var notes by remember { mutableStateOf<List<TabStepNote>>(emptyList()) }
    var playing by remember { mutableStateOf(false) }
    var currentSlot by remember { mutableStateOf(-1) }
    var bpm by remember { mutableStateOf(84) }
    var playJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val scope = rememberCoroutineScope()
    val savedTabs by container.songRepo.tabsFlow().collectAsState(initial = emptyList())

    LaunchedEffect(tabText) { notes = AsciiTabParser.parse(tabText) }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        StudioTopBar("TAB Editor", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Paste ASCII tablature (lines labelled e B G D A E). We parse every fret number into a playable 3D sequence with string vibration and baked-sample audio.",
                style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
            OutlinedTextField(
                value = tabText, onValueChange = { tabText = it },
                modifier = Modifier.fillMaxWidth().height(170.dp),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = StudioColors.GlassBorder, focusedBorderColor = StudioColors.Sapphire,
                    unfocusedContainerColor = StudioColors.SurfacePrimary, focusedContainerColor = StudioColors.SurfacePrimary,
                ),
                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.fretflow.app.core.theme.MonoFamily, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface),
            )
            Text(AsciiTabParser.summarize(notes), style = tabularStyle(12f), color = StudioColors.Sapphire)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(60, 72, 84, 100, 120).forEach { v -> ChipLabel("$v BPM", bpm == v) { bpm = v } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!playing) {
                    PrimaryButton("Play tab in 3D", onClick = {
                        if (notes.isEmpty()) return@PrimaryButton
                        playing = true
                        container.haptics.tick()
                        playJob = scope.launch {
                            val perNote = (60000.0 / bpm.coerceAtLeast(20) / 2).toLong() // eighth-note steps
                            val grouped = notes.groupBy { it.slot }.toSortedMap()
                            for ((slotIdx, stepNotes) in grouped) {
                                if (!playing) break
                                currentSlot = slotIdx
                                stepNotes.forEach { n ->
                                    container.bridge3d.playTabStep(n.stringIdx, n.fret, n.velocity)
                                    container.guitarAudio.playString(n.stringIdx, n.fret, n.velocity)
                                }
                                container.haptics.tick()
                                delay(perNote.coerceAtLeast(60))
                            }
                            currentSlot = -1
                            playing = false
                            val seconds = ((grouped.size * perNote) / 1000).toInt().coerceAtLeast(5)
                            container.practiceRepo.logSession("tab", title, title, seconds, bpm = bpm, xp = com.fretflow.app.domain.engine.PracticeSessionEngine.xpForSeconds(seconds))
                        }
                    }, modifier = Modifier.weight(1f))
                } else {
                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(StudioColors.Error).clickable { playing = false; playJob?.cancel() }.padding(8.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        Text("Stop", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    Modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(StudioColors.SurfaceElevated)
                        .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            scope.launch {
                                val stepsJson = JSONArray()
                                notes.forEach { n -> stepsJson.put(JSONObject().put("string", n.stringIdx).put("fret", n.fret).put("slot", n.slot)) }
                                container.database.libraryDao().insertTab(
                                    TabSnippetEntity(title = title.ifBlank { "Untitled tab" }, tabText = tabText, stepsJson = stepsJson.toString(), createdAtMillis = System.currentTimeMillis())
                                )
                                container.haptics.success()
                            }
                        }.padding(horizontal = 16.dp),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) { Text("Save tab", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            }
            SectionTitle("Parsed steps", "Slot by slot - tap Play to hear them on the 3D neck.")
            GlassCard(Modifier.fillMaxWidth()) {
                if (notes.isEmpty()) {
                    Text("No playable notes found yet. Use lines like e|--0--2--3--|.", color = StudioColors.TextSecondary)
                } else {
                    Text(notes.groupBy { it.slot }.entries.sortedBy { it.key }.joinToString("\n") { (slotIdx, ns) ->
                        val names = listOf("E", "A", "D", "G", "B", "e")
                        "slot $slotIdx: " + ns.joinToString("  ") { "${names[it.stringIdx]}${it.fret}" }
                    }, style = androidx.compose.ui.text.TextStyle(fontFamily = com.fretflow.app.core.theme.MonoFamily, fontSize = 12.sp), color = MaterialTheme.colorScheme.onSurface)
                }
            }
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                label = { Text("Tab title") },
                modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = StudioColors.GlassBorder, focusedBorderColor = StudioColors.Sapphire, unfocusedContainerColor = StudioColors.SurfacePrimary, focusedContainerColor = StudioColors.SurfacePrimary),
            )
            if (savedTabs.isNotEmpty()) {
                SectionTitle("Saved tabs")
                savedTabs.forEach { saved ->
                    GlassCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_wave), null, tint = StudioColors.Success, modifier = Modifier.padding(end = 10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(saved.title, fontWeight = FontWeight.Bold)
                                Text(saved.tabText.lineSequence().take(2).joinToString(" / "), style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary, maxLines = 1)
                            }
                            Icon(painterResource(R.drawable.ic_play_circle), "Play saved", tint = StudioColors.SpruceAmber, modifier = Modifier.clickable {
                                tabText = saved.tabText; title = saved.title
                            }.padding(8.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
