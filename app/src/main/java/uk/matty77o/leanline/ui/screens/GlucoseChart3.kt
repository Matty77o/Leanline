package uk.matty77o.leanline.ui.screens

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.ui.LocalDark
import uk.matty77o.leanline.ui.LocalReducedMotion
import uk.matty77o.leanline.ui.Muted
import java.time.Instant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/** A logged exercise on the chart (start and end). */
data class GMove(val startMs: Long, val endMs: Long)

private val CLow = Color(0xFFFF4D5E); private val CRange = Color(0xFF2BD47D); private val CHigh = Color(0xFFFFC23D); private val CVeryHigh = Color(0xFFFF8A3D)
private val CVeryLow = Color(0xFFB0233A)

/** What the chart window says, in numbers. */
data class GlucoseWindowStats(val avg: Double, val cv: Double, val min: Double, val max: Double, val veryLow: Double, val low: Double, val inRange: Double,
                              val high: Double, val veryHigh: Double, val ratePer15: Double?) {
    companion object {
        /** Time-weighted by readings (CGM readings are evenly spaced). Rate = change over the last 15 minutes. */
        fun of(points: List<GPoint>): GlucoseWindowStats? {
            if (points.size < 2) return null
            val v = points.map { it.mmol }
            val avg = v.average()
            val sd = sqrt(v.sumOf { (it - avg) * (it - avg) } / v.size)
            fun share(f: (Double) -> Boolean) = v.count(f).toDouble() / v.size
            val last = points.maxBy { it.ms }
            val ref = points.filter { it.ms in (last.ms - 20 * 60_000L)..(last.ms - 10 * 60_000L) }.minByOrNull { abs(it.ms - (last.ms - 15 * 60_000L)) }
            val rate = ref?.let { (last.mmol - it.mmol) / ((last.ms - it.ms) / 900_000.0) }
            return GlucoseWindowStats(avg, if (avg > 0) sd / avg * 100 else 0.0, v.min(), v.max(), share { it < 3.0 }, share { it >= 3.0 && it < 3.9 },
                share { it in 3.9..10.0 }, share { it > 10.0 && it <= 13.9 }, share { it > 13.9 }, rate)
        }
        fun arrow(rate: Double?): String = when {
            rate == null -> ""
            rate >= 1.5 -> "⇈"; rate >= 0.8 -> "↑"; rate >= 0.3 -> "↗"; rate > -0.3 -> "→"; rate > -0.8 -> "↘"; rate > -1.5 -> "↓"; else -> "⇊"
        }
    }
}

/**
 * Leanline 3.0 glucose chart: a smooth line coloured by range with a soft glow beneath, the target band, meals and
 * exercise marked, a live pulsing "now" point, and press-and-drag to read any moment. Under it: time in range and
 * the window's average, variability, lowest and highest.
 */
@Composable
fun GlucoseChart3(points: List<GPoint>, meals: List<GMeal>, moves: List<GMove>, hours: Int, nowMs: Long, modifier: Modifier = Modifier) {
    val from = nowMs - hours * 3_600_000L
    val pts = remember(points, from) { points.filter { it.ms >= from }.sortedBy { it.ms } }
    val stats = remember(pts) { GlucoseWindowStats.of(pts) }
    val dark = LocalDark.current
    val reduced = LocalReducedMotion.current
    val grid = if (dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.06f)
    val labelColor = Muted
    val pulse = if (reduced) 0f else rememberInfiniteTransition(label = "now").animateFloat(0f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "pulse").value
    var scrub by remember { mutableStateOf<Float?>(null) }
    val top = maxOf(14.0, (pts.maxOfOrNull { it.mmol } ?: 0.0) + 1.5).coerceAtMost(25.0)
    val bottomV = minOf(2.5, (pts.minOfOrNull { it.mmol } ?: 3.0) - 0.5).coerceAtLeast(1.5)

    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(220.dp)) {
            Canvas(Modifier.fillMaxSize().semantics {
                    contentDescription = pts.lastOrNull()?.let { p -> "Glucose chart, last ${hours} hours. Latest %.1f mmol/L, lowest %.1f, highest %.1f"
                        .format(java.util.Locale.UK, p.mmol, pts.minOf { it.mmol }, pts.maxOf { it.mmol }) } ?: "Glucose chart, no readings yet" }
                .pointerInput(pts) { detectTapGestures(onPress = { o -> scrub = o.x; tryAwaitRelease(); scrub = null }) }
                .pointerInput(pts) { detectDragGesturesAfterLongPress(onDragStart = { scrub = it.x }, onDragEnd = { scrub = null }, onDragCancel = { scrub = null }) { c, _ -> scrub = c.position.x } }
            ) {
                val left = 4f; val right = size.width - 52f; val topY = 34f; val bottom = size.height - 34f
                fun x(ms: Long) = left + (right - left) * ((ms - from).toFloat() / (nowMs - from).toFloat())
                fun y(v: Double) = bottom - (bottom - topY) * ((v - bottomV) / (top - bottomV)).toFloat().coerceIn(0f, 1f)
                val paint = android.graphics.Paint().apply { color = labelColor.toArgb(); textSize = 26f; isAntiAlias = true }
                // Target band, softly.
                drawRoundRect(CRange.copy(alpha = if (dark) 0.10f else 0.09f), Offset(left, y(10.0)), Size(right - left, y(3.9) - y(10.0)), CornerRadius(14f, 14f))
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 10f))
                listOf(3.9, 10.0).forEach { v -> drawLine(grid.copy(alpha = grid.alpha * 2), Offset(left, y(v)), Offset(right, y(v)), 2f, pathEffect = dash) }
                drawIntoCanvas { c ->
                    listOf(3.9, 10.0, 15.0, 20.0).filter { it < top && it > bottomV }.forEach { v -> c.nativeCanvas.drawText(if (v % 1.0 == 0.0) v.toInt().toString() else v.toString(), right + 12f, y(v) + 9f, paint) }
                    val step = when (hours) { 3 -> 1; 6 -> 2; 12 -> 3; else -> 6 } * 3_600_000L
                    var t = (from / step + 1) * step
                    while (t < nowMs) {
                        val h = Instant.ofEpochMilli(t).atZone(uk.matty77o.leanline.data.Dates.zone).hour
                        drawLine(grid, Offset(x(t), topY), Offset(x(t), bottom), 2f)
                        c.nativeCanvas.drawText("%02d:00".format(h), x(t) - 30f, size.height - 4f, paint)
                        t += step
                    }
                }
                // Exercise: soft green bars along the bottom.
                moves.filter { it.endMs >= from }.forEach { mv ->
                    val a = x(maxOf(mv.startMs, from)); val b = x(minOf(mv.endMs, nowMs)).coerceAtLeast(a + 8f)
                    drawRoundRect(CRange.copy(alpha = 0.18f), Offset(a, topY), Size(b - a, bottom - topY), CornerRadius(10f, 10f))
                    drawRoundRect(CRange, Offset(a, bottom + 6f), Size(b - a, 8f), CornerRadius(4f, 4f))
                }
                // Meals: a dot and carbs at the top, a faint line down.
                val mealPaint = android.graphics.Paint().apply { color = CHigh.toArgb(); textSize = 24f; isAntiAlias = true; isFakeBoldText = true; textAlign = android.graphics.Paint.Align.CENTER }
                meals.filter { it.ms >= from && it.carbs >= 1 }.forEach { m ->
                    val mx = x(m.ms)
                    drawLine(CHigh.copy(alpha = 0.35f), Offset(mx, topY), Offset(mx, bottom), 2f, pathEffect = dash)
                    drawCircle(CHigh, 6f, Offset(mx, topY - 2f))
                    drawIntoCanvas { it.nativeCanvas.drawText("${m.carbs.toInt()}g", mx, topY - 14f, mealPaint) }
                }
                if (pts.size < 2) return@Canvas
                // The colour follows the value: a vertical gradient with hard stops at the thresholds.
                fun stop(v: Double) = ((y(v) - topY) / (bottom - topY)).coerceIn(0f, 1f)
                val stops = listOf(
                    0f to CVeryHigh, stop(13.9) to CVeryHigh, stop(13.9) + 0.0001f to CHigh, stop(10.0) to CHigh, stop(10.0) + 0.0001f to CRange,
                    stop(3.9) to CRange, stop(3.9) + 0.0001f to CLow, stop(3.0) to CLow, stop(3.0) + 0.0001f to CVeryLow, 1f to CVeryLow)
                    .map { it.first.coerceIn(0f, 1f) to it.second }.sortedBy { it.first }.toTypedArray()
                val brush = Brush.verticalGradient(*stops, startY = topY, endY = bottom)
                // Smooth segments, broken where readings stop for more than 15 minutes.
                val segments = mutableListOf(mutableListOf(pts.first()))
                pts.zipWithNext().forEach { (a, b) -> if (b.ms - a.ms > 15 * 60_000L) segments += mutableListOf(b) else segments.last() += b }
                segments.filter { it.size >= 2 }.forEach { seg ->
                    val line = Path(); val area = Path()
                    seg.forEachIndexed { i, p ->
                        val px = x(p.ms); val py = y(p.mmol)
                        if (i == 0) { line.moveTo(px, py); area.moveTo(px, bottom); area.lineTo(px, py) } else {
                            val q = seg[i - 1]; val qx = x(q.ms); val qy = y(q.mmol); val mx = (qx + px) / 2
                            line.cubicTo(mx, qy, mx, py, px, py); area.cubicTo(mx, qy, mx, py, px, py)
                        }
                    }
                    area.lineTo(x(seg.last().ms), bottom); area.close()
                    drawPath(area, Brush.verticalGradient(listOf(CRange.copy(alpha = if (dark) 0.22f else 0.16f), Color.Transparent), startY = topY, endY = bottom))
                    drawPath(line, brush, style = Stroke(width = 7f, cap = StrokeCap.Round))
                }
                // Now: a pulsing point.
                val last = pts.last(); val lp = Offset(x(last.ms), y(last.mmol)); val col = glucoseColour(last.mmol)
                if (!reduced) drawCircle(col.copy(alpha = 0.35f * (1 - pulse)), 10f + 26f * pulse, lp)
                drawCircle(col, 10f, lp); drawCircle(Color.White, 4.5f, lp)
                // Press and drag to read any moment.
                scrub?.let { sx ->
                    val near = pts.minByOrNull { abs(x(it.ms) - sx) } ?: return@let
                    val nx = x(near.ms); val ny = y(near.mmol)
                    drawLine(if (dark) Color.White.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.4f), Offset(nx, topY), Offset(nx, bottom), 2f)
                    drawCircle(glucoseColour(near.mmol), 11f, Offset(nx, ny)); drawCircle(Color.White, 5f, Offset(nx, ny))
                    val time = Instant.ofEpochMilli(near.ms).atZone(uk.matty77o.leanline.data.Dates.zone).toLocalTime()
                    val text = String.format(Locale.UK, "%.1f  ·  %02d:%02d", near.mmol, time.hour, time.minute)
                    val tp = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; textSize = 30f; isAntiAlias = true; isFakeBoldText = true }
                    val w = tp.measureText(text) + 36f
                    val bx = (nx - w / 2).coerceIn(left, right - w)
                    drawRoundRect(Color(0xE6151820), Offset(bx, 0f), Size(w, 46f), CornerRadius(23f, 23f))
                    drawIntoCanvas { it.nativeCanvas.drawText(text, bx + 18f, 33f, tp) }
                }
            }
        }
        stats?.let { s -> GlucoseStatsStrip(s) }
    }
}

/** Time in range as one segmented bar, then the window's numbers. */
@Composable
private fun GlucoseStatsStrip(s: GlucoseWindowStats) {
    val parts = listOf(s.veryLow to CVeryLow, s.low to CLow, s.inRange to CRange, s.high to CHigh, s.veryHigh to CVeryHigh).filter { it.first > 0.001 }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(12.dp).clip(RoundedCornerShape(6.dp)), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        parts.forEach { (f, c) -> Box(Modifier.weight(f.toFloat()).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(c)) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        fun pct(v: Double) = "${Math.round(v * 100)}%"
        Text("${pct(s.inRange)} in range", style = MaterialTheme.typography.labelLarge, color = CRange, modifier = Modifier.weight(1f))
        if (s.low + s.veryLow > 0) Text("${pct(s.low + s.veryLow)} low", style = MaterialTheme.typography.labelMedium, color = CLow, modifier = Modifier.padding(start = 10.dp))
        if (s.high + s.veryHigh > 0) Text("${pct(s.high + s.veryHigh)} high", style = MaterialTheme.typography.labelMedium, color = CHigh, modifier = Modifier.padding(start = 10.dp))
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        fun g1(v: Double) = String.format(Locale.UK, "%.1f", v)
        MiniStat("Average", g1(s.avg), Modifier.weight(1f))
        MiniStat("Variability", "${Math.round(s.cv)}%", Modifier.weight(1f), if (s.cv > 36) CHigh else null)
        MiniStat("Lowest", g1(s.min), Modifier.weight(1f), if (s.min < 3.9) CLow else null)
        MiniStat("Highest", g1(s.max), Modifier.weight(1f), if (s.max > 10.0) CHigh else null)
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier, tint: Color? = null) = Column(modifier) {
    Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = tint ?: MaterialTheme.colorScheme.onSurface)
    Text(label, style = MaterialTheme.typography.labelSmall, color = Muted)
}
