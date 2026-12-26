package uk.matty77o.leanline.ui.screens

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.ui.LocalDark
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** One day on the weight chart: what the scales said (if weighed) and the smoothed trend. */
data class WeightDay(val day: Long, val scale: Double?, val trend: Double)

/**
 * Leanline 3.0 weight chart. The time shown fits the data you have (a week of weigh-ins fills the chart, not a
 * sliver of it), with a short look ahead. The trend is a thick line over a soft glow, weigh-ins are small dots,
 * plan and forecast are dashed. The goal is drawn when it's near; when it's far off it's a label at the edge so it
 * doesn't flatten everything. Press and drag to read any day.
 */
@Composable
fun WeightChart3(days: List<WeightDay>, plan: List<Pair<Long, Double>>, forecast: List<Pair<Long, Double>>, goal: Double?, today: Long, modifier: Modifier = Modifier) {
    if (days.size < 2) { androidx.compose.material3.Text("Add a few weigh-ins to see your chart", color = Muted); return }
    val dark = LocalDark.current
    val first = days.first().day
    val span = (today - first).coerceAtLeast(3)
    val ahead = (span * 0.35).toLong().coerceIn(4, 30)
    val minX = first.toDouble(); val maxX = (today + ahead).toDouble()
    val inX = { d: Long -> d >= first && d <= today + ahead }
    val pl = plan.filter { inX(it.first) }; val fc = forecast.filter { inX(it.first) }
    val ys = days.flatMap { listOfNotNull(it.scale, it.trend) } + pl.map { it.second } + fc.map { it.second }
    var lo = ys.min(); var hi = ys.max()
    val spread = (hi - lo).coerceAtLeast(1.0)
    // Only stretch the chart to the goal when it's reasonably close.
    val goalInView = goal != null && goal >= lo - spread * 0.6 && goal <= hi + spread * 0.6
    if (goalInView) { lo = minOf(lo, goal!!); hi = maxOf(hi, goal) }
    val step = if (hi - lo > 8) 2.0 else if (hi - lo > 3) 1.0 else 0.5
    lo = floor((lo - 0.2) / step) * step; hi = ceil((hi + 0.2) / step) * step
    var scrub by remember { mutableStateOf<Float?>(null) }
    val label = Muted
    val trendC = OneUi.Blue
    // Screen readers get a one-line summary of the chart
    val a11y = run {
        val w = days.filter { it.scale != null }
        if (w.isEmpty()) "Weight chart, no weigh-ins yet" else {
            val first = w.first().trend; val last = w.last().trend
            "Weight chart. Trend %.1f kg, %s %.1f kg over %d weigh-ins%s".format(java.util.Locale.UK, last,
                if (last <= first) "down" else "up", kotlin.math.abs(last - first), w.size, goal?.let { ", goal %.1f kg".format(java.util.Locale.UK, it) } ?: "")
        }
    }
    Canvas(modifier.fillMaxWidth().height(250.dp).semantics { contentDescription = a11y }
        .pointerInput(days) { detectTapGestures(onPress = { o -> scrub = o.x; tryAwaitRelease(); scrub = null }) }
        .pointerInput(days) { detectDragGesturesAfterLongPress(onDragStart = { scrub = it.x }, onDragEnd = { scrub = null }, onDragCancel = { scrub = null }) { c, _ -> scrub = c.position.x } }) {
        val left = 4f; val right = size.width - 92f; val top = 26f; val bottom = size.height - 40f
        fun x(d: Double) = left + (right - left) * ((d - minX) / (maxX - minX)).toFloat()
        fun y(w: Double) = bottom - (bottom - top) * ((w - lo) / (hi - lo)).toFloat()
        val grid = if (dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.06f)
        val paint = android.graphics.Paint().apply { color = label.toArgb(); textSize = 26f; isAntiAlias = true }
        // Grid and kg labels on the right.
        var v = lo
        while (v <= hi + 1e-9) {
            drawLine(grid, Offset(left, y(v)), Offset(right, y(v)), 2f)
            drawIntoCanvas { it.nativeCanvas.drawText(if (step < 1) String.format(Locale.UK, "%.1f", v) else "${v.toInt()}", right + 14f, y(v) + 9f, paint) }
            v += step
        }
        // Today and the future, shaded lightly.
        drawRect(if (dark) Color.White.copy(alpha = 0.03f) else Color.Black.copy(alpha = 0.025f), Offset(x(today.toDouble()), top), Size(right - x(today.toDouble()), bottom - top))
        drawLine(grid.copy(alpha = grid.alpha * 3), Offset(x(today.toDouble()), top), Offset(x(today.toDouble()), bottom), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
        val fmt = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
        drawIntoCanvas { c ->
            c.nativeCanvas.drawText(LocalDate.ofEpochDay(first).format(fmt), left, size.height - 8f, paint)
            val tp = android.graphics.Paint(paint).apply { textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true }
            c.nativeCanvas.drawText("Today", x(today.toDouble()), size.height - 8f, tp)
            val ep = android.graphics.Paint(paint).apply { textAlign = android.graphics.Paint.Align.RIGHT }
            c.nativeCanvas.drawText(LocalDate.ofEpochDay(today + ahead).format(fmt), right, size.height - 8f, ep)
        }
        // Goal: a line when it's close, otherwise a label at the edge.
        if (goal != null) {
            if (goalInView) {
                drawLine(OneUi.Green, Offset(left, y(goal)), Offset(right, y(goal)), 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
                drawIntoCanvas { it.nativeCanvas.drawText("Goal", left + 6f, y(goal) - 10f, android.graphics.Paint(paint).apply { color = OneUi.Green.toArgb(); isFakeBoldText = true }) }
            } else {
                val t = "Goal ${String.format(Locale.UK, "%.1f", goal)} kg ${if (goal < lo) "↓" else "↑"}"
                val gp = android.graphics.Paint(paint).apply { color = OneUi.Green.toArgb(); isFakeBoldText = true; textSize = 24f }
                val w = gp.measureText(t) + 28f
                val gy = if (goal < lo) bottom - 40f else top
                drawRoundRect(OneUi.Green.copy(alpha = 0.14f), Offset(right - w, gy), Size(w, 36f), CornerRadius(18f, 18f))
                drawIntoCanvas { it.nativeCanvas.drawText(t, right - w + 14f, gy + 26f, gp) }
            }
        }
        // Plan (thin amber dashes) and forecast (purple dashes from today).
        fun dashed(pts: List<Pair<Long, Double>>, c: Color) {
            if (pts.size < 2) return
            val p = Path(); pts.sortedBy { it.first }.forEachIndexed { i, (d, w) -> if (i == 0) p.moveTo(x(d.toDouble()), y(w)) else p.lineTo(x(d.toDouble()), y(w)) }
            drawPath(p, c, style = Stroke(4f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))))
        }
        dashed(pl, OneUi.Amber); dashed(fc, OneUi.Purple)
        // Trend: smooth thick line over a soft glow.
        val pts = days.sortedBy { it.day }
        val line = Path(); val area = Path()
        pts.forEachIndexed { i, d ->
            val px = x(d.day.toDouble()); val py = y(d.trend)
            if (i == 0) { line.moveTo(px, py); area.moveTo(px, bottom); area.lineTo(px, py) } else {
                val q = pts[i - 1]; val qx = x(q.day.toDouble()); val qy = y(q.trend); val mx = (qx + px) / 2
                line.cubicTo(mx, qy, mx, py, px, py); area.cubicTo(mx, qy, mx, py, px, py)
            }
        }
        area.lineTo(x(pts.last().day.toDouble()), bottom); area.close()
        drawPath(area, Brush.verticalGradient(listOf(trendC.copy(alpha = if (dark) 0.28f else 0.18f), Color.Transparent), startY = top, endY = bottom))
        drawPath(line, trendC, style = Stroke(7f, cap = StrokeCap.Round))
        // Weigh-ins: small hollow dots.
        pts.forEach { d -> d.scale?.let { s ->
            drawCircle(if (dark) Color(0xFF181C24) else Color.White, 7f, Offset(x(d.day.toDouble()), y(s)))
            drawCircle(trendC.copy(alpha = 0.8f), 7f, Offset(x(d.day.toDouble()), y(s)), style = Stroke(3f)) } }
        // Latest trend point.
        val last = pts.last(); val lp = Offset(x(last.day.toDouble()), y(last.trend))
        drawCircle(trendC.copy(alpha = 0.25f), 18f, lp); drawCircle(trendC, 9f, lp); drawCircle(Color.White, 4f, lp)
        // Press and drag to read a day.
        scrub?.let { sx ->
            val near = pts.minByOrNull { abs(x(it.day.toDouble()) - sx) } ?: return@let
            val nx = x(near.day.toDouble())
            drawLine(if (dark) Color.White.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.4f), Offset(nx, top), Offset(nx, bottom), 2f)
            val text = LocalDate.ofEpochDay(near.day).format(fmt) + " · trend " + String.format(Locale.UK, "%.1f", near.trend) +
                (near.scale?.let { " · scale " + String.format(Locale.UK, "%.1f", it) } ?: "")
            val tp = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; textSize = 27f; isAntiAlias = true; isFakeBoldText = true }
            val w = tp.measureText(text) + 32f
            val bx = (nx - w / 2).coerceIn(0f, size.width - w)
            drawRoundRect(Color(0xE6151820), Offset(bx, -8f), Size(w, 42f), CornerRadius(21f, 21f))
            drawIntoCanvas { it.nativeCanvas.drawText(text, bx + 16f, 22f, tp) }
        }
    }
}
