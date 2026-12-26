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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.MainActivity
import com.fretflow.app.audio.MicOnsetDetector
import com.fretflow.app.bridge.Guitar3DWebViewHost
import com.fretflow.app.bridge.WebEvent
import com.fretflow.app.core.components.ChipLabel
import com.fretflow.app.core.components.ChordDiagram
import com.fretflow.app.core.components.PrimaryButton
import com.fretflow.app.core.components.StudioTopBar
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.Chord
import com.fretflow.app.domain.model.MusicTheory
import com.fretflow.app.domain.model.Voicing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class FollowShape(val frets: List<Int>, val fingers: List<Int>, val barre: Int, val label: String)

/**
 * v2.0 Step-by-Step Follow-Along: 3D studio transport for songs and
 * progressions with 0.20x-1.25x ultra-slow speeds, Step-by-Step Freeze
 * (finger-order animation + Next button), look-ahead ghost preview of the
 * next chord, a beat ribbon, and mic Wait-For-Me that holds the playhead
 * until your strum lands. The 3D right hand performs every pattern hit.
 */
@Composable
fun FollowAlongScreen(container: AppContainer, source: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("Follow Along") }
    var loopChords by remember { mutableStateOf<List<String>>(emptyList()) }
    var shapes by remember { mutableStateOf<Map<String, FollowShape>>(emptyMap()) }
    var patternId by remember { mutableStateOf("island") }
    var starterBpm by remember { mutableStateOf(50) }
    var targetBpm by remember { mutableStateOf(96) }
    var capo by remember { mutableStateOf(0) }

    var barIndex by remember { mutableStateOf(0) }
    var beatInBar by remember { mutableStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var frozen by remember { mutableStateOf(false) }
    var awaitingStrum by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(0.5f) }
    var stage by remember { mutableStateOf(1) }
    var freezeStep by remember { mutableStateOf(true) }
    var waitForMe by remember { mutableStateOf(false) }
    var useRightHand by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("Press play when ready.") }
    var loopsDone by remember { mutableStateOf(0) }
    var logged by remember { mutableStateOf(false) }
    val startedAt = remember { System.currentTimeMillis() }
    val mic = remember { MicOnsetDetector() }

    val settings by container.settingsStore.settings.collectAsState(initial = com.fretflow.app.data.prefs.AppSettings())
    val v2prefs by container.v2Prefs.prefs.collectAsState(initial = com.fretflow.app.data.prefs.V2Prefs())

    val bpmNow = remember(starterBpm, targetBpm, stage) {
        val f = when (stage) { 1 -> 0.35f; 2 -> 0.65f; else -> 1f }
        (starterBpm + (targetBpm - starterBpm) * f).toInt().coerceIn(30, 220)
    }

    fun shapeFor(name: String): FollowShape? = shapes[name]

    fun applyBar(idx: Int, animate: Boolean) {
        val chords = loopChords
        if (chords.isEmpty()) return
        val safe = ((idx % chords.size) + chords.size) % chords.size
        val name = chords[safe]
        val shape = shapeFor(name) ?: return
        val voicing = Voicing(shape.label, shape.frets, shape.fingers, shape.barre)
        val rootPc = MusicTheory.parseRoot(name)?.first ?: 0
        container.bridge3d.setChord(name, voicing, rootPc, shape.label)
        val nextName = chords[(safe + 1) % chords.size]
        val next = shapeFor(nextName)
        if (next != null) container.bridge3d.setNextChord(next.frets, next.fingers, next.barre)
        if (animate) {
            container.bridge3d.animateFingerOrder(shape.frets, shape.fingers, shape.barre, speed.coerceAtLeast(0.5f))
        }
    }

    // Resolve content + voicings.
    LaunchedEffect(source) {
        val allChords = container.chordRepo.all()
        val byName = allChords.associateBy { it.name.lowercase() }
        val patterns = container.songRepo.strumPatterns()
        if (source.startsWith("song:")) {
            val song = container.beginnerSongRepo.byId(source.removePrefix("song:"))
            if (song != null) {
                title = song.title
                loopChords = song.progressionLoop
                patternId = song.strumPatternId
                starterBpm = song.starterBpm
                targetBpm = song.targetBpm
                capo = song.capo
            }
        } else if (source.startsWith("prog:")) {
            val prog = container.songRepo.all().firstOrNull { it.id == source.removePrefix("prog:") }
            if (prog != null) {
                title = prog.title
                loopChords = prog.bars.map { it.chord }
                patternId = prog.bars.firstOrNull()?.strumPatternId ?: "island"
                starterBpm = prog.defaultBpm
                targetBpm = prog.defaultBpm
            }
        }
        val resolved = mutableMapOf<String, FollowShape>()
        for (name in loopChords.toSet()) {
            val chord: Chord? = byName[name.lowercase()]
            val v = chord?.primary
            if (chord != null && v != null) {
                resolved[name] = FollowShape(v.frets, v.fingers, v.barreFret, v.label)
            } else {
                val mega = container.megaChordRepo.firstFor(name)
                if (mega != null) {
                    resolved[name] = FollowShape(mega.frets, mega.fingers, mega.barreFret, mega.chordName)
                }
            }
        }
        shapes = resolved
        @Suppress("UNUSED_EXPRESSION")
        patterns
    }

    LaunchedEffect(loopChords, shapes) {
        if (loopChords.isNotEmpty() && shapes.isNotEmpty()) applyBar(0, animate = false)
    }

    // 3D events -> audio/haptics (right-hand strings, finger placements).
    LaunchedEffect(container.bridge3d) {
        container.bridge3d.events.collect { ev ->
            when (ev) {
                is WebEvent.RightHandString -> {
                    val name = loopChords.getOrNull(barIndex)
                    val fret = name?.let { shapes[it]?.frets?.getOrNull(ev.stringIndex) } ?: 0
                    if (fret >= 0) container.guitarAudio.playString(ev.stringIndex, fret, ev.velocity.coerceIn(0.2f, 1.2f))
                }
                is WebEvent.FingerPlaced -> container.haptics.tick()
                is WebEvent.FinishApplied -> Unit
                else -> Unit
            }
        }
    }

    LaunchedEffect(v2prefs.guitarFinish) { container.bridge3d.setFinish(v2prefs.guitarFinish) }
    LaunchedEffect(settings.leftHanded) { container.bridge3d.setMirror(settings.leftHanded) }

    // Transport loop. Beat = quarter note at bpmNow/speed.
    LaunchedEffect(playing, bpmNow, speed, patternId, useRightHand) {
        if (!playing) return@LaunchedEffect
        val patterns = container.songRepo.strumPatterns()
        val pattern = patterns.firstOrNull { it.id == patternId } ?: patterns.firstOrNull()
        while (playing) {
            if (frozen || awaitingStrum) { delay(80); continue }
            val chords = loopChords
            if (chords.isEmpty()) { delay(120); continue }
            val beatMs = (60000.0 / bpmNow.coerceAtLeast(1) / speed.coerceAtLeast(0.05f)).toLong().coerceAtLeast(60)
            val slot = beatInBar * 4
            val hit = pattern?.hitAt(slot) ?: "D"
            val shape = shapeFor(chords[barIndex % chords.size])
            when (hit) {
                "D", "A" -> {
                    if (useRightHand) container.bridge3d.rightHandGesture("down", 0.95f, (beatMs / 1000f * 0.9f).coerceIn(0.12f, 0.8f))
                    else container.bridge3d.strum(true, speed)
                    if (!useRightHand) shape?.let { container.guitarAudio.strum(it.frets, true, speed) }
                    container.haptics.beat(beatInBar == 0)
                }
                "U" -> {
                    if (useRightHand) container.bridge3d.rightHandGesture("up", 0.8f, (beatMs / 1000f * 0.9f).coerceIn(0.12f, 0.8f))
                    else container.bridge3d.strum(false, speed)
                    if (!useRightHand) shape?.let { container.guitarAudio.strum(it.frets, false, speed) }
                }
                "X", "x" -> {
                    if (useRightHand) container.bridge3d.rightHandGesture("mute", 0.6f, 0.22f)
                    shape?.let { container.guitarAudio.strum(it.frets, true, speed, palmMute = true) }
                }
                else -> Unit
            }
            delay(beatMs)
            if (!playing) break
            beatInBar++
            if (beatInBar >= 4) {
                beatInBar = 0
                val next = barIndex + 1
                if (next >= chords.size) loopsDone++
                barIndex = next % chords.size
                applyBar(barIndex, animate = freezeStep)
                if (freezeStep) {
                    frozen = true
                    status = "Freeze: ${chords[barIndex]} - place your fingers, then tap Next."
                } else if (waitForMe) {
                    awaitingStrum = true
                    status = "Wait-For-Me: strum ${chords[barIndex]} when you're ready."
                    mic.start(scope) {
                        if (awaitingStrum) {
                            awaitingStrum = false
                            status = "Nice - keeping time."
                            container.haptics.lockOn()
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            mic.stop()
            container.bridge3d.clearNextChord()
            container.bridge3d.cancelFingerOrder()
        }
    }

    fun logPracticed() {
        if (logged) return
        val seconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
        if (seconds < 10) return
        logged = true
        scope.launch {
            container.practiceRepo.logSession("followalong", source, title, seconds, bpmNow, clean = 1, xp = 40 + loopsDone * 10)
        }
    }

    val currentName = loopChords.getOrNull(barIndex) ?: ""
    val currentShape = shapes[currentName]
    val nextName = loopChords.getOrNull((barIndex + 1) % loopChords.size.coerceAtLeast(1)) ?: ""
    val nextShape = shapes[nextName]

    Column(Modifier.fillMaxSize().background(StudioColors.Canvas)) {
        StudioTopBar(title = title, onBack = { logPracticed(); onBack() })
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Guitar3DWebViewHost(container.bridge3d, Modifier.fillMaxSize())
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(StudioColors.GlassFill)
                .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Beat ribbon + loop position
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                for (b in 0..3) {
                    Box(
                        Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(99.dp))
                            .background(if (b == beatInBar && playing) StudioColors.SpruceAmber else StudioColors.SurfaceElevated),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text("$bpmNow BPM - ${speed}x", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                loopChords.forEachIndexed { i, name ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                            .background(if (i == barIndex) StudioColors.Sapphire.copy(alpha = 0.35f) else StudioColors.SurfaceElevated)
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(name, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            color = if (i == barIndex) Color.White else StudioColors.TextSecondary)
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(currentName, fontSize = 20.sp, fontWeight = FontWeight.Black, color = StudioColors.SpruceAmber)
                    Text(
                        if (capo > 0) "Capo $capo - $status" else status,
                        fontSize = 12.sp, color = StudioColors.TextSecondary,
                    )
                }
                val cur = currentShape
                if (cur != null) {
                    ChordDiagram(
                        frets = cur.frets, fingers = cur.fingers, barreFret = cur.barre,
                        modifier = Modifier.width(86.dp).height(104.dp),
                    )
                }
                if (nextShape != null && nextName != currentName) {
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Next", fontSize = 10.sp, color = StudioColors.TextTertiary, fontWeight = FontWeight.Bold)
                        ChordDiagram(
                            frets = nextShape.frets, fingers = nextShape.fingers, barreFret = nextShape.barre,
                            modifier = Modifier.width(64.dp).height(78.dp),
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(0.20f, 0.35f, 0.50f, 0.75f, 1.00f, 1.25f).forEach { v ->
                    ChipLabel("${v}x", speed == v) { speed = v }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ChipLabel("Stage 1", stage == 1) { stage = 1 }
                ChipLabel("Stage 2", stage == 2) { stage = 2 }
                ChipLabel("Stage 3", stage == 3) { stage = 3 }
                if (targetBpm > starterBpm) {
                    Text("tempo ladder", fontSize = 10.sp, color = StudioColors.TextTertiary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ChipLabel("Step Freeze", freezeStep) { freezeStep = !freezeStep; if (!freezeStep) frozen = false }
                ChipLabel("Wait-For-Me mic", waitForMe) {
                    waitForMe = !waitForMe
                    if (waitForMe) {
                        (context as? MainActivity)?.requestMicPermission {}
                        status = "Mic armed - playheads wait for your strum."
                    } else {
                        awaitingStrum = false
                        mic.stop()
                    }
                }
                ChipLabel("3D right hand", useRightHand) { useRightHand = !useRightHand }
            }

            if (frozen) {
                PrimaryButton(text = "Next chord", onClick = {
                    frozen = false
                    status = "Playing..."
                    container.haptics.tick()
                }, modifier = Modifier.fillMaxWidth())
            } else if (awaitingStrum) {
                PrimaryButton(text = "Strum ${currentName} to continue", onClick = {
                    awaitingStrum = false
                    mic.stop()
                    status = "Got it - keeping time."
                }, modifier = Modifier.fillMaxWidth())
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(
                        text = if (playing) "Pause" else "Play",
                        onClick = {
                            playing = !playing
                            status = if (playing) "Playing..." else "Paused."
                            if (playing) container.haptics.tick()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(StudioColors.SurfaceElevated)
                            .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                            .clickable { barIndex = 0; beatInBar = 0; applyBar(0, animate = freezeStep); if (freezeStep) frozen = true }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Restart loop", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
                }
            }
            if (loopsDone > 0) {
                Text("Loops completed: $loopsDone", fontSize = 11.sp, color = StudioColors.TextTertiary)
            }
        }
    }
}
