package com.fretflow.app.ui.learn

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
import com.fretflow.app.core.components.AmberButton
import com.fretflow.app.core.components.ChipLabel
import com.fretflow.app.core.components.GlassCard
import com.fretflow.app.core.components.PrimaryButton
import com.fretflow.app.core.components.SectionTitle
import com.fretflow.app.core.components.StudioTopBar
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.core.theme.tabularStyle
import com.fretflow.app.data.local.LessonProgressEntity
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.CameraView
import com.fretflow.app.domain.model.Lesson
import kotlinx.coroutines.launch

@Composable
fun LessonDetailScreen(container: AppContainer, lessonId: String, onBack: () -> Unit, onOpenStudio: () -> Unit) {
    var lesson by remember { mutableStateOf<Lesson?>(null) }
    var stepIndex by remember { mutableIntStateOf(0) }
    var quizIndex by remember { mutableIntStateOf(0) }
    var selectedAnswer by remember { mutableStateOf(-1) }
    var quizCorrect by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val progressRows by container.practiceRepo.lessonProgress().collectAsState(initial = emptyList())

    LaunchedEffect(lessonId) {
        lesson = container.lessonRepo.byId(lessonId)
        val saved = progressRows.firstOrNull { it.lessonId == lessonId }
        if (saved != null) {
            stepIndex = saved.completedSteps.coerceIn(0, (lesson?.steps?.size ?: 1) - 1)
            quizCorrect = saved.quizCorrect
            finished = saved.finished
        }
    }

    val l = lesson
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        StudioTopBar(l?.module ?: "Lesson", onBack = onBack)
        if (l == null) {
            Text("Loading lesson...", color = StudioColors.TextSecondary, modifier = Modifier.padding(16.dp))
            return@Column
        }
        Text(l.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp))
        Text(l.summary, style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
        Row(
            Modifier.padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChipLabel("${l.xp} XP", false) {}
            ChipLabel("${l.minutes} min", false) {}
            ChipLabel("Level ${l.difficulty}", false) {}
        }
        Spacer(Modifier.height(14.dp))

        val inQuiz = stepIndex >= l.steps.size
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!inQuiz) {
                val step = l.steps[stepIndex]
                Text("Step ${stepIndex + 1} of ${l.steps.size} - ${step.title}",
                    style = MaterialTheme.typography.titleMedium)
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(step.body, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(10.dp))
                    Text("About ${step.minutes} min", style = tabularStyle(12f), color = StudioColors.TextTertiary)
                }
                val drill = step.drill
                if (drill != null) {
                    SectionTitle("Try it in 3D", "The drill loads the ${drill.type} pose in the studio.")
                    GlassCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_3d), null, tint = StudioColors.Sapphire, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(drill.type.replaceFirstChar { it.uppercase() } + " drill", fontWeight = FontWeight.Bold)
                                Text(drill.chordId.ifEmpty { drill.patternId }.ifEmpty { drill.scaleId }.ifEmpty { "Free pose" } + " - camera: " + drill.camera,
                                    style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        PrimaryButton("Open in 3D", onClick = {
                            scope.launch {
                                drill.chordId.takeIf { it.isNotEmpty() }?.let { cid ->
                                    container.chordRepo.byId(cid)?.let { container.bridge3d.setChord(it, 0) }
                                }
                                container.bridge3d.setCamera(drill.camera.ifEmpty { "player" })
                                onOpenStudio()
                            }
                        }, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (feedback.isNotEmpty()) {
                    Text(feedback, color = StudioColors.Success, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (stepIndex > 0) {
                        Box(
                            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(StudioColors.SurfaceElevated)
                                .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                                .clickable { stepIndex-- }.padding(8.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Back", fontWeight = FontWeight.Bold) }
                    }
                    PrimaryButton(if (stepIndex == l.steps.lastIndex) "Continue to quiz" else "Mark done, next", onClick = {
                        container.haptics.tick()
                        val doneSteps = stepIndex + 1
                        scope.launch {
                            container.database.progressDao().upsertLesson(
                                LessonProgressEntity(lessonId = l.id, completedSteps = doneSteps, quizCorrect = quizCorrect, quizTotal = l.quiz.size, finished = false, xpEarned = 0)
                            )
                        }
                        stepIndex++
                    }, modifier = Modifier.weight(1.4f))
                }
            } else if (!finished) {
                // Quiz phase
                if (l.quiz.isEmpty()) {
                    GlassCard(Modifier.fillMaxWidth()) { Text("No quiz for this lesson - finish and claim XP.") }
                    LaunchedEffect(l.id) { finishLesson(container, l, quizCorrect, { finished = true }, scope) }
                } else if (quizIndex < l.quiz.size) {
                    val q = l.quiz[quizIndex]
                    Text("Quiz ${quizIndex + 1} of ${l.quiz.size}", style = MaterialTheme.typography.titleMedium)
                    GlassCard(Modifier.fillMaxWidth()) { Text(q.question, style = MaterialTheme.typography.bodyLarge) }
                    q.options.forEachIndexed { i, opt ->
                        val isAns = selectedAnswer == i
                        val correct = q.answerIndex == i
                        val bg = when {
                            selectedAnswer < 0 -> StudioColors.SurfaceElevated
                            correct -> StudioColors.Success.copy(alpha = 0.22f)
                            isAns -> StudioColors.Error.copy(alpha = 0.22f)
                            else -> StudioColors.SurfaceElevated
                        }
                        Box(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg)
                                .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(14.dp))
                                .clickable(enabled = selectedAnswer < 0) {
                                    selectedAnswer = i
                                    if (i == q.answerIndex) { quizCorrect++; container.haptics.success() } else container.haptics.tick()
                                }.padding(14.dp)
                        ) { Text(opt, fontSize = 14.sp) }
                    }
                    if (selectedAnswer >= 0) {
                        Text(q.explanation, style = MaterialTheme.typography.bodySmall,
                            color = if (selectedAnswer == q.answerIndex) StudioColors.Success else StudioColors.Error)
                        PrimaryButton(if (quizIndex == l.quiz.lastIndex) "Finish lesson" else "Next question", onClick = {
                            selectedAnswer = -1
                            if (quizIndex == l.quiz.lastIndex) {
                                finishLesson(container, l, quizCorrect, { finished = true }, scope)
                            } else quizIndex++
                        }, modifier = Modifier.fillMaxWidth())
                    }
                }
            } else {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Icon(painterResource(R.drawable.ic_award), null, tint = StudioColors.SpruceAmber, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Lesson complete", style = MaterialTheme.typography.titleLarge)
                        Text("You scored $quizCorrect of ${l.quiz.size} and earned ${l.xp} XP.", color = StudioColors.TextSecondary)
                        Spacer(Modifier.height(12.dp))
                        Text("+${l.xp} XP banked", style = tabularStyle(16f, FontWeight.Bold), color = StudioColors.Success)
                    }
                }
                AmberButton("Back to lessons", onClick = onBack, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                PrimaryButton("Keep practising in 3D", onClick = onOpenStudio, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

private fun finishLesson(
    container: AppContainer, lesson: Lesson, quizCorrect: Int,
    onDone: () -> Unit, scope: kotlinx.coroutines.CoroutineScope,
) {
    scope.launch {
        container.database.progressDao().upsertLesson(
            LessonProgressEntity(
                lessonId = lesson.id, completedSteps = lesson.steps.size,
                quizCorrect = quizCorrect, quizTotal = lesson.quiz.size,
                finished = true, xpEarned = lesson.xp,
            )
        )
        container.practiceRepo.logSession(
            kind = "lesson", refId = lesson.id, title = lesson.title,
            seconds = lesson.minutes * 60, xp = lesson.xp, bpm = 0,
        )
        container.haptics.success()
        onDone()
    }
}
