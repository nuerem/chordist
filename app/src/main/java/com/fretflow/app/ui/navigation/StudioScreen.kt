package com.fretflow.app.ui.navigation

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.fretflow.app.bridge.WebEvent
import com.fretflow.app.core.components.ChipLabel
import com.fretflow.app.core.components.FingerLegend
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.CameraView
import com.fretflow.app.domain.model.Chord
import com.fretflow.app.domain.model.HandStyle
import com.fretflow.app.domain.model.HighlightMode
import kotlinx.coroutines.launch

/**
 * Immersive fullscreen 3D trainer: the Three.js studio with native controls
 * for camera POV, hand style, highlight mode, mirror, exposure and strumming.
 * Chord selection feeds the same bridge the lesson drills use.
 */
@Composable
fun StudioScreen(container: AppContainer, onBack: () -> Unit) {
    val settings by container.settingsStore.settings.collectAsState(initial = com.fretflow.app.data.prefs.AppSettings())
    var chords by remember { mutableStateOf<List<Chord>>(emptyList()) }
    var selectedChord by remember { mutableStateOf<Chord?>(null) }
    var voicingIndex by remember { mutableStateOf(0) }
    var camera by remember { mutableStateOf(settings.defaultCamera) }
    var handStyle by remember { mutableStateOf(settings.handStyle) }
    var highlight by remember { mutableStateOf(settings.highlightMode) }
    var mirror by remember { mutableStateOf(settings.leftHanded) }
    var exposure by remember { mutableStateOf(1.12f) }
    var speed by remember { mutableStateOf(1.0f) }
    var status by remember { mutableStateOf("Loading studio...") }
    val v2prefs by container.v2Prefs.prefs.collectAsState(initial = com.fretflow.app.data.prefs.V2Prefs())
    var finish by remember { mutableStateOf("sitka") }

    LaunchedEffect(Unit) {
        chords = container.chordRepo.all()
        selectedChord = chords.firstOrNull { it.name == "G" } ?: chords.firstOrNull()
    }

    LaunchedEffect(container.bridge3d) {
        container.bridge3d.events.collect { ev ->
            when (ev) {
                is WebEvent.Ready -> { status = "Studio ready"; syncAll(container, selectedChord, voicingIndex, camera, handStyle, highlight, mirror, exposure) }
                is WebEvent.SceneReady -> { status = "Studio ready"; syncAll(container, selectedChord, voicingIndex, camera, handStyle, highlight, mirror, exposure) }
                is WebEvent.StringPlucked -> {
                    val c = selectedChord
                    val fret = c?.voicings?.getOrNull(voicingIndex)?.frets?.getOrElse(ev.stringIndex) { 0 } ?: 0
                    container.guitarAudio.playString(ev.stringIndex, if (fret < 0) 0 else fret, ev.velocity)
                }
                is WebEvent.StrumStep -> {
                    val c = selectedChord
                    val fret = c?.voicings?.getOrNull(voicingIndex)?.frets?.getOrElse(ev.stringIndex) { 0 } ?: 0
                    if (fret >= 0) container.guitarAudio.playString(ev.stringIndex, fret, 0.95f)
                }
                is WebEvent.RightHandString -> {
                    val c = selectedChord
                    val fret = c?.voicings?.getOrNull(voicingIndex)?.frets?.getOrElse(ev.stringIndex) { 0 } ?: 0
                    container.guitarAudio.playString(ev.stringIndex, if (fret < 0) 0 else fret, ev.velocity.coerceIn(0.2f, 1.2f))
                }
                is WebEvent.FingerPlaced -> container.haptics.tick()
                is WebEvent.FinishApplied -> status = "Finish: ${com.fretflow.app.data.prefs.GuitarFinishes.label(ev.finish)}"
                is WebEvent.WebglUnavailable -> status = "3D unavailable on this device - audio still works."
                else -> Unit
            }
        }
    }

    LaunchedEffect(selectedChord, voicingIndex) {
        selectedChord?.let { container.bridge3d.setChord(it, voicingIndex) }
    }
    LaunchedEffect(camera) { container.bridge3d.setCamera(CameraView.toWire(camera)) }
    LaunchedEffect(handStyle) {
        container.bridge3d.setHandMode(when (handStyle) {
            HandStyle.FULL -> "full"; HandStyle.GHOST -> "ghost"; HandStyle.MARKERS -> "markers"
        })
    }
    LaunchedEffect(highlight) {
        container.bridge3d.setHighlight(when (highlight) {
            HighlightMode.FINGER -> "finger"; HighlightMode.NOTE -> "note"; HighlightMode.INTERVAL -> "interval"
        })
    }
    LaunchedEffect(mirror) { container.bridge3d.setMirror(mirror) }
    LaunchedEffect(exposure) { container.bridge3d.setExposure(exposure) }
    LaunchedEffect(settings.fretFocusLighting) { container.bridge3d.setFretFocus(settings.fretFocusLighting) }
    LaunchedEffect(v2prefs.guitarFinish) {
        finish = v2prefs.guitarFinish
        container.bridge3d.setFinish(finish)
    }

    Column(Modifier.fillMaxSize().background(StudioColors.Canvas)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_back), contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text("3D Guitar Trainer", style = MaterialTheme.typography.titleLarge)
                Text(status, style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
            }
            Text(selectedChord?.name ?: "", style = MaterialTheme.typography.headlineMedium, color = StudioColors.SpruceAmber)
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            Guitar3DWebViewHost(container.bridge3d, Modifier.fillMaxSize())
        }

        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(StudioColors.GlassFill)
                .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(chords.filter { it.name in listOf("Em", "Am", "C", "G", "D", "E", "A", "F", "Dm", "Bm", "A7", "Dsus4") }) { c ->
                    ChipLabel(c.name, selectedChord?.name == c.name) { selectedChord = c; voicingIndex = 0; container.haptics.tick() }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(0.20f to "0.20x", 0.35f to "0.35x", 0.5f to "0.5x", 0.75f to "0.75x", 1.0f to "1.0x", 1.25f to "1.25x").forEach { (v, label) ->
                    ChipLabel(label, speed == v) { speed = v }
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(StudioColors.Sapphire).clickable {
                        container.bridge3d.strum(true, speed); container.haptics.tick()
                    }.padding(horizontal = 16.dp, vertical = 10.dp)
                ) { Text("Strum down", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                Box(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(StudioColors.SurfaceElevated)
                        .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(12.dp))
                        .clickable { container.bridge3d.strum(false, speed) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) { Text("Up", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CameraView.entries.forEach { v ->
                    ChipLabel(v.label, camera == v) { camera = v }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HandStyle.entries.forEach { h -> ChipLabel(h.label, handStyle == h) { handStyle = h } }
                ChipLabel(if (mirror) "Left-handed" else "Right-handed", mirror) { mirror = !mirror }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HighlightMode.entries.forEach { h -> ChipLabel(h.label, highlight == h) { highlight = h } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Right hand", fontSize = 12.sp, color = StudioColors.TextSecondary, modifier = Modifier.width(70.dp))
                ChipLabel("Down", false) { container.bridge3d.rightHandGesture("down", 1f, 0.34f) }
                ChipLabel("Up", false) { container.bridge3d.rightHandGesture("up", 0.85f, 0.34f) }
                ChipLabel("Mute", false) { container.bridge3d.rightHandGesture("mute", 0.7f, 0.3f) }
                ChipLabel("Arpeggio", false) { container.bridge3d.rightHandGesture("arpeggio", 0.95f, 0.9f) }
                ChipLabel("Palm-mute", false) { container.bridge3d.rightHandGesture("palmMute", 0.8f, 0.4f) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Finish", fontSize = 12.sp, color = StudioColors.TextSecondary, modifier = Modifier.width(70.dp))
                com.fretflow.app.data.prefs.GuitarFinishes.ALL.forEach { (id, label) ->
                    ChipLabel(label, finish == id) {
                        finish = id
                        container.bridge3d.setFinish(id)
                        container.scope.launch { container.v2Prefs.setFinish(id) }
                        container.haptics.tick()
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Exposure", fontSize = 12.sp, color = StudioColors.TextSecondary, modifier = Modifier.width(64.dp))
                Slider(
                    value = exposure, onValueChange = { exposure = it },
                    valueRange = 0.7f..1.5f,
                    colors = SliderDefaults.colors(thumbColor = StudioColors.SpruceAmber, activeTrackColor = StudioColors.SpruceAmber),
                    modifier = Modifier.weight(1f),
                )
            }
            FingerLegend()
            val c = selectedChord
            if (c != null && c.voicings.isNotEmpty()) {
                Text(c.voicings[voicingIndex.coerceIn(0, c.voicings.lastIndex)].label + " - " + c.tip,
                    style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

private fun syncAll(
    container: AppContainer, chord: Chord?, voicingIndex: Int, camera: CameraView,
    hand: HandStyle, highlight: HighlightMode, mirror: Boolean, exposure: Float,
) {
    chord?.let { container.bridge3d.setChord(it, voicingIndex) }
    container.bridge3d.setCamera(CameraView.toWire(camera))
    container.bridge3d.setHandMode(when (hand) { HandStyle.FULL -> "full"; HandStyle.GHOST -> "ghost"; HandStyle.MARKERS -> "markers" })
    container.bridge3d.setHighlight(when (highlight) { HighlightMode.FINGER -> "finger"; HighlightMode.NOTE -> "note"; HighlightMode.INTERVAL -> "interval" })
    container.bridge3d.setMirror(mirror)
    container.bridge3d.setExposure(exposure)
}
