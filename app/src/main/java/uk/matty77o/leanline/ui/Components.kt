package uk.matty77o.leanline.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs

fun f0(v: Double) = String.format(Locale.UK, "%,.0f", v)
fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)
fun f2(v: Double) = String.format(Locale.UK, "%.2f", v)
fun String.toDoubleUk(): Double? = trim().replace(',', '.').toDoubleOrNull()

@Composable
fun animSpec(ms: Int = 900) = if (LocalReducedMotion.current) snap<Float>() else tween(ms)

/** One UI "viewing area": a tall, airy header with a large title that sits low, near your thumb. */
@Composable
fun ScreenHeader(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    Box(Modifier.fillMaxWidth().height(190.dp).padding(horizontal = 24.dp), contentAlignment = Alignment.BottomStart) {
        Row(Modifier.fillMaxWidth().padding(bottom = 18.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp))
            }
            trailing?.invoke()
        }
    }
}

@Composable
fun OCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(26.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(26.dp)
    ) { Column(Modifier.padding(20.dp), content = content) }
}

@Composable
fun CardTitle(text: String, trailing: String? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Expand/collapse block with a One UI-style chevron. */
@Composable
fun Expandable(title: String, initiallyOpen: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(initiallyOpen) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open = !open }.padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.primary)
        }
        AnimatedVisibility(open) { Column(content = content) }
    }
}

@Composable
fun Ring(progress: Double, size: Dp, stroke: Dp, color: Color, modifier: Modifier = Modifier, center: @Composable () -> Unit = {}) {
    val p by animateFloatAsState(progress.toFloat().coerceIn(0f, 1f), animSpec(1100), label = "ring")
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val sw = stroke.toPx()
            val d = this.size.minDimension - sw
            val tl = Offset(sw / 2, sw / 2)
            drawArc(track, -90f, 360f, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
            if (p > 0f) drawArc(color, -90f, 360f * p, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
        }
        center()
    }
}

@Composable
fun AnimatedNumber(value: Double, format: (Double) -> String, style: androidx.compose.ui.text.TextStyle, color: Color = Color.Unspecified) {
    val v by animateFloatAsState(value.toFloat(), animSpec(900), label = "num")
    Text(format(v.toDouble()), style = style, color = color)
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Color.Unspecified, small: String? = null) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor)
        if (small != null) Text(small, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun KeyValue(label: String, value: String, note: String? = null, valueColor: Color = Color.Unspecified) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = valueColor)
        }
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MacroBar(label: String, consumed: Double, target: Double, unit: String, color: Color, limit: Boolean = false, dp: Int = 0) {
    val frac = if (target > 0) consumed / target else 0.0
    val p by animateFloatAsState(frac.toFloat().coerceIn(0f, 1f), animSpec(), label = "bar")
    val over = consumed > target && target > 0
    val fmt: (Double) -> String = { if (dp == 1) f1(it) else f0(it) }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("${fmt(consumed)} / ${fmt(target)} $unit", style = MaterialTheme.typography.labelMedium,
                color = if (over && limit) OneUi.Red else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth(p).height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (over && limit) OneUi.Red else color))
        }
        Text(
            if (over) "${fmt(consumed - target)} $unit over" else "${fmt(target - consumed)} $unit left",
            style = MaterialTheme.typography.labelSmall,
            color = if (over && limit) OneUi.Red else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
fun Tag(text: String, color: Color) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp))
}

@Composable
fun Pill(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Text(text, color = fg, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2,
        modifier = modifier.clip(RoundedCornerShape(50)).background(bg).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp))
}

@Composable
fun PillRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, s -> Pill(s, i == selected, Modifier.weight(1f)) { onSelect(i) } }
    }
}

@Composable
fun NumField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, suffix: String? = null,
             error: Boolean = false, decimal: Boolean = true) {
    OutlinedTextField(
        value = value, onValueChange = { s -> onChange(s.filter { it.isDigit() || it == '.' || it == ',' }) },
        label = { Text(label) }, singleLine = true, isError = error,
        suffix = if (suffix != null) ({ Text(suffix) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        shape = RoundedCornerShape(16.dp), modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun SkeletonRows(n: Int = 5) {
    val t = rememberInfiniteTransition(label = "sk")
    val a by t.animateFloat(0.35f, 0.8f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
    Column {
        repeat(n) {
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).alpha(a).background(MaterialTheme.colorScheme.surfaceVariant))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth(0.7f).height(14.dp).clip(RoundedCornerShape(7.dp)).alpha(a).background(MaterialTheme.colorScheme.surfaceVariant))
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth(0.4f).height(10.dp).clip(RoundedCornerShape(5.dp)).alpha(a).background(MaterialTheme.colorScheme.surfaceVariant))
                }
            }
        }
    }
}

data class ChartSeries(val points: List<Pair<Double, Double>>, val color: Color, val dots: Boolean = false, val dashed: Boolean = false, val width: Float = 3f)

/** Lightweight line chart (x = day number, y = kg) with an optional horizontal target line. */
@Composable
fun LineChart(series: List<ChartSeries>, target: Double?, modifier: Modifier = Modifier, height: Dp = 200.dp) {
    val grid = MaterialTheme.colorScheme.outline
    val all = series.flatMap { it.points }
    if (all.size < 2) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Text("Add a few weigh-ins to see your chart", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val reveal by animateFloatAsState(1f, animSpec(1200), label = "reveal")
    val xs = all.map { it.first }; val ys = all.map { it.second } + listOfNotNull(target)
    val minX = xs.min(); val maxX = xs.max().let { if (it == minX) it + 1 else it }
    val minY = ys.min() - 0.5; val maxY = ys.max() + 0.5
    Column(modifier) {
        Row {
            Text("${f1(maxY)} kg", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Canvas(Modifier.fillMaxWidth().height(height)) {
            fun px(x: Double) = ((x - minX) / (maxX - minX) * size.width).toFloat()
            fun py(y: Double) = (size.height - (y - minY) / (maxY - minY) * size.height).toFloat()
            for (i in 0..4) { val y = size.height * i / 4f; drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f) }
            if (target != null) drawLine(OneUi.Green, Offset(0f, py(target)), Offset(size.width, py(target)), 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
            for (s in series) {
                val pts = s.points.sortedBy { it.first }
                val n = (pts.size * reveal).toInt().coerceAtLeast(1)
                if (s.dots) pts.take(n).forEach { drawCircle(s.color, 5f, Offset(px(it.first), py(it.second))) }
                else if (pts.size > 1) {
                    val path = Path()
                    pts.take(n).forEachIndexed { i, p -> if (i == 0) path.moveTo(px(p.first), py(p.second)) else path.lineTo(px(p.first), py(p.second)) }
                    drawPath(path, s.color, style = Stroke(s.width * density / 2f, cap = StrokeCap.Round,
                        pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(12f, 10f)) else null))
                }
            }
        }
        Text("${f1(minY)} kg", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Legend(items: List<Pair<String, Color>>) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items.forEach { (t, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(c)); Spacer(Modifier.width(4.dp))
                Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

fun signedKg(v: Double) = (if (v > 0) "+" else if (v < 0) "−" else "") + f2(abs(v)) + " kg"
