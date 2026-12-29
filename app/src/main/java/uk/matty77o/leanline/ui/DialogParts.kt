package uk.matty77o.leanline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/* Building blocks for Lemy's pop-ups: big number dials, small number tiles and mini charts. */

private fun fmt(v: Double, decimals: Int) = String.format(Locale.UK, "%.${decimals}f", v)

/** A round − or + button that repeats while held. */
@Composable
private fun StepButton(plus: Boolean, accent: Color, onStep: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val step by rememberUpdatedState(onStep)
    Box(Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
        .pointerInput(Unit) {
            detectTapGestures(onPress = {
                val job = scope.launch {
                    step(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    delay(420)
                    while (true) { step(); delay(70) }
                }
                tryAwaitRelease(); job.cancel()
            })
        }, contentAlignment = Alignment.Center) {
        Text(if (plus) "+" else "−", style = MaterialTheme.typography.headlineMedium, color = accent, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * The main number in a pop-up: a tinted panel with the label, a big number you can tap to type,
 * the unit underneath, and − / + buttons either side (hold to go faster).
 */
@Composable
fun NumberDial(
    label: String, value: String, onChange: (String) -> Unit, unit: String, accent: Color,
    step: Double, decimals: Int = 0, min: Double = 0.0, max: Double = 100_000.0,
    start: Double? = null, hint: String? = null, error: Boolean = false, modifier: Modifier = Modifier,
) {
    fun bump(d: Double) {
        val cur = value.toDoubleUk() ?: start ?: min
        val next = ((cur + d) / step).let { Math.round(it) * step }.coerceIn(min, max)
        onChange(fmt(next, decimals))
    }
    val cs = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(accent.copy(alpha = 0.12f)).padding(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = accent, modifier = Modifier.weight(1f))
            if (hint != null) Text(hint, style = MaterialTheme.typography.labelMedium, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepButton(false, accent) { bump(-step) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicTextField(
                    value = value,
                    onValueChange = { s -> onChange(s.filter { it.isDigit() || (decimals > 0 && (it == '.' || it == ',')) }.take(9)) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        color = if (error) cs.error else cs.onSurface),
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(keyboardType = if (decimals > 0) KeyboardType.Decimal else KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.Center) {
                            if (value.isEmpty()) Text("–", style = MaterialTheme.typography.displaySmall, color = Muted.copy(alpha = 0.5f))
                            inner()
                        }
                    })
                Text(unit, style = MaterialTheme.typography.labelLarge, color = Muted)
            }
            StepButton(true, accent) { bump(step) }
        }
    }
}

/**
 * Hours and minutes in one panel (sleep, fasting): type either part, or use − / + for 15 minutes.
 * [minutes] is the total, or null when blank.
 */
@Composable
fun DurationDial(label: String, minutes: Int?, onChange: (Int?) -> Unit, accent: Color, step: Int = 15, maxMinutes: Int = 24 * 60,
                 hint: String? = null, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val h = minutes?.div(60); val m = minutes?.rem(60)
    fun bump(d: Int) { onChange((((minutes ?: 8 * 60) + d) / step * step).coerceIn(0, maxMinutes)) }
    val big = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, color = cs.onSurface, textAlign = TextAlign.End)
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(accent.copy(alpha = 0.12f)).padding(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = accent, modifier = Modifier.weight(1f))
            if (hint != null) Text(hint, style = MaterialTheme.typography.labelMedium, color = Muted, maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepButton(false, accent) { bump(-step) }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                BasicTextField(h?.toString() ?: "", { t -> val v = t.filter(Char::isDigit).take(2).toIntOrNull()
                        onChange(if (v == null && m == null) null else ((v ?: 0).coerceAtMost(maxMinutes / 60) * 60 + (m ?: 0)).coerceAtMost(maxMinutes)) },
                    singleLine = true, textStyle = big, cursorBrush = SolidColor(accent), modifier = Modifier.width(64.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    decorationBox = { inner -> Box(contentAlignment = Alignment.CenterEnd) { if (h == null) Text("–", style = big, color = Muted.copy(alpha = 0.5f)); inner() } })
                Text("h", style = MaterialTheme.typography.titleMedium, color = Muted, modifier = Modifier.padding(start = 2.dp, end = 10.dp, bottom = 6.dp))
                BasicTextField(m?.let { "%02d".format(it) } ?: "", { t -> val v = t.filter(Char::isDigit).takeLast(2).toIntOrNull()?.coerceAtMost(59)
                        onChange(if (v == null && h == null) null else ((h ?: 0) * 60 + (v ?: 0)).coerceAtMost(maxMinutes)) },
                    singleLine = true, textStyle = big, cursorBrush = SolidColor(accent), modifier = Modifier.width(64.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    decorationBox = { inner -> Box(contentAlignment = Alignment.CenterEnd) { if (m == null) Text("–", style = big, color = Muted.copy(alpha = 0.5f)); inner() } })
                Text("m", style = MaterialTheme.typography.titleMedium, color = Muted, modifier = Modifier.padding(start = 2.dp, bottom = 6.dp))
            }
            StepButton(true, accent) { bump(step) }
        }
    }
}

/** A smaller number tile for forms with several values (measurements, pack details). */
@Composable
fun NumberTile(
    label: String, value: String, onChange: (String) -> Unit, unit: String?, accent: Color,
    modifier: Modifier = Modifier, decimal: Boolean = true, hint: String? = null, error: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(cs.surfaceVariant).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            BasicTextField(
                value = value,
                onValueChange = { s -> onChange(s.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }.take(8)) },
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = if (error) cs.error else cs.onSurface),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box { if (value.isEmpty()) Text("–", style = MaterialTheme.typography.headlineSmall, color = Muted.copy(alpha = 0.5f)); inner() }
                })
            if (unit != null) Text(unit, style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(bottom = 4.dp))
        }
        if (hint != null) Text(hint, style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A big, friendly result line ("1 slice ≈ 23 g", "≈ 312 kcal") in a soft panel. */
@Composable
fun ResultPanel(big: String, small: String? = null, accent: Color, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(accent.copy(alpha = 0.12f)).padding(horizontal = 18.dp, vertical = 14.dp)) {
        Text(big, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = accent)
        if (small != null) Text(small, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}

/**
 * Seven little bars (last week), today's bar picked out, with an optional dashed goal line.
 * Missing days show as a faint stub.
 */
@Composable
fun MiniBars(values: List<Double?>, labels: List<String>, accent: Color, goal: Double? = null, caption: String? = null, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
    val goalColour = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val top = (values.filterNotNull() + listOfNotNull(goal)).maxOrNull()?.takeIf { it > 0 } ?: 1.0
    Column(modifier.fillMaxWidth()) {
        if (caption != null) Text(caption, style = MaterialTheme.typography.labelMedium, color = Muted, modifier = Modifier.padding(bottom = 6.dp))
        Canvas(Modifier.fillMaxWidth().height(64.dp)) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val bw = slot * 0.56f
            values.forEachIndexed { i, v ->
                val x = i * slot + (slot - bw) / 2
                val h = if (v == null || v <= 0) 4.dp.toPx() else (v / top * size.height).toFloat().coerceAtLeast(4.dp.toPx())
                val last = i == values.lastIndex
                drawRoundRect(if (v == null) track else if (last) accent else accent.copy(alpha = 0.45f),
                    Offset(x, size.height - h), Size(bw, h), CornerRadius(bw / 2, bw / 2))
            }
            goal?.let { g ->
                val y = (size.height - g / top * size.height).toFloat()
                var x = 0f
                while (x < size.width) { drawLine(goalColour, Offset(x, y), Offset((x + 6.dp.toPx()).coerceAtMost(size.width), y), 1.5.dp.toPx()); x += 11.dp.toPx() }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            labels.forEachIndexed { i, l ->
                Text(l, style = MaterialTheme.typography.labelSmall, color = if (i == labels.lastIndex) MaterialTheme.colorScheme.onSurface else Muted,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1)
            }
        }
    }
}

/** A small trend line of recent readings, the newest one marked with a dot. */
@Composable
fun MiniTrend(points: List<Double>, accent: Color, caption: String? = null, modifier: Modifier = Modifier) {
    if (points.size < 2) return
    val lo = points.min(); val hi = points.max(); val span = (hi - lo).takeIf { it > 0.0001 } ?: 1.0
    Column(modifier.fillMaxWidth()) {
        if (caption != null) Text(caption, style = MaterialTheme.typography.labelMedium, color = Muted, modifier = Modifier.padding(bottom = 6.dp))
        Canvas(Modifier.fillMaxWidth().height(56.dp)) {
            val pad = 6.dp.toPx()
            fun pt(i: Int) = Offset(pad + i * (size.width - 2 * pad) / (points.size - 1),
                pad + ((hi - points[i]) / span * (size.height - 2 * pad)).toFloat())
            val line = Path().apply { moveTo(pt(0).x, pt(0).y); for (i in 1 until points.size) lineTo(pt(i).x, pt(i).y) }
            val fill = Path().apply { addPath(line); lineTo(pt(points.lastIndex).x, size.height); lineTo(pt(0).x, size.height); close() }
            drawPath(fill, accent.copy(alpha = 0.12f))
            drawPath(line, accent, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            val e = pt(points.lastIndex)
            drawCircle(accent, 5.dp.toPx(), e)
            drawCircle(Color.White, 2.dp.toPx(), e)
        }
    }
}

/** Short day labels for the last [n] days ending on [lastDay]: "M T W T F S S", newest last. */
fun dayLetters(lastDay: Long, n: Int = 7): List<String> = (n - 1 downTo 0).map { back ->
    java.time.LocalDate.ofEpochDay(lastDay - back).dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.UK)
}

/** A friendly empty page: a big emoji, a short line and what to do next. */
@Composable
fun EmptyState(emoji: String, title: String, text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Text(emoji, style = MaterialTheme.typography.displaySmall)
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = 14.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
    }
}
