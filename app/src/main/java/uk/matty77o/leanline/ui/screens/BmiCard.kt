package uk.matty77o.leanline.ui.screens

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.Bmi
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import java.util.Locale

private fun bandColor(b: Bmi.Band) = when (b) {
    Bmi.Band.UNDER -> OneUi.Blue; Bmi.Band.HEALTHY -> OneUi.Green; Bmi.Band.OVER -> OneUi.Amber
    Bmi.Band.OBESE -> OneUi.Orange; Bmi.Band.SEVERE -> Color(0xFFE5484D)
}

private fun one(x: Double) = String.format(Locale.UK, "%.1f", x)

/** True when the card should show: adults with a height, not pregnant, and no eating-disorder history. */
fun showBmi(m: DashboardModel): Boolean {
    val h = m.profile.healthProfile()
    val age = Dates.age(m.profile.birthYear)
    return m.profile.heightCm in 120.0..230.0 && age >= 18 && !h.pregnancyRelated && !h.eatingDisorderHistory
}

@Composable
fun BmiCard(m: DashboardModel) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("bmi", Context.MODE_PRIVATE) }
    var lower by remember { mutableStateOf(prefs.getBoolean("lower", false)) }
    val cm = m.profile.heightCm
    val now = Bmi.of(m.trendKg, cm)
    val start = Bmi.of(m.profile.startWeightKg, cm)
    val goal = Bmi.of(m.profile.targetWeightKg, cm)
    val band = Bmi.band(now, lower)
    val healthy = Bmi.healthyKg(cm, lower)
    val track = MaterialTheme.colorScheme.surfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface

    AppCard {
        CardTitle("BMI")
        Row(verticalAlignment = Alignment.Bottom) {
            Text(one(now), fontSize = 44.sp, fontWeight = FontWeight.Bold, color = bandColor(band))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.padding(bottom = 8.dp)) {
                Text(band.label, style = MaterialTheme.typography.titleMedium, color = bandColor(band))
                Text("from your trend weight", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        // The scale: coloured bands from 15 to 45, a dot for now, a ring for your goal.
        val lo = 15.0; val hi = 45.0
        Canvas(Modifier.fillMaxWidth().padding(top = 14.dp).height(26.dp).semantics { contentDescription = "BMI scale from 15 to 45: ${band.label}" }) {
            val barH = 10.dp.toPx(); val y = (size.height - barH) / 2; val gap = 3.dp.toPx()
            fun px(b: Double) = ((b.coerceIn(lo, hi) - lo) / (hi - lo) * size.width).toFloat()
            val e = Bmi.edges(lower)
            e.forEachIndexed { i, (b, from) ->
                val x0 = px(maxOf(from, lo)) + if (i == 0) 0f else gap / 2
                val x1 = (if (i == e.lastIndex) size.width else px(e[i + 1].second)) - if (i == e.lastIndex) 0f else gap / 2
                drawRoundRect(bandColor(b).copy(alpha = if (b == band) 1f else 0.35f), Offset(x0, y), Size(x1 - x0, barH), CornerRadius(barH / 2))
            }
            val c = size.height / 2
            if (goal in lo..hi) { drawCircle(ink, 7.dp.toPx(), Offset(px(goal), c), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())) }
            drawCircle(Color.White, 9.dp.toPx(), Offset(px(now), c)); drawCircle(bandColor(band), 6.5.dp.toPx(), Offset(px(now), c))
        }
        // Each number sits under its own band edge (the scale isn't evenly spaced).
        val ticks = buildList { add(15.0); add(18.5); add(Bmi.overFrom(lower)); add(Bmi.obeseFrom(lower)); if (!lower) add(40.0); add(45.0) }
        androidx.compose.ui.layout.Layout(content = {
            ticks.forEach { Text(one(it).removeSuffix(".0"), fontSize = 11.sp, color = Muted) }
        }, modifier = Modifier.fillMaxWidth()) { ms, c ->
            val ps = ms.map { it.measure(c.copy(minWidth = 0)) }
            val w = c.maxWidth
            layout(w, ps.maxOf { it.height }) {
                ps.forEachIndexed { i, p ->
                    val x = ((ticks[i] - lo) / (hi - lo) * w).toInt() - p.width / 2
                    p.place(x.coerceIn(0, w - p.width), 0)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        KeyValue("Healthy weight for your height", "${String.format(Locale.UK, "%.0f", healthy.start)}–${String.format(Locale.UK, "%.0f", healthy.endInclusive)} kg")
        uk.matty77o.leanline.ui.Expandable("More about your BMI") {
        if (kotlin.math.abs(start - now) >= 0.05)
            KeyValue("Since you started", "${one(start)} → ${one(now)}", if (now < start) "Down ${one(start - now)} BMI points" else "Up ${one(now - start)}")
        KeyValue("At your goal of ${String.format(Locale.UK, "%.0f", m.profile.targetWeightKg)} kg", one(goal), "${Bmi.band(goal, lower).label} · the ring on the scale")
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Use the lower ranges for South Asian, Chinese, other Asian, Middle Eastern, Black African or African-Caribbean backgrounds",
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 12.dp))
            Switch(lower, { lower = it; prefs.edit().putBoolean("lower", it).apply() })
        }
        Note("NHS adult bands" + (if (lower) " (overweight from 23, obese from 27.5, as NICE advises for these backgrounds)" else "") +
            ". BMI can't tell muscle from fat, so a waist under half your height is a useful second check.")
        }
    }
}
