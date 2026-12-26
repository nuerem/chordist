package com.fretflow.app.core.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.R
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.core.theme.tabularStyle
import com.fretflow.app.domain.model.StrumPattern
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Frosted-glass elevated surface with 1.dp specular top edge. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val colors = CardDefaults.cardColors(containerColor = StudioColors.GlassFill)
    Card(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = shape, colors = colors,
        border = BorderStroke(1.dp, StudioColors.GlassBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.10f)))
        Box(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
fun StudioTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_back), contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
            }
        }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 4.dp))
        trailing?.invoke()
    }
}

/** Daily-goal / XP progress ring with animated sweep. */
@Composable
fun MetricRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 92.dp,
    stroke: Dp = 8.dp,
    centerTop: String,
    centerBottom: String,
    trackColor: Color = StudioColors.SurfaceElevated,
    progressColor: Color = StudioColors.Sapphire,
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "ring",
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokePx = stroke.toPx()
            val inset = strokePx / 2
            val arcSize = Size(size.toPx() - strokePx, size.toPx() - strokePx)
            drawArc(trackColor, -90f, 360f, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(strokePx, cap = StrokeCap.Round))
            drawArc(progressColor, -90f, 360f * animated, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(strokePx, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centerTop, style = tabularStyle(20f, FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
            Text(centerBottom, style = MaterialTheme.typography.labelSmall, color = StudioColors.TextSecondary)
        }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Sapphire),
    ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
}

@Composable
fun AmberButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick, modifier = modifier.height(48.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = StudioColors.SpruceAmber, contentColor = Color(0xFF1A1206)),
    ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
}

@Composable
fun ChipLabel(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(999.dp))
            .background(if (selected) StudioColors.Sapphire.copy(alpha = 0.22f) else StudioColors.SurfaceElevated)
            .border(1.dp, if (selected) StudioColors.Sapphire.copy(alpha = 0.55f) else StudioColors.GlassBorder, RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            color = if (selected) Color(0xFF9CC8FF) else StudioColors.TextSecondary)
    }
}

/** Custom monoline vector icon by resource name (no emoji anywhere). */
@Composable
fun StudioIcon(resId: Int, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = Color.Unspecified) {
    Icon(painterResource(resId), contentDescription = contentDescription, modifier = modifier, tint = tint)
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(horizontal = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (subtitle != null) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
        }
    }
}

/** 16-step strum-pattern grid (sixteenth slots). */
@Composable
fun StrumGrid(pattern: StrumPattern, currentSlot: Int = -1, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in 0 until 2) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (col in 0 until 8) {
                    val slot = row * 8 + col
                    val hit = pattern.hitAt(slot)
                    val active = slot == currentSlot
                    val (bg, label, fg) = when (hit) {
                        "D" -> Triple(StudioColors.Sapphire.copy(alpha = if (active) 0.95f else 0.28f), "v", Color.White)
                        "U" -> Triple(StudioColors.Success.copy(alpha = if (active) 0.95f else 0.28f), "^", Color.White)
                        "X" -> Triple(StudioColors.MutedString.copy(alpha = if (active) 0.9f else 0.3f), "x", Color.White)
                        "A" -> Triple(StudioColors.SpruceAmber.copy(alpha = if (active) 1f else 0.4f), "V", Color(0xFF1A1206))
                        else -> if (slot % 4 == 0) Triple(StudioColors.SurfaceElevated, ".", StudioColors.TextTertiary)
                                else Triple(Color.Transparent, ".", StudioColors.TextTertiary.copy(alpha = 0.5f))
                    }
                    Box(
                        Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(9.dp)).background(bg)
                            .border(if (active) 1.5.dp else 0.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(9.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fg)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("v down   ^ up   x muted   V accent", fontSize = 10.5.sp, color = StudioColors.TextSecondary)
            Text("16ths", style = tabularStyle(10f), color = StudioColors.TextTertiary)
        }
    }
}

/** Live waveform strip for the tuner (samples normalised -1..1). */
@Composable
fun WaveformView(samples: FloatArray, modifier: Modifier = Modifier, color: Color = StudioColors.Sapphire) {
    Canvas(modifier.fillMaxWidth().height(64.dp)) {
        if (samples.isEmpty()) return@Canvas
        val midY = size.height / 2
        val stepX = if (samples.size > 1) size.width / (samples.size - 1) else size.width
        val path = Path()
        samples.forEachIndexed { i, v ->
            val y = midY - v.coerceIn(-1f, 1f) * (size.height / 2 - 4f)
            if (i == 0) path.moveTo(0f, y) else path.lineTo(i * stepX, y)
        }
        drawPath(path, color, style = Stroke(2f, cap = StrokeCap.Round))
        drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, midY), Offset(size.width, midY), 1f)
    }
}

/** Analog tuner arc (-50..+50 cents) with glowing in-tune zone. */
@Composable
fun TunerArc(cents: Double, locked: Boolean, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(
        targetValue = cents.toFloat().coerceIn(-50f, 50f),
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 120f), label = "tunerNeedle",
    )
    Box(modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f; val cy = size.height * 0.92f
            val radius = size.height * 0.78f
            val startDeg = 210f; val sweepDeg = 120f
            // track
            drawArc(StudioColors.SurfaceElevated, startDeg, sweepDeg, false,
                topLeft = Offset(cx - radius, cy - radius), size = Size(radius * 2, radius * 2),
                style = Stroke(14f, cap = StrokeCap.Round))
            // in-tune zone (-3..+3 cents -> proportion of sweep)
            val zoneStart = startDeg + sweepDeg * (47f / 100f)
            drawArc(if (locked) StudioColors.Success else StudioColors.Success.copy(alpha = 0.35f),
                zoneStart, sweepDeg * (6f / 100f), false,
                topLeft = Offset(cx - radius, cy - radius), size = Size(radius * 2, radius * 2),
                style = Stroke(14f, cap = StrokeCap.Round))
            // ticks every 10 cents
            for (c in -50..50 step 10) {
                val frac = (c + 50) / 100f
                val ang = Math.toRadians((startDeg + sweepDeg * frac).toDouble())
                val inner = radius - 14f; val outer = radius + 2f
                drawLine(
                    if (c == 0) StudioColors.Success else StudioColors.TextTertiary,
                    Offset(cx + cos(ang).toFloat() * inner, cy + sin(ang).toFloat() * inner),
                    Offset(cx + cos(ang).toFloat() * outer, cy + sin(ang).toFloat() * outer), 2.5f,
                )
            }
            // needle
            val frac = (animated + 50f) / 100f
            val ang = Math.toRadians((startDeg + sweepDeg * frac).toDouble())
            val tipX = cx + cos(ang).toFloat() * (radius - 26f)
            val tipY = cy + sin(ang).toFloat() * (radius - 26f)
            drawLine(if (locked) StudioColors.Success else StudioColors.SpruceAmber,
                Offset(cx, cy), Offset(tipX, tipY), 5f, cap = StrokeCap.Round)
            drawCircle(if (locked) StudioColors.Success else StudioColors.SpruceAmber, 10f, Offset(cx, cy))
            drawCircle(Color.White, 4f, Offset(cx, cy))
        }
    }
}

/** Finger legend chips used across chord screens. */
@Composable
fun FingerLegend(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(1 to "Index", 2 to "Middle", 3 to "Ring", 4 to "Pinky").forEach { (n, name) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(StudioColors.fingerColor(n)))
                Spacer(Modifier.width(4.dp))
                Text("$n $name", fontSize = 11.sp, color = StudioColors.TextSecondary)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).border(2.dp, StudioColors.OpenString, CircleShape))
            Spacer(Modifier.width(4.dp))
            Text("O Open", fontSize = 11.sp, color = StudioColors.TextSecondary)
        }
        Text("X Muted", fontSize = 11.sp, color = StudioColors.MutedString, fontWeight = FontWeight.Bold)
    }
}

@Suppress("unused")
private val unusedBrush = Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
@Suppress("unused")
private val unusedAlpha = Modifier.alpha(1f)
@Suppress("unused")
private val unusedPadding = PaddingValues(0.dp)
@Suppress("unused")
private val unusedIconRef = R.drawable.ic_home
