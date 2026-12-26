package com.fretflow.app.ui.onboarding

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.core.components.AmberButton
import com.fretflow.app.core.components.PrimaryButton
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.di.AppContainer
import com.fretflow.app.domain.model.BodyTone
import com.fretflow.app.domain.model.OnboardingData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 5-step Skill Quiz onboarding (v2.0): experience, guitar type, dominant
 * hand (mirror), daily goal and focus goals. Finishing writes the v1
 * settings (tone / handedness / daily goal) plus the v2 prefs store that
 * powers the Home roadmap. Skippable from the first screen.
 */
@Composable
fun OnboardingScreen(container: AppContainer, onFinished: () -> Unit) {
    var data by remember { mutableStateOf<OnboardingData?>(null) }
    var stepIndex by remember { mutableStateOf(0) }
    var experience by remember { mutableStateOf<String?>(null) }
    var guitarType by remember { mutableStateOf<String?>(null) }
    var hand by remember { mutableStateOf<String?>(null) }
    var dailyGoal by remember { mutableStateOf<String?>(null) }
    var focus by remember { mutableStateOf<Set<String>>(emptySet()) }
    val context = LocalContext.current

    LaunchedEffect(Unit) { data = container.onboardingRepo.load() }
    val steps = data?.steps ?: emptyList()
    val step = steps.getOrNull(stepIndex)
    val last = stepIndex >= steps.lastIndex

    fun selectionFor(id: String): Set<String> = when (id) {
        "experience" -> setOfNotNull(experience)
        "guitarType" -> setOfNotNull(guitarType)
        "dominantHand" -> setOfNotNull(hand)
        "dailyGoal" -> setOfNotNull(dailyGoal)
        "focusGoals" -> focus
        else -> emptySet()
    }

    fun onPick(stepId: String, optionId: String) {
        when (stepId) {
            "experience" -> experience = optionId
            "guitarType" -> guitarType = optionId
            "dominantHand" -> hand = optionId
            "dailyGoal" -> dailyGoal = optionId
            "focusGoals" -> focus = if (optionId in focus) focus - optionId else focus + optionId
        }
        container.haptics.tick()
    }

    fun finish(skillOverride: String? = null) {
        val d = data ?: run { onFinished(); return }
        val expStep = d.steps.firstOrNull { it.id == "experience" }
        val expOpt = expStep?.options?.firstOrNull { it.id == experience }
        val skill = skillOverride ?: expOpt?.skillLevel ?: "ABSOLUTE_BEGINNER"
        val toneOpt = d.steps.firstOrNull { it.id == "guitarType" }?.options?.firstOrNull { it.id == guitarType }
        val handOpt = d.steps.firstOrNull { it.id == "dominantHand" }?.options?.firstOrNull { it.id == hand }
        val goalOpt = d.steps.firstOrNull { it.id == "dailyGoal" }?.options?.firstOrNull { it.id == dailyGoal }
        val tone = when (toneOpt?.bodyTone) {
            "NYLON" -> BodyTone.NYLON
            "FOLK" -> BodyTone.FOLK
            else -> BodyTone.DREADNOUGHT
        }
        val minutes = goalOpt?.dailyGoalMinutes ?: 10
        container.scope.launch {
            container.settingsStore.update { s ->
                s.copy(leftHanded = handOpt?.leftHanded ?: s.leftHanded, bodyTone = tone, dailyGoalMinutes = minutes)
            }
            container.v2Prefs.completeOnboarding(skill, focus.toList(), minutes)
            onFinished()
        }
    }

    Column(Modifier.fillMaxSize().background(StudioColors.Canvas).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("FRET FLOW 3D", fontSize = 11.sp, fontWeight = FontWeight.Black, color = StudioColors.Sapphire, letterSpacing = 2.sp)
            Spacer(Modifier.weight(1f))
            Text("Skip", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = StudioColors.TextSecondary,
                modifier = Modifier.clickable { finish() }.padding(8.dp))
        }
        Spacer(Modifier.height(10.dp))
        // Progress segments
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            steps.forEachIndexed { i, _ ->
                Box(
                    Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(99.dp))
                        .background(if (i <= stepIndex) StudioColors.Sapphire else StudioColors.SurfaceElevated)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (steps.isEmpty()) "Loading your setup..." else "Step ${stepIndex + 1} of ${steps.size}",
            fontSize = 12.sp, color = StudioColors.TextSecondary,
        )

        if (step != null) {
            val selected = selectionFor(step.id)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Spacer(Modifier.height(6.dp))
                    Text(step.title, style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(step.subtitle, style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary)
                    Spacer(Modifier.height(8.dp))
                }
                items(step.options) { option ->
                    val isSelected = option.id in selected
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(if (isSelected) StudioColors.Sapphire.copy(alpha = 0.18f) else StudioColors.SurfacePrimary)
                            .border(1.dp, if (isSelected) StudioColors.Sapphire else StudioColors.GlassBorder, RoundedCornerShape(18.dp))
                            .clickable { onPick(step.id, option.id) }
                            .padding(14.dp),
                    ) {
                        if (option.artwork != null) {
                            val resId = remember(option.artwork) {
                                context.resources.getIdentifier(option.artwork.removeSuffix(".webp").removeSuffix(".png").removeSuffix(".jpg"), "drawable", context.packageName)
                            }
                            if (resId != 0) {
                                Image(
                                    painterResource(resId), contentDescription = option.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)),
                                )
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(22.dp).clip(CircleShape)
                                    .background(if (isSelected) StudioColors.Sapphire else Color.Transparent)
                                    .border(1.5.dp, if (isSelected) StudioColors.Sapphire else StudioColors.TextTertiary, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Box(
                                        Modifier.size(9.dp).clip(CircleShape)
                                            .background(if (step.multiSelect) Color.White else Color.White)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(option.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                if (option.subtitle.isNotBlank()) {
                                    Text(option.subtitle, fontSize = 12.5.sp, color = StudioColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(4.dp)) }
            }

            val canContinue = step.multiSelect || selected.isNotEmpty()
            if (last) {
                PrimaryButton(text = "Start my roadmap", onClick = { finish() }, enabled = true, modifier = Modifier.fillMaxWidth())
            } else {
                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (stepIndex > 0) {
                        AmberButton(text = "Back", onClick = { stepIndex-- }, modifier = Modifier.weight(1f))
                    }
                    PrimaryButton(
                        text = "Continue", onClick = { stepIndex++ },
                        enabled = canContinue, modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        } else {
            Spacer(Modifier.weight(1f))
            PrimaryButton(text = "Enter studio", onClick = { finish() }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** Fire-and-forget helper so other screens can complete onboarding defaults. */
fun completeOnboardingDefaults(scope: CoroutineScope, container: AppContainer, onDone: () -> Unit) {
    scope.launch(Dispatchers.Main) {
        container.v2Prefs.completeOnboarding("ABSOLUTE_BEGINNER", listOf("songs"), 10)
        onDone()
    }
}
