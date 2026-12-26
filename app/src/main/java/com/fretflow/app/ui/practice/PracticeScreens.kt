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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.R
import com.fretflow.app.bridge.Guitar3DWebViewHost
import com.fretflow.app.core.components.ChipLabel
import com.fretflow.app.core.components.ChordDiagram
import com.fretflow.app.core.components.GlassCard
import com.fretflow.app.core.components.PrimaryButton
import com.fretflow.app.core.components.SectionTitle
import com.fretflow.app.core.components.StrumGrid
import com.fretflow.app.core.components.StudioTopBar
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.core.theme.tabularStyle
import com.fretflow.app.data.local.CustomProgressionEntity
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.engine.TempoRampController
import com.fretflow.app.domain.model.Progression
import com.fretflow.app.domain.model.StrumPattern
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun PracticeHubScreen(
    container: AppContainer,
    onOpenProgression: (String) -> Unit,
    onOpenMetronome: () -> Unit,
    onOpenOneMinute: () -> Unit,
    onOpenTabEditor: () -> Unit,
    onOpenStudio: () -> Unit,
) {
    var progressions by remember { mutableStateOf<List<Progression>>(emptyList()) }
    var patterns by remember { mutableStateOf<List<StrumPattern>>(emptyList()) }
    val bests by container.practiceRepo.progressionBests().collectAsState(initial = emptyList())
    val custom by container.songRepo.customFlow().collectAsState(initial = emptyList())
    LaunchedEffect(Unit) {
        progressions = container.songRepo.all()
        patterns = container.songRepo.strumPatterns()
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        StudioTopBar("Practice Studio")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HubTile("Metronome", "Tap tempo + subs", R.drawable.ic_metronome, StudioColors.Sapphire, Modifier.weight(1f)) { onOpenMetronome() }
                    HubTile("1-Min Changes", "60 s clean-change race", R.drawable.ic_timer, StudioColors.SpruceAmber, Modifier.weight(1f)) { onOpenOneMinute() }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HubTile("TAB Editor", "Paste tabs, play in 3D", R.drawable.ic_wave, StudioColors.Success, Modifier.weight(1f)) { onOpenTabEditor() }
                    HubTile("3D Trainer", "Immersive neck view", R.drawable.ic_3d, Color(0xFFA855F7), Modifier.weight(1f)) { onOpenStudio() }
                }
            }
            item { SectionTitle("Progressions & songs", "Loop Trainer: tempo ramp, count-in, bar selection.") }
            items(progressions) { p ->
                val best = bests.firstOrNull { it.progressionId == p.id }
                GlassCard(Modifier.fillMaxWidth(), onClick = { onOpenProgression(p.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(StudioColors.Sapphire.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_music_note), null, tint = Color(0xFF9CC8FF), modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.titleMedium)
                            Text("${p.genre} - ${p.bars.map { it.chord }.distinct().joinToString(" ")}", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                            Text(p.description, style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary, maxLines = 2)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${p.defaultBpm}", style = tabularStyle(16f, FontWeight.Bold), color = StudioColors.SpruceAmber)
                            Text(best?.let { "best ${it.bestBpm}" } ?: "no record", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                        }
                    }
                }
            }
            if (custom.isNotEmpty()) {
                item { SectionTitle("Your progressions") }
                items(custom) { cp ->
                    GlassCard(Modifier.fillMaxWidth()) {
                        Text(cp.title, style = MaterialTheme.typography.titleMedium)
                        Text("${cp.genre} - ${cp.defaultBpm} BPM", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun HubTile(title: String, sub: String, icon: Int, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    GlassCard(modifier, onClick = onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(24.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
        }
    }
}

@Composable
fun ProgressionPlayerScreen(
    container: AppContainer,
    progressionId: String,
    onBack: () -> Unit,
    onFollowAlong3D: ((String) -> Unit)? = null,
) {
    var progression by remember { mutableStateOf<Progression?>(null) }
    var chords by remember { mutableStateOf<Map<String, com.fretflow.app.domain.model.Chord>>(emptyMap()) }
    var patterns by remember { mutableStateOf<List<StrumPattern>>(emptyList()) }
    var bpm by remember { mutableIntStateOf(84) }
    var ramp by remember { mutableStateOf(false) }
    var countIn by remember { mutableStateOf(4) }
    var playing by remember { mutableStateOf(false) }
    var barIndex by remember { mutableIntStateOf(0) }
    var beatInBar by remember { mutableIntStateOf(0) }
    var slot by remember { mutableIntStateOf(-1) }
    var loopFrom by remember { mutableIntStateOf(0) }
    var loopTo by remember { mutableIntStateOf(3) }
    var elapsed by remember { mutableIntStateOf(0) }
    var speedRatio by remember { mutableFloatStateOf(1f) }
    var selectedPatternId by remember { mutableStateOf("island") }
    var playJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val scope = rememberCoroutineScope()
    val rampController = remember { TempoRampController(container.scope, 84, false) }
    val liveBpm by rampController.bpm.collectAsState()

    fun setBar(index: Int, beat: Int, slotValue: Int) {
        barIndex = index; beatInBar = beat; slot = slotValue
    }
    LaunchedEffect(progressionId) {
        val all = container.songRepo.all()
        progression = all.firstOrNull { it.id == progressionId }
        patterns = container.songRepo.strumPatterns()
        bpm = progression?.defaultBpm ?: 84
        loopTo = ((progression?.bars?.size ?: 4) - 1).coerceAtLeast(0)
        val chordList = container.chordRepo.all()
        chords = chordList.associateBy { it.name }
    }
    LaunchedEffect(ramp, playing) {
        rampController.setBpm(bpm)
        if (playing && ramp) rampController.start() else rampController.stop()
    }

    DisposableEffect(Unit) {
        onDispose {
            playJob?.cancel()
            playing = false
            rampController.stop()
            container.bridge3d.setAutoStrum(false, bpm)
            container.metronome.stop()
        }
    }

    val p = progression
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        StudioTopBar(p?.title ?: "Loop Trainer", onBack = onBack)
        if (p == null) {
            Text("Loading progression...", color = StudioColors.TextSecondary, modifier = Modifier.padding(16.dp))
            return@Column
        }
        val currentBar = p.bars[barIndex.coerceIn(0, p.bars.lastIndex)]
        val currentChord = chords[currentBar.chord]
        val pattern = patterns.firstOrNull { it.id == selectedPatternId } ?: patterns.firstOrNull { it.id == currentBar.strumPatternId } ?: patterns.firstOrNull()
        val displayBpm = if (ramp) liveBpm else bpm

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Live 3D strip
            Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(18.dp)).background(StudioColors.Canvas)) {
                Guitar3DWebViewHost(container.bridge3d, Modifier.fillMaxSize())
            }
            LaunchedEffect(barIndex, currentChord) {
                currentChord?.let { container.bridge3d.setChord(it, 0) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(currentBar.chord, style = MaterialTheme.typography.headlineLarge, color = StudioColors.SpruceAmber)
                Spacer(Modifier.width(12.dp))
                Text("Bar ${barIndex + 1} of ${p.bars.size}", color = StudioColors.TextSecondary)
                Spacer(Modifier.weight(1f))
                Text("$displayBpm BPM", style = tabularStyle(18f, FontWeight.Bold), color = StudioColors.Sapphire)
            }
            // Beat progress bar (16 slots across the bar)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(16) { i ->
                    Box(
                        Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                            .background(if (i <= slot) StudioColors.SpruceAmber else StudioColors.SurfaceElevated)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(currentBar.beats) { b ->
                    Box(Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (b == beatInBar) StudioColors.Sapphire else StudioColors.SurfaceElevated),
                        contentAlignment = Alignment.Center) {
                        Text("${b + 1}", style = tabularStyle(12f), color = if (b == beatInBar) Color.White else StudioColors.TextSecondary)
                    }
                }
            }
            if (pattern != null) {
                SectionTitle(pattern.name, pattern.description)
                StrumGrid(pattern, currentSlot = slot)
            }
            // Bar chips with loop selection
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(p.bars.withIndex().toList()) { (i, bar) ->
                    val inLoop = i in loopFrom..loopTo
                    val isCurrent = i == barIndex
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp))
                            .background(if (isCurrent) StudioColors.SpruceAmber else if (inLoop) StudioColors.Sapphire.copy(alpha = 0.25f) else StudioColors.SurfaceElevated)
                            .clickable {
                                if (barIndex == i) loopFrom = i else loopTo = i
                                barIndex = i
                            }.padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text("${i + 1}. ${bar.chord}", fontWeight = FontWeight.Bold, fontSize = 12.sp,
                            color = if (isCurrent) Color(0xFF1A1206) else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Text("Tap a bar to jump; tap again to set the loop end.", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)

            SectionTitle("Tempo & groove")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tempo", color = StudioColors.TextSecondary, modifier = Modifier.width(64.dp))
                Slider(
                    value = bpm.toFloat(), onValueChange = { bpm = it.roundToInt().coerceIn(30, 220); rampController.setBpm(bpm) },
                    valueRange = 30f..220f,
                    colors = SliderDefaults.colors(thumbColor = StudioColors.SpruceAmber, activeTrackColor = StudioColors.SpruceAmber),
                    modifier = Modifier.weight(1f),
                )
                Text("$bpm", style = tabularStyle(14f, FontWeight.Bold), modifier = Modifier.width(44.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChipLabel("Tempo ramp +5/4 bars", ramp) { ramp = !ramp }
                ChipLabel("Count-in $countIn", countIn > 0) { countIn = if (countIn == 0) 4 else 0 }
                listOf(0.2f, 0.35f, 0.5f, 0.75f, 1f, 1.25f).forEach { v -> ChipLabel("${v}x", speedRatio == v) { speedRatio = v } }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(patterns) { pat -> ChipLabel(pat.name.take(18), selectedPatternId == pat.id) { selectedPatternId = pat.id } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!playing) {
                    PrimaryButton("Play loop", onClick = {
                        playing = true
                        container.haptics.tick()
                        playJob = scope.launch { runLoop(container, p, bpm, rampController, countIn, loopFrom, loopTo, selectedPatternId, patterns, chords, speedRatio,
                            ::setBar) { playing = false } }
                    }, modifier = Modifier.weight(1f))
                } else {
                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(StudioColors.Error)
                        .clickable { playJob?.cancel(); playing = false; rampController.stop(); container.bridge3d.setAutoStrum(false, bpm) }
                        .padding(8.dp), contentAlignment = Alignment.Center) {
                        Text("Stop", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Box(Modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(StudioColors.SurfaceElevated)
                    .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                    .clickable {
                        currentChord?.let { c ->
                            val v = c.primary
                            container.guitarAudio.strum(v.frets, true, speedRatio)
                            container.bridge3d.strum(true, speedRatio)
                        }
                    }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text("Strum chord", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            if (onFollowAlong3D != null) {
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(StudioColors.Sapphire)
                    .clickable { onFollowAlong3D(progressionId) }
                    .padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text("Follow along in 3D (freeze + ghost preview)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            Text("Session ${elapsed / 60}:${(elapsed % 60).toString().padStart(2, '0')} - best BPMs save per progression on Home history.",
                style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)
            Spacer(Modifier.height(10.dp))
        }
    }

}

private suspend fun runLoop(
    container: AppContainer,
    p: Progression,
    startBpm: Int,
    rampController: TempoRampController,
    countInBeats: Int,
    loopFrom: Int,
    loopTo: Int,
    patternId: String,
    patterns: List<StrumPattern>,
    chords: Map<String, com.fretflow.app.domain.model.Chord>,
    speedRatio: Float,
    setBar: (Int, Int, Int) -> Unit,
    onDone: () -> Unit,
) {
    val pattern = patterns.firstOrNull { it.id == patternId } ?: patterns.firstOrNull()
    val startedAt = System.currentTimeMillis()
    var barsPlayed = 0
    try {
        if (countInBeats > 0) {
            val beatMs = 60000L / startBpm.coerceAtLeast(1)
            repeat(countInBeats) { b ->
                container.guitarAudio.playTick(b == 0, 0.85f)
                container.haptics.beat(b == 0)
                kotlinx.coroutines.delay(beatMs)
            }
        }
        while (true) {
            for (barIdx in loopFrom..loopTo.coerceAtMost(p.bars.lastIndex)) {
                val bar = p.bars[barIdx]
                val chord = chords[bar.chord]
                val voicing = chord?.primary
                if (voicing != null && chord != null) {
                    container.bridge3d.setChord(chord, 0)
                }
                val bpmNow = rampController.currentBpm().coerceAtLeast(30)
                val sixteenthMs = (60000.0 / bpmNow / 4).toLong().coerceAtLeast(20)
                // Play 16 slots; strum audio follows the pattern hits.
                for (slotIdx in 0 until 16) {
                    val beat = slotIdx / 4
                    setBar(barIdx, beat, slotIdx)
                    val hit = pattern?.hitAt(slotIdx) ?: "."
                    if (hit == "D" || hit == "A") {
                        container.bridge3d.strum(true, speedRatio)
                        if (voicing != null) container.guitarAudio.strum(voicing.frets, true, speedRatio, palmMute = hit == "X")
                    } else if (hit == "X") {
                        if (voicing != null) container.guitarAudio.strum(voicing.frets, true, speedRatio, palmMute = true)
                    } else if (hit == "U") {
                        container.bridge3d.strum(false, speedRatio)
                        if (voicing != null) container.guitarAudio.strum(voicing.frets, false, speedRatio)
                    }
                    if (slotIdx % 4 == 0) container.haptics.beat(slotIdx == 0)
                    kotlinx.coroutines.delay(sixteenthMs)
                }
                barsPlayed++
                if (barsPlayed % 4 == 0) {
                    // ramp controller handles bpm internally; nothing needed here
                }
            }
        }
    } catch (_: kotlinx.coroutines.CancellationException) {
        // stopped by user
    } finally {
        val seconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
        container.practiceRepo.logSession(
            kind = "progression", refId = p.id, title = p.title,
            seconds = seconds, bpm = rampController.currentBpm(),
            xp = com.fretflow.app.domain.engine.PracticeSessionEngine.xpForSeconds(seconds),
        )
        runCatching {
            val existing = container.database.progressDao().bestById(p.id)
            container.database.progressDao().upsertBest(
                com.fretflow.app.data.local.ProgressionBestEntity(
                    progressionId = p.id, title = p.title,
                    bestBpm = maxOf(existing?.bestBpm ?: 0, rampController.currentBpm()),
                    completions = (existing?.completions ?: 0) + 1,
                    lastPlayedAtMillis = System.currentTimeMillis(),
                )
            )
        }
        onDone()
    }
}

@Composable
fun MetronomeScreen(container: AppContainer, onBack: () -> Unit) {
    val metro = container.metronome
    val running by metro.running.collectAsState()
    val bpm by metro.bpm.collectAsState()
    val subdivision by metro.subdivision.collectAsState()
    val signature by metro.timeSignature.collectAsState()
    val accent by metro.accentFirst.collectAsState()
    val volume by metro.volume.collectAsState()
    var pulse by remember { mutableStateOf(0) }
    var beatLabel by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        // pulse resets via timed decay handled in onBeat callback below
    }
    DisposableEffect(metro) {
        onDispose { /* keep metronome running across nav is intentional */ }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        StudioTopBar("Metronome", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.size(190.dp).clip(CircleShape)
                    .background(if (pulse == 1) StudioColors.SpruceAmber.copy(alpha = 0.25f) else StudioColors.SurfaceElevated)
                    .border(2.dp, if (pulse == 1) StudioColors.SpruceAmber else StudioColors.GlassBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$bpm", style = tabularStyle(52f, FontWeight.ExtraBold))
                    Text("BPM", style = MaterialTheme.typography.labelSmall, color = StudioColors.TextSecondary)
                    if (beatLabel.isNotEmpty()) Text(beatLabel, style = tabularStyle(13f), color = StudioColors.SpruceAmber)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(if (running) StudioColors.Error else StudioColors.Sapphire)
                        .clickable { if (running) metro.stop() else metro.start(); container.haptics.tick() }
                        .padding(horizontal = 26.dp, vertical = 13.dp)
                ) { Text(if (running) "Stop" else "Start", color = Color.White, fontWeight = FontWeight.Bold) }
                Box(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(StudioColors.SurfaceElevated)
                        .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                        .clickable { val t = metro.tapTempo(); if (t != null) beatLabel = "Tap: $t BPM" }
                        .padding(horizontal = 20.dp, vertical = 13.dp)
                ) { Text("Tap tempo", fontWeight = FontWeight.Bold) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tempo", color = StudioColors.TextSecondary, modifier = Modifier.width(64.dp))
                Slider(value = bpm.toFloat(), onValueChange = { metro.setBpm(it.roundToInt()) }, valueRange = 30f..220f,
                    colors = SliderDefaults.colors(thumbColor = StudioColors.SpruceAmber, activeTrackColor = StudioColors.SpruceAmber),
                    modifier = Modifier.weight(1f))
                Text("$bpm", style = tabularStyle(14f, FontWeight.Bold), modifier = Modifier.width(40.dp))
            }
            SectionTitle("Subdivision")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("quarter", "eighth", "triplet", "sixteenth").forEach { s ->
                    ChipLabel(s.replaceFirstChar { it.uppercase() }, subdivision == s) { metro.setSubdivision(s) }
                }
            }
            SectionTitle("Time signature")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("2/4", "3/4", "4/4", "6/8").forEach { s -> ChipLabel(s, signature == s) { metro.setTimeSignature(s) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ChipLabel("Accent beat 1", accent) { metro.setAccentFirst(!accent) }
                Text("Volume", color = StudioColors.TextSecondary)
                Slider(value = volume, onValueChange = { metro.setVolume(it) }, valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = StudioColors.Sapphire, activeTrackColor = StudioColors.Sapphire),
                    modifier = Modifier.weight(1f))
            }
            Text("Beats tick through headphones with haptic pulses on accents. Runs in the background while you practise.", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)
            Spacer(Modifier.height(12.dp))
        }
        // Drive pulse from running state via a ticker (onBeat is haptics-only in container).
        LaunchedEffect(running, bpm) {
            if (!running) { pulse = 0; beatLabel = ""; return@LaunchedEffect }
            val perBeat = metro.subdivisionFactor()
            var count = 0
            while (running) {
                pulse = 1
                beatLabel = "beat ${(count / perBeat) % metro.beatsPerBar() + 1}"
                kotlinx.coroutines.delay((60000.0 / bpm / perBeat).toLong().coerceAtLeast(40))
                pulse = 0
                kotlinx.coroutines.delay((60000.0 / bpm / perBeat * 0.45).toLong().coerceAtLeast(30))
                count++
            }
        }
    }
}

@Composable
fun OneMinuteChangesScreen(container: AppContainer, onBack: () -> Unit) {
    var chords by remember { mutableStateOf<List<com.fretflow.app.domain.model.Chord>>(emptyList()) }
    var first by remember { mutableStateOf<com.fretflow.app.domain.model.Chord?>(null) }
    var second by remember { mutableStateOf<com.fretflow.app.domain.model.Chord?>(null) }
    var running by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(60) }
    var cleanChanges by remember { mutableIntStateOf(0) }
    var currentIsFirst by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        chords = container.chordRepo.all()
        first = chords.firstOrNull { it.name == "Em" }
        second = chords.firstOrNull { it.name == "G" }
    }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        secondsLeft = 60; cleanChanges = 0; currentIsFirst = true
        first?.let { container.bridge3d.setChord(it, 0) }
        val end = System.currentTimeMillis() + 60_000
        while (System.currentTimeMillis() < end) {
            kotlinx.coroutines.delay(250)
            secondsLeft = ((end - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(0)
        }
        running = false
        val a = first; val b = second
        if (a != null) {
            val existing = container.database.progressDao().chordById(a.id)
            container.database.progressDao().upsertChord(
                com.fretflow.app.data.local.ChordProgressEntity(
                    chordId = a.id, chordName = a.name,
                    mastered = existing?.mastered ?: false,
                    practiceSeconds = (existing?.practiceSeconds ?: 0) + 60,
                    bestCleanInMinute = maxOf(existing?.bestCleanInMinute ?: 0, cleanChanges),
                    lastPracticedAtMillis = System.currentTimeMillis(),
                )
            )
        }
        container.practiceRepo.logSession("chordChanges", "${first?.id}-${second?.id}", "${first?.name} <-> ${second?.name}", 60, clean = cleanChanges, xp = cleanChanges)
        container.haptics.success()
    }
    val current = if (currentIsFirst) first else second
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        StudioTopBar("One-Minute Changes", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Switch cleanly between two chords for 60 seconds. Count only changes where every string rings. Personal bests save per chord pair.", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Chord A", style = MaterialTheme.typography.labelSmall, color = StudioColors.TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(chords.take(24)) { c -> ChipLabel(c.name, first?.id == c.id) { first = c } }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Chord B", style = MaterialTheme.typography.labelSmall, color = StudioColors.TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(chords.take(24)) { c -> ChipLabel(c.name, second?.id == c.id) { second = c } }
                    }
                }
            }
            if (current != null) {
                Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(18.dp)).background(StudioColors.Canvas)) {
                    Guitar3DWebViewHost(container.bridge3d, Modifier.fillMaxSize())
                }
                ChordDiagram(frets = current.primary.frets, fingers = current.primary.fingers, barreFret = current.primary.barreFret, modifier = Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$secondsLeft", style = tabularStyle(34f, FontWeight.ExtraBold), color = if (secondsLeft <= 10 && running) StudioColors.Error else StudioColors.SpruceAmber)
                Column {
                    Text("$cleanChanges clean changes", style = tabularStyle(16f, FontWeight.Bold))
                    Text(if (running) "Suggest clean, change lands clean: +1" else "Press start, strum, change, repeat.", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                }
            }
            if (!running) {
                PrimaryButton("Start 60s drill", onClick = { running = true; container.haptics.tick() }, modifier = Modifier.fillMaxWidth())
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Clean change +1", onClick = {
                        cleanChanges++
                        currentIsFirst = !currentIsFirst
                        val next = if (currentIsFirst) first else second
                        next?.let {
                            container.bridge3d.setChord(it, 0)
                            container.guitarAudio.strum(it.primary.frets, true, 1f)
                        }
                        container.haptics.tick()
                    }, modifier = Modifier.weight(1f))
                    Box(Modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(StudioColors.Error).clickable { running = false }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                        Text("Stop", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Text("Current target: ${current?.name ?: ""} - play it clean, then tap Clean change.", color = StudioColors.TextSecondary)
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
