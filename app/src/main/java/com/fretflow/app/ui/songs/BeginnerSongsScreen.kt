package com.fretflow.app.ui.songs

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.core.components.ChipLabel
import com.fretflow.app.core.components.GlassCard
import com.fretflow.app.core.components.PrimaryButton
import com.fretflow.app.core.components.SectionTitle
import com.fretflow.app.core.components.StudioTopBar
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.BeginnerSong
import kotlinx.coroutines.launch

@Composable
private fun coverPainterResId(asset: String): Int {
    val context = LocalContext.current
    val name = asset.removeSuffix(".webp").removeSuffix(".png")
    return remember(name) { context.resources.getIdentifier(name, "drawable", context.packageName) }
}

/** Beginner Songs Library (v2.0): 22 structured tutorials, Chasing Cars first. */
@Composable
fun BeginnerSongsScreen(container: AppContainer, onBack: () -> Unit, onOpenSong: (String) -> Unit) {
    var songs by remember { mutableStateOf<List<BeginnerSong>>(emptyList()) }
    var filter by remember { mutableStateOf(0) } // 0 all, 1 beginner, 2 intermediate+

    LaunchedEffect(Unit) { songs = container.beginnerSongRepo.all() }
    val visible = songs.filter { when (filter) { 1 -> it.difficulty <= 1; 2 -> it.difficulty >= 2; else -> true } }

    Column(Modifier.fillMaxSize().background(StudioColors.Canvas)) {
        StudioTopBar(title = "Beginner Songs", onBack = onBack)
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("22 songs you can actually finish. Each one is a looped progression with coaching, tempo stages and a follow-along mode in the 3D studio.",
                    style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChipLabel("All songs", filter == 0) { filter = 0 }
                    ChipLabel("First songs", filter == 1) { filter = 1 }
                    ChipLabel("Next level", filter == 2) { filter = 2 }
                }
                Spacer(Modifier.height(2.dp))
            }
            items(visible) { song ->
                SongCard(song) { onOpenSong(song.id) }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SongCard(song: BeginnerSong, onClick: () -> Unit) {
    val resId = coverPainterResId(song.coverAsset)
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (resId != 0) {
                Image(
                    painterResource(resId), contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(76.dp).clip(RoundedCornerShape(14.dp)),
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(song.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(song.styleNote, fontSize = 12.sp, color = StudioColors.TextSecondary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "${song.targetBpm} BPM target - ${song.minutes} min - ${song.xp} XP" +
                        if (song.capo > 0) " - Capo ${song.capo}" else "",
                    fontSize = 11.5.sp, color = StudioColors.TextTertiary,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Level ${song.difficulty}", fontSize = 11.sp, fontWeight = FontWeight.Black, color = StudioColors.SpruceAmber)
                Text(song.progressionLoop.joinToString(" "), fontSize = 11.sp, color = StudioColors.TextSecondary)
            }
        }
    }
}

/** Song detail: progression loop, sections, coaching, transitions, tempo stages. */
@Composable
fun SongDetailScreen(
    container: AppContainer,
    songId: String,
    onBack: () -> Unit,
    onFollowAlong: (String) -> Unit,
    onOpenTab: (String) -> Unit,
) {
    var song by remember { mutableStateOf<BeginnerSong?>(null) }
    var stage by remember { mutableStateOf(1) }
    var practiced by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(songId) { song = container.beginnerSongRepo.byId(songId) }
    val s = song

    Column(Modifier.fillMaxSize().background(StudioColors.Canvas)) {
        StudioTopBar(title = s?.title ?: "Song", onBack = onBack)
        if (s == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Loading song...", color = StudioColors.TextSecondary)
            }
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                val resId = coverPainterResId(s.coverAsset)
                if (resId != 0) {
                    Image(
                        painterResource(resId), contentDescription = s.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(20.dp)),
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Text(s.styleNote, style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Target ${s.targetBpm} BPM - starts at ${s.starterBpm} BPM" +
                        if (s.capo > 0) " - Capo fret ${s.capo}" else " - no capo",
                    fontSize = 12.sp, color = StudioColors.TextTertiary,
                )
            }
            item {
                SectionTitle("The loop", "One progression, repeated until it is automatic.")
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(StudioColors.SurfacePrimary).border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    s.progressionLoop.forEach { chord ->
                        Box(
                            Modifier.clip(RoundedCornerShape(10.dp)).background(StudioColors.Sapphire.copy(alpha = 0.22f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(chord, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            if (s.coaching.isNotEmpty()) {
                item {
                    SectionTitle("Coaching notes")
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        s.coaching.forEach { tip ->
                            GlassCard(Modifier.fillMaxWidth()) {
                                Text(tip, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
            if (s.transitions.isNotEmpty()) {
                item {
                    SectionTitle("Smooth chord changes", "Anchor fingers do the travelling for you.")
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        s.transitions.forEach { t ->
                            GlassCard(Modifier.fillMaxWidth()) {
                                Text(
                                    "${t.from} -> ${t.to}  (anchor finger ${t.anchorFinger})",
                                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = StudioColors.SpruceAmber,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(t.tip, style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                            }
                        }
                    }
                }
            }
            item {
                SectionTitle("Tempo stages", "Stage 1 is deliberately slow. Speed is the last ingredient.")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.tempoStages.forEach { st ->
                        ChipLabel(st.label, stage == st.stage) { stage = st.stage }
                    }
                }
                Spacer(Modifier.height(6.dp))
                val factor = s.tempoStages.firstOrNull { it.stage == stage }?.bpmFactor ?: 1f
                val bpm = (s.starterBpm + (s.targetBpm - s.starterBpm) * factor).toInt().coerceIn(s.starterBpm, s.targetBpm)
                Text("Practice tempo: $bpm BPM", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
            if (s.sections.isNotEmpty()) {
                item {
                    SectionTitle("Structure")
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        s.sections.forEach { section ->
                            GlassCard(Modifier.fillMaxWidth()) {
                                Text(section.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.height(6.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    items(section.bars) { bar ->
                                        Box(
                                            Modifier.clip(RoundedCornerShape(8.dp)).background(StudioColors.SurfaceElevated)
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                        ) { Text(bar.chord, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                PrimaryButton(text = "Follow along in 3D", onClick = { onFollowAlong(s.id) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(StudioColors.SurfaceElevated)
                            .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                            .clickable { onOpenTab(s.id) }.padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Open tab player", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (practiced) StudioColors.Success.copy(alpha = 0.25f) else StudioColors.SurfaceElevated)
                            .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                            .clickable {
                                if (!practiced) {
                                    practiced = true
                                    scope.launch {
                                        container.practiceRepo.logSession("song", s.id, s.title, 60, s.targetBpm, clean = 1, xp = s.xp)
                                    }
                                    container.haptics.tick()
                                }
                            }.padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (practiced) "Practiced (+${s.xp} XP)" else "Mark practiced",
                            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
