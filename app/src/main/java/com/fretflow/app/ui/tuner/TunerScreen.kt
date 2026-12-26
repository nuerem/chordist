package com.fretflow.app.ui.tuner

import android.Manifest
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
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
import com.fretflow.app.core.components.TunerArc
import com.fretflow.app.core.components.WaveformView
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.core.theme.tabularStyle
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.MusicTheory
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TunerScreen(container: AppContainer) {
    val tuner = container.tuner
    val reading by tuner.reading.collectAsState()
    val listening by tuner.listening.collectAsState()
    val tuning by tuner.tuning.collectAsState()
    var permissionGranted by androidx.compose.runtime.remember { mutableStateOf(tuner.hasPermission()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        if (granted) tuner.start()
    }

    LaunchedEffect(Unit) {
        if (tuner.hasPermission()) { permissionGranted = true; tuner.start() }
    }
    DisposableEffect(Unit) { onDispose { tuner.stop() } }

    val stringNames = listOf("E", "A", "D", "G", "B", "e")
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Chromatic Tuner", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(999.dp))
                    .background(if (listening) StudioColors.Success.copy(alpha = 0.16f) else StudioColors.SurfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(if (listening) "Listening" else "Mic idle", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    color = if (listening) StudioColors.Success else StudioColors.TextSecondary)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!permissionGranted) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(painterResource(R.drawable.ic_volume), null, tint = StudioColors.SpruceAmber, modifier = Modifier.size(28.dp))
                        Text("Microphone permission needed", style = MaterialTheme.typography.titleMedium)
                        Text("The tuner listens on-device with a YIN pitch engine. Audio never leaves the phone and nothing is recorded.", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                        PrimaryButton("Allow microphone", onClick = { launcher.launch(Manifest.permission.RECORD_AUDIO) }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        when {
                            reading.nearestNote.isNotEmpty() -> reading.nearestNote
                            else -> "--"
                        },
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 54.sp),
                        color = if (reading.locked) StudioColors.Success else MaterialTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(if (reading.frequency > 0) "${reading.frequency.roundToInt()} Hz" else "-- Hz", style = tabularStyle(14f))
                        Text(if (reading.targetFreq > 0) "target ${reading.targetFreq.roundToInt()} Hz" else "pluck a string", style = tabularStyle(12f), color = StudioColors.TextSecondary)
                    }
                    TunerArc(cents = reading.cents, locked = reading.locked, modifier = Modifier.fillMaxWidth().height(150.dp))
                    val centsRounded = reading.cents.roundToInt()
                    Text(
                        when {
                            reading.frequency <= 0 -> "Waiting for a note..."
                            reading.locked -> "In tune - locked within 3 cents"
                            centsRounded > 3 -> "+$centsRounded cents - tune down"
                            centsRounded < -3 -> "$centsRounded cents - tune up"
                            else -> "${if (centsRounded > 0) "+" else ""}$centsRounded cents"
                        },
                        style = tabularStyle(14f, FontWeight.Bold),
                        color = if (reading.locked) StudioColors.Success else if (abs(reading.cents) <= 10) StudioColors.SpruceAmber else StudioColors.Error,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("Clarity ${(reading.clarity * 100).roundToInt()}%", style = tabularStyle(11f), color = StudioColors.TextTertiary)
                }
            }
            WaveformView(reading.samples, color = if (reading.locked) StudioColors.Success else StudioColors.Sapphire)
            SectionTitle("Tuning", "Tap a peg to hear its reference pitch.")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(MusicTheory.TUNINGS) { t -> ChipLabel(t.name, tuning.id == t.id) { tuner.setTuning(t); container.haptics.tick() } }
            }
            Text(tuning.description, style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                tuning.openMidi.forEachIndexed { idx, midi ->
                    val active = reading.nearestString == idx
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape)
                                .background(if (active) StudioColors.Sapphire.copy(alpha = 0.25f) else StudioColors.SurfaceElevated)
                                .border(if (active) 2.dp else 1.dp, if (active) StudioColors.Sapphire else StudioColors.GlassBorder, CircleShape)
                                .clickable { tuner.playReference(idx); container.haptics.tick() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(stringNames[idx], fontWeight = FontWeight.Bold, fontSize = 17.sp, color = if (active) Color(0xFF9CC8FF) else MaterialTheme.colorScheme.onSurface)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(MusicTheory.midiToFreq(midi).roundToInt().toString() + " Hz", style = tabularStyle(10f), color = StudioColors.TextTertiary)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(if (listening) "Stop listening" else "Start listening", onClick = {
                    if (listening) tuner.stop() else {
                        if (permissionGranted) tuner.start() else launcher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }, modifier = Modifier.weight(1f))
            }
            Text("Tip: tune segment by segment, low E first. The gauge locks green within +/- 3 cents and pulses haptically.", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)
            Spacer(Modifier.height(10.dp))
        }
    }
}

