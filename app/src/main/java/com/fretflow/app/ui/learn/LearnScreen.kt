package com.fretflow.app.ui.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.R
import com.fretflow.app.core.components.ChipLabel
import com.fretflow.app.core.components.SectionTitle
import com.fretflow.app.core.components.StudioTopBar
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.Lesson

@Composable
fun LearnScreen(container: AppContainer, onOpenLesson: (String) -> Unit) {
    var lessons by remember { mutableStateOf<List<Lesson>>(emptyList()) }
    var module by remember { mutableStateOf("All") }
    val progress by container.practiceRepo.lessonProgress().collectAsState(initial = emptyList())
    LaunchedEffect(Unit) { lessons = container.lessonRepo.all() }
    val modules = remember(lessons) { listOf("All") + lessons.map { it.module }.distinct() }
    val shown = if (module == "All") lessons else lessons.filter { it.module == module }
    val doneIds = progress.filter { it.finished }.map { it.lessonId }.toSet()
    val totalXp = progress.sumOf { it.xpEarned }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        StudioTopBar("Learn")
        Text("20 lessons from first hold to full song. ${doneIds.size} finished - $totalXp XP.",
            style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(modules) { m -> ChipLabel(m, module == m) { module = m } }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(shown) { lesson ->
                val done = lesson.id in doneIds
                val pct = progress.firstOrNull { it.lessonId == lesson.id }?.let {
                    if (it.finished) 1f else if (lesson.steps.isEmpty()) 0f else it.completedSteps.toFloat() / lesson.steps.size
                } ?: 0f
                LessonCard(lesson, done, pct) { onOpenLesson(lesson.id) }
            }
        }
    }
}

@Composable
private fun LessonCard(lesson: Lesson, done: Boolean, pct: Float, onClick: () -> Unit) {
    androidx.compose.material3.Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = StudioColors.GlassFill),
        border = androidx.compose.foundation.BorderStroke(1.dp, StudioColors.GlassBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(
                    if (done) StudioColors.Success.copy(alpha = 0.18f) else StudioColors.Sapphire.copy(alpha = 0.16f)
                ), contentAlignment = Alignment.Center) {
                    Icon(painterResource(if (done) R.drawable.ic_check else R.drawable.ic_learn), null,
                        tint = if (done) StudioColors.Success else Color(0xFF9CC8FF), modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(lesson.module.uppercase(), style = MaterialTheme.typography.labelSmall, color = StudioColors.Sapphire)
                    Text(lesson.title, style = MaterialTheme.typography.titleMedium)
                }
                Text("${lesson.xp} XP", color = StudioColors.SpruceAmber, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Text(lesson.summary, style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${lesson.minutes} min", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)
                Text("Level ${lesson.difficulty}", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)
                Text("${lesson.steps.size} steps - ${lesson.quiz.size} quiz", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextTertiary)
                Spacer(Modifier.weight(1f))
                if (done) Text("Finished", color = StudioColors.Success, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            if (pct > 0f && pct < 1f) {
                Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(StudioColors.SurfaceElevated)) {
                    Box(Modifier.fillMaxWidth(pct).height(5.dp).background(StudioColors.Sapphire))
                }
            }
        }
    }
}
