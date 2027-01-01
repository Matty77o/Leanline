package uk.matty77o.leanline.ui.screens

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.FoodLogEntity
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.engine.DailyExtras
import uk.matty77o.leanline.engine.FoodInsights
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.f0
import java.util.Locale

/** What you eat, where it comes from and when: week or month, for any nutrient. Facts from your diary. */
@Composable
fun FoodInsightsScreen(m: DashboardModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    var span by remember { mutableIntStateOf(0) }
    var nut by remember { mutableIntStateOf(0) }
    val days = if (span == 0) 7 else 30
    val today = Dates.today()
    val logs by produceState(emptyList<FoodLogEntity>(), days) { value = LeanDb.get(ctx).dao().logsRange(today - days + 1, today) }
    data class N(val label: String, val unit: String, val target: Double?, val limit: Boolean, val of: (FoodLogEntity) -> Double)
    fun item(l: FoodLogEntity) = DailyExtras.Item(l.name, l.grams, Regex("(?i)drink|juice|milk|coffee|tea|latte|smoothie|cola|wine|beer|lager|cider").containsMatchIn(l.name))
    val t = m.targets
    val nutrients = listOf(
        N("Calories", "kcal", t.kcal, true) { it.kcal }, N("Sugars", "g", t.sugars, true) { it.sugars }, N("Sat fat", "g", t.satFat, true) { it.satFat },
        N("Salt", "g", t.salt, true) { it.salt }, N("Protein", "g", t.protein, false) { it.protein }, N("Fibre", "g", t.fibre, false) { it.fibre },
        N("Carbs", "g", t.carbs, true) { it.carbs }, N("Caffeine", "mg", DailyExtras.CAFFEINE_GUIDE_MG, true) { DailyExtras.caffeineMg(item(it))?.first ?: 0.0 },
        N("Alcohol", "units", null, true) { DailyExtras.units(item(it)) ?: 0.0 })
    val n = nutrients[nut]
    val entries = logs.map { FoodInsights.Entry(it.epochDay, it.minuteOfDay, it.name, n.of(it)) }
    val daily = FoodInsights.daily(entries)
    val loggedDays = logs.map { it.epochDay }.toSet()
    fun fmt(v: Double) = if (n.unit == "units" || (n.unit == "g" && v < 10)) String.format(Locale.UK, "%.1f", v) else f0(v)

    SubPage("Food insights", { nav.pop() }, "Where it comes from, and when", look = uk.matty77o.leanline.ui.Tools.FoodInsights) {
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                PillRow(listOf("This week", "This month"), span) { span = it }
                androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    items(nutrients.size) { i ->
                        androidx.compose.material3.FilterChip(i == nut, { nut = i }, label = { Text(nutrients[i].label) })
                    }
                }
            }
        }
        if (loggedDays.isEmpty()) { item { AppCard { Text("Nothing logged in this period yet.", color = Muted) } }; return@SubPage }
        item {
            AppCard {
                CardTitle("${n.label} per day")
                val avg = daily.filterKeys { it in loggedDays }.values.let { if (it.isEmpty()) 0.0 else it.sum() / loggedDays.size }
                Text("${fmt(avg)} ${n.unit} a day on average" + (n.target?.let { " · target ${fmt(it)}" } ?: ""), color = Muted)
                DayBars(today, days, daily, n.target, n.limit)
                if (n.label == "Alcohol") Note("NHS guide: no more than 14 units a week, spread over 3 or more days. This period: ${fmt(daily.values.sum())} units.")
                n.target?.let { tg ->
                    val over = daily.filterKeys { it in loggedDays }.count { (_, v) -> if (n.limit) v > tg else v < tg }
                    Note(if (n.limit) "Over target on $over of ${loggedDays.size} logged days." else "Under target on $over of ${loggedDays.size} logged days.")
                }
            }
        }
        if (span == 1) item {
            AppCard {
                CardTitle("By day of the week")
                val wd = FoodInsights.byWeekday(daily.filterKeys { it in loggedDays })
                val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                (1..7).forEach { d -> wd[d]?.let { KeyValue(names[d - 1], "${fmt(it)} ${n.unit}") } }
                wd.maxByOrNull { it.value }?.let { (d, v) -> Note("Highest on ${names[d - 1]}s (${fmt(v)} ${n.unit}).") }
            }
        }
        item {
            AppCard {
                CardTitle("Where it comes from")
                val top = FoodInsights.topSources(entries)
                if (top.isEmpty()) Text("None in this period.", color = Muted)
                top.forEach { s ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 2)
                            Text("${f0(s.share * 100)}%", style = MaterialTheme.typography.titleMedium)
                        }
                        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            Box(Modifier.fillMaxWidth(s.share.toFloat().coerceIn(0.02f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(OneUi.Blue))
                        }
                        Text("${fmt(s.amount)} ${n.unit} · ${s.times}×", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
            }
        }
        item {
            val trend = m.trend.associate { it.epochDay to it.trend }
            val timing = FoodInsights.timing(logs.map { FoodInsights.Entry(it.epochDay, it.minuteOfDay, it.name, it.kcal) }, trend)
            AppCard {
                CardTitle("Meal timing")
                if (timing.avgFirst == null) Text("Needs a few days with full logging (800 kcal or more).", color = Muted) else {
                    KeyValue("First food, on average", Dates.time(timing.avgFirst))
                    KeyValue("Last food, on average", Dates.time(timing.avgLast!!))
                    timing.lateSharePct?.let { KeyValue("Calories after 8pm", "${f0(it)}%") }
                    if (timing.weekdayKcal != null && timing.weekendKcal != null)
                        KeyValue("Weekdays vs weekends", "${f0(timing.weekdayKcal)} vs ${f0(timing.weekendKcal)} kcal")
                    if (timing.trendAfterLate != null && timing.trendAfterOther != null) {
                        val l = timing.trendAfterLate * 1000; val o = timing.trendAfterOther * 1000
                        Note("After a last meal at 9pm or later (${timing.lateDays} days), your trend changed ${if (l >= 0) "+" else ""}${f0(l)} g the next day, " +
                            "against ${if (o >= 0) "+" else ""}${f0(o)} g after earlier ones (${timing.otherDays} days). A pattern in your own data, not proof either way.")
                    } else Note("With 5 or more days each of late (9pm+) and earlier last meals, this shows whether late eating lines up with your trend.")
                }
            }
        }
    }
}

@Composable
private fun DayBars(today: Long, days: Int, daily: Map<Long, Double>, target: Double?, limit: Boolean) {
    val vals = (0 until days).map { i -> daily[today - days + 1 + i] }
    val max = (listOfNotNull(target) + vals.filterNotNull()).maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val track = MaterialTheme.colorScheme.surfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val a11y = vals.filterNotNull().let { v -> if (v.isEmpty()) "Bar chart, nothing logged" else
        "Bar chart of the last $days days: average ${v.average().toInt()}, highest ${v.max().toInt()}" + (target?.let { ", target ${it.toInt()}" } ?: "") }
    Canvas(Modifier.fillMaxWidth().padding(top = 12.dp).height(140.dp).semantics { contentDescription = a11y }) {
        val slot = size.width / days; val bw = slot * 0.62f
        vals.forEachIndexed { i, v ->
            val x = slot * i + (slot - bw) / 2
            drawRoundRect(track, Offset(x, 0f), Size(bw, size.height), CornerRadius(bw / 3))
            if (v != null && v > 0) {
                val h = (v / max * size.height).toFloat()
                val over = target != null && (if (limit) v > target else v < target)
                drawRoundRect(if (over) OneUi.Orange else OneUi.Green, Offset(x, size.height - h), Size(bw, h), CornerRadius(bw / 3))
            }
        }
        target?.let { tg ->
            val y = (size.height - tg / max * size.height).toFloat()
            drawLine(ink.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
    }
    if (days <= 7) Row(Modifier.fillMaxWidth()) {
        (0 until days).forEach { i ->
            Text(java.time.LocalDate.ofEpochDay(today - days + 1 + i).dayOfWeek.name.take(1), style = MaterialTheme.typography.labelSmall, color = Muted,
                modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
