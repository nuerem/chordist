package com.fretflow.app.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.R
import com.fretflow.app.core.components.GlassCard
import com.fretflow.app.core.components.MetricRing
import com.fretflow.app.core.components.SectionTitle
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.core.theme.tabularStyle
import com.fretflow.app.data.local.PracticeSessionEntity
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.Lesson
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenLesson: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenChords: () -> Unit,
    onOpenSongs: () -> Unit = {},
    onOpenTabs: () -> Unit = {},
    onOpenImporter: () -> Unit = {},
) {
    val settings by container.settingsStore.settings.collectAsState(initial = com.fretflow.app.data.prefs.AppSettings())
    val sessions by container.practiceRepo.recent(120).collectAsState(initial = emptyList())
    val lessonProg by container.practiceRepo.lessonProgress().collectAsState(initial = emptyList())
    val chordProg by container.practiceRepo.chordProgress().collectAsState(initial = emptyList())
    var lessons by remember { mutableStateOf<List<Lesson>>(emptyList()) }
    LaunchedEffect(Unit) { lessons = container.lessonRepo.all() }

    val now = System.currentTimeMillis()
    val dayMs = 24L * 3600 * 1000
    val todaySec = sessions.filter { now - it.startedAtMillis < dayMs }.sumOf { it.durationSeconds }
    val weekSec = sessions.filter { now - it.startedAtMillis < 7 * dayMs }.sumOf { it.durationSeconds }
    val goalSec = settings.dailyGoalMinutes * 60
    val streak = computeStreak(sessions)
    val nextLesson = lessons.firstOrNull { l -> lessonProg.none { it.lessonId == l.id && it.finished } } ?: lessons.firstOrNull()
    val totalXp = (sessions.sumOf { it.xpEarned } + lessonProg.sumOf { it.xpEarned })

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(StudioColors.SurfaceElevated),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_guitar), null, tint = StudioColors.SpruceAmber, modifier = Modifier.size(26.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("FretFlow 3D", style = MaterialTheme.typography.headlineMedium)
                Text("Your hands, the neck, the sound.", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
            }
            androidx.compose.material3.IconButton(onClick = onOpenSettings) {
                Icon(painterResource(R.drawable.ic_settings), "Settings", tint = MaterialTheme.colorScheme.onSurface)
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MetricRing(
                    progress = if (goalSec > 0) todaySec.toFloat() / goalSec else 0f,
                    centerTop = "${todaySec / 60}",
                    centerBottom = "min today",
                )
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_flame), null, tint = StudioColors.SpruceAmber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("$streak day streak", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    Text("Goal ${settings.dailyGoalMinutes} min daily - ${weekSec / 60} min this week", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                    Text("$totalXp XP earned", style = tabularStyle(12f), color = StudioColors.Sapphire)
                    Text("${chordProg.count { it.mastered }} chords mastered", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                }
            }
            Spacer(Modifier.height(14.dp))
            SectionTitle("This week")
            Spacer(Modifier.height(8.dp))
            WeekBarChart(sessions)
        }

        if (nextLesson != null) {
            GlassCard(Modifier.fillMaxWidth(), onClick = { onOpenLesson(nextLesson.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(StudioColors.Sapphire.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_learn), null, tint = Color(0xFF9CC8FF), modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("RESUME LESSON", style = MaterialTheme.typography.labelSmall, color = StudioColors.Sapphire)
                        Text(nextLesson.title, style = MaterialTheme.typography.titleMedium)
                        Text("${nextLesson.module} - ${nextLesson.minutes} min - ${nextLesson.xp} XP", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                    }
                    Icon(painterResource(R.drawable.ic_play_circle), null, tint = StudioColors.SpruceAmber, modifier = Modifier.size(28.dp))
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickAction("3D Trainer", "Pose any chord hand", R.drawable.ic_3d, StudioColors.Sapphire, Modifier.weight(1f)) { onOpenStudio() }
            QuickAction("Chord Library", "145 chords, 3 voicings", R.drawable.ic_chords, StudioColors.SpruceAmber, Modifier.weight(1f)) { onOpenChords() }
        }

        RoadmapCard(container, onOpenSongs)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickAction("Song Library", "22 finishable songs", R.drawable.ic_learn, StudioColors.Sapphire, Modifier.weight(1f)) { onOpenSongs() }
            QuickAction("Tab Player", "alphaTab + 3D sync", R.drawable.ic_chords, StudioColors.SpruceAmber, Modifier.weight(1f)) { onOpenTabs() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickAction("Import Tutorial", "TikTok to 3D lesson", R.drawable.ic_import, StudioColors.Success, Modifier.weight(1f)) { onOpenImporter() }
            QuickAction("Follow Along", "Freeze + ghost preview", R.drawable.ic_3d, StudioColors.Sapphire, Modifier.weight(1f)) { onOpenSongs() }
        }

        SectionTitle("Daily chord challenge", "One clean change, sixty seconds, counted honestly.")
        val challengePairs = listOf("Em" to "G", "Am" to "C", "G" to "D", "Dsus4" to "D")
        val todayPair = challengePairs[(now / dayMs % challengePairs.size).toInt()]
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(todayPair.first, style = MaterialTheme.typography.headlineMedium, color = StudioColors.Finger2)
                Icon(painterResource(R.drawable.ic_loop), null, tint = StudioColors.TextSecondary, modifier = Modifier.padding(horizontal = 10.dp).size(20.dp))
                Text(todayPair.second, style = MaterialTheme.typography.headlineMedium, color = StudioColors.Finger1)
                Spacer(Modifier.weight(1f))
                Text("60 s drill in Practice", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
            }
        }

        SectionTitle("Recent practice")
        if (sessions.isEmpty()) {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("No sessions yet. Open Lesson 1 and hold the guitar - your streak clock starts on your first strum.", style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary)
            }
        } else {
            sessions.take(5).forEach { s ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_timer), null, tint = StudioColors.Sapphire, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.referenceTitle, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("${s.kind} - ${s.durationSeconds / 60}:${(s.durationSeconds % 60).toString().padStart(2, '0')}" + if (s.bpm > 0) " at ${s.bpm} BPM" else "", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                        }
                        Text(formatDay(s.startedAtMillis), style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun QuickAction(title: String, sub: String, icon: Int, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    GlassCard(modifier, onClick = onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(26.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
        }
    }
}

@Composable
private fun WeekBarChart(sessions: List<PracticeSessionEntity>) {
    val cal = Calendar.getInstance()
    val dayMs = 24L * 3600 * 1000
    val todayStart = cal.apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }.timeInMillis
    val days = (6 downTo 0).map { back ->
        val start = todayStart - back * dayMs
        val sec = sessions.filter { it.startedAtMillis in start until start + dayMs }.sumOf { it.durationSeconds }
        sec / 60
    }
    val labels = listOf("M", "T", "W", "T", "F", "S", "S")
    val dayNames = (6 downTo 0).map { back ->
        val c = Calendar.getInstance().apply { timeInMillis = todayStart - back * dayMs }
        SimpleDateFormat("EEE", Locale.US).format(c.time).take(1)
    }
    val maxMin = maxOf(10, days.maxOrNull() ?: 10)
    Column {
        Canvas(Modifier.fillMaxWidth().height(84.dp)) {
            val barW = size.width / 7f * 0.55f
            val gap = size.width / 7f
            days.forEachIndexed { i, mins ->
                val x = gap * i + (gap - barW) / 2
                val h = (mins.toFloat() / maxMin) * (size.height - 18f)
                val y = size.height - 14f - h
                drawRoundRect(
                    color = if (mins > 0) StudioColors.Sapphire else StudioColors.SurfaceElevated,
                    topLeft = Offset(x, y), size = Size(barW, maxOf(h, 4f)),
                    cornerRadius = CornerRadius(6f, 6f),
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            dayNames.forEach { d ->
                Text(d, modifier = Modifier.weight(1f), fontSize = 10.sp, color = StudioColors.TextTertiary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        Text("Minutes per day - peak ${days.maxOrNull() ?: 0} min", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)
    }
}

private fun computeStreak(sessions: List<PracticeSessionEntity>): Int {
    if (sessions.isEmpty()) return 0
    val dayMs = 24L * 3600 * 1000
    val days = sessions.map { it.startedAtMillis / dayMs }.toSet()
    val today = System.currentTimeMillis() / dayMs
    var streak = 0
    var cursor = if (days.contains(today)) today else if (days.contains(today - 1)) today - 1 else return 0
    while (days.contains(cursor)) { streak++; cursor-- }
    return streak
}

private fun formatDay(millis: Long): String =
    SimpleDateFormat("MMM d", Locale.US).format(java.util.Date(millis))


/** v2.0 four-week roadmap derived from the onboarding skill quiz. */
@Composable
private fun RoadmapCard(container: AppContainer, onOpenSongs: () -> Unit) {
    val v2 by container.v2Prefs.prefs.collectAsState(initial = com.fretflow.app.data.prefs.V2Prefs())
    var songsLoaded by remember { mutableStateOf<List<com.fretflow.app.domain.model.BeginnerSong>>(emptyList()) }
    var onboarding by remember { mutableStateOf<com.fretflow.app.domain.model.OnboardingData?>(null) }
    LaunchedEffect(Unit) {
        songsLoaded = container.beginnerSongRepo.all()
        onboarding = container.onboardingRepo.load()
    }
    val scoring = onboarding?.scoringFor(v2.skillLevel)
    val firstSong = songsLoaded.firstOrNull { it.id == scoring?.firstSongId } ?: songsLoaded.firstOrNull()
    val started = v2.roadmapStartedAt
    val dayMs = 24L * 3600 * 1000
    val daysIn = if (started > 0) ((System.currentTimeMillis() - started) / dayMs).toInt() else 0
    val week = (daysIn / 7 + 1).coerceIn(1, 4)
    val daily = when {
        v2.dailyGoalMinutes > 0 -> v2.dailyGoalMinutes
        scoring != null -> scoring.dailyTargetMinutes
        else -> 15
    }
    val focusText = if (v2.focusGoals.isEmpty()) "first songs and steady strumming"
    else v2.focusGoals.joinToString(", ")

    GlassCard(Modifier.fillMaxWidth(), onClick = onOpenSongs) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("YOUR 4-WEEK ROADMAP", style = MaterialTheme.typography.labelSmall, color = StudioColors.Sapphire)
                    Text("Week $week of 4 - $daily min/day", style = MaterialTheme.typography.titleMedium)
                }
                ChipLabelText(if (firstSong != null) "First song: ${firstSong.title}" else "Pick a first song")
            }
            val weeks = listOf(
                1 to ("Foundations" to "First chords clean at ultra-slow speed. ${firstSong?.title ?: "Your first song"} with the 0.20x freeze mode."),
                2 to ("Smooth changes" to "Anchor-finger transitions and the one-minute drill lock in your two-chord grooves."),
                3 to ("Rhythm and tabs" to "Island strums, the beat ribbon and your first alphaTab exercises with 3D sync."),
                4 to ("Full songs" to "Run whole songs end to end at target tempo, then import a tutorial of your own."),
            )
            weeks.forEach { (n, pair) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(26.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (n == week) StudioColors.Sapphire else StudioColors.SurfaceElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("$n", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            color = if (n == week) Color.White else StudioColors.TextSecondary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(pair.first, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = if (n == week) MaterialTheme.colorScheme.onSurface else StudioColors.TextSecondary)
                        Text(pair.second, fontSize = 11.5.sp, color = StudioColors.TextTertiary)
                    }
                }
            }
            Text("Focus: $focusText", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
        }
    }
}

@Composable
private fun ChipLabelText(text: String) {
    Box(
        Modifier.clip(RoundedCornerShape(999.dp)).background(StudioColors.Sapphire.copy(alpha = 0.20f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(text, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}
