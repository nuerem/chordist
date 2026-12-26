package com.fretflow.app.core.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.core.theme.StudioColors
import com.fretflow.app.domain.model.HighlightMode

/**
 * Interactive 2D chord diagram. Frets array is low-E..high-e; the visible
 * window starts at [startFret] (1 for open position, barre fret otherwise).
 * When [onCellTap] is set, tapping a string/fret cycles muted -> open -> 1..4
 * (used by the reverse chord finder); [highlighted] paints a tapped string.
 */
@Composable
fun ChordDiagram(
    frets: List<Int>,
    fingers: List<Int> = emptyList(),
    modifier: Modifier = Modifier,
    startFret: Int = 1,
    barreFret: Int = 0,
    notes: List<String?> = emptyList(),
    degrees: List<String> = emptyList(),
    highlightMode: HighlightMode = HighlightMode.FINGER,
    onCellTap: ((stringIdx: Int, fret: Int) -> Unit)? = null,
    highlightedString: Int = -1,
) {
    val measurer = rememberTextMeasurer()
    val windowFrets = 5
    val topFret = if (startFret <= 1) 1 else startFret
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(StudioColors.SurfaceElevated)
            .border(1.dp, StudioColors.GlassBorder, RoundedCornerShape(18.dp))
            .padding(12.dp)
            .then(
                if (onCellTap != null) Modifier.pointerInput(frets, startFret) {
                    detectTapGestures { offset ->
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        val left = w * 0.16f; val right = w * 0.94f
                        val top = h * 0.16f; val bottom = h * 0.92f
                        val colW = (right - left) / 5f
                        val rowH = (bottom - top) / windowFrets
                        val s = ((offset.x - left) / colW).toInt().coerceIn(0, 5)
                        val displayString = s // screen left = low E (index 0), matching the drawn diagram
                        val r = ((offset.y - top) / rowH).toInt().coerceIn(0, windowFrets - 1)
                        onCellTap(displayString, topFret + r)
                    }
                } else Modifier
            )
    ) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(0.86f)) {
            val w = size.width; val h = size.height
            val left = w * 0.16f; val right = w * 0.94f
            val top = h * 0.16f; val bottom = h * 0.92f
            val colW = (right - left) / 5f
            val rowH = (bottom - top) / windowFrets
            val line = StudioColors.TextSecondary.copy(alpha = 0.55f)
            // nut bar (thick when open position)
            val nutH = if (topFret == 1) 6.dp.toPx() else 2.dp.toPx()
            drawRect(StudioColors.TextPrimary, Offset(left - 4f, top - nutH / 2), Size(right - left + 8f, nutH))
            if (topFret > 1) {
                val res = measurer.measure(topFret.toString(), TextStyle(color = StudioColors.TextSecondary, fontSize = 11.sp))
                drawText(res, topLeft = Offset(left - res.size.width - 14f, top - res.size.height / 2))
            }
            // fret rows
            for (r in 0..windowFrets) {
                val y = top + r * rowH
                drawLine(line, Offset(left, y), Offset(right, y), if (r == 0) 2f else 1.4f)
                if (topFret > 1 && r > 0) {
                    val label = (topFret + r - 1).toString()
                    val res = measurer.measure(label, TextStyle(color = StudioColors.TextTertiary, fontSize = 9.sp))
                    drawText(res, topLeft = Offset(left - res.size.width - 10f, y - res.size.height / 2))
                }
            }
            // strings (left = low E index 0)
            for (s in 0..5) {
                val x = left + s * colW
                val sw = (1.6f + s * 0.35f) // thicker for low strings
                val c = if (s == highlightedString) StudioColors.Sapphire else line
                drawLine(c, Offset(x, top), Offset(x, bottom), sw)
            }
            // barre pill
            if (barreFret in topFret until topFret + windowFrets) {
                val played = frets.mapIndexed { i, f -> if (f == barreFret) i else -1 }.filter { it >= 0 }
                if (played.size >= 2) {
                    val x0 = left + played.min() * colW
                    val x1 = left + played.max() * colW
                    val y = top + (barreFret - topFret) * rowH + rowH / 2
                    drawLine(StudioColors.fingerColor(1), Offset(x0, y), Offset(x1, y), 11.dp.toPx(), StrokeCap.Round)
                }
            }
            fun labelFor(s: Int, fret: Int): Pair<String, Color> {
                return when (highlightMode) {
                    HighlightMode.NOTE -> (notes.getOrNull(s) ?: "1") to StudioColors.SpruceAmber
                    HighlightMode.INTERVAL -> (degrees.getOrNull(s) ?: "1") to StudioColors.Success
                    HighlightMode.FINGER -> ((fingers.getOrNull(s) ?: 1).toString()) to StudioColors.fingerColor(fingers.getOrNull(s) ?: 1)
                }
            }
            frets.forEachIndexed { s, fret ->
                val x = left + s * colW
                var yTop = top - rowH * 0.62f
                if (fret == -1) {
                    // muted X above nut
                    val cx = x; val cy = top - 22.dp.toPx()
                    val r = 4.5.dp.toPx()
                    drawLine(StudioColors.MutedString, Offset(cx - r, cy - r), Offset(cx + r, cy + r), 2.2f, cap = StrokeCap.Round)
                    drawLine(StudioColors.MutedString, Offset(cx + r, cy - r), Offset(cx - r, cy + r), 2.2f, cap = StrokeCap.Round)
                } else if (fret == 0) {
                    val cy = top - 22.dp.toPx()
                    drawCircle(StudioColors.OpenString, 7.dp.toPx(), Offset(x, cy), style = Stroke(2.2f))
                } else if (fret in topFret until topFret + windowFrets) {
                    val row = fret - topFret
                    val cy = top + row * rowH + rowH / 2
                    val (label, color) = labelFor(s, fret)
                    val isBarrePart = barreFret != 0 && fret == barreFret
                    if (!isBarrePart) {
                        drawCircle(color, 10.dp.toPx(), Offset(x, cy))
                        val res = measurer.measure(label, TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                        drawText(res, topLeft = Offset(x - res.size.width / 2, cy - res.size.height / 2))
                    }
                }
                // string name at bottom (E A D G B e, low -> high)
                val stringLabel = listOf("E", "A", "D", "G", "B", "e")[s]
                val res = measurer.measure(stringLabel, TextStyle(color = StudioColors.TextTertiary, fontSize = 9.sp))
                drawText(res, topLeft = Offset(x - res.size.width / 2, bottom + 8.dp.toPx()))
            }
        }
    }
}

@Composable
fun MiniChordDiagram(frets: List<Int>, fingers: List<Int>, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(StudioColors.SurfaceElevated)) {
        ChordDiagram(frets = frets, fingers = fingers, modifier = Modifier.fillMaxWidth())
    }
}
