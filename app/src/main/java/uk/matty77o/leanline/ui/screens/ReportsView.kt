package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.BodyComposition
import uk.matty77o.leanline.engine.DaySummary
import uk.matty77o.leanline.engine.PeriodSummary
import uk.matty77o.leanline.engine.Reports
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.Legend
import uk.matty77o.leanline.ui.MacroBar
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.SkeletonRows
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.f2

/** Simple bar chart; second series drawn as a thin marker for comparison (e.g. eaten vs used). */
@Composable
fun Bars(values: List<Double?>, color: Color, compare: List<Double?>? = null, compareColor: Color = OneUi.Orange, target: Double? = null, height: Dp = 140.dp) {
    val maxV = (values.filterNotNull() + (compare?.filterNotNull() ?: emptyList()) + listOfNotNull(target)).maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    Canvas(Modifier.fillMaxWidth().height(height).padding(vertical = 4.dp)) {
        val n = values.size.coerceAtLeast(1); val slot = size.width / n; val bw = (slot * 0.6f).coerceAtMost(28f)
        if (target != null) { val y = (size.height - target / maxV * size.height).toFloat(); drawLine(OneUi.Green, Offset(0f, y), Offset(size.width, y), 3f) }
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 2f)
        values.forEachIndexed { i, v ->
            val x = slot * i + (slot - bw) / 2
            if (v != null && v > 0) { val h = (v / maxV * size.height).toFloat(); drawRoundRect(color, Offset(x, size.height - h), Size(bw, h), androidx.compose.ui.geometry.CornerRadius(8f, 8f)) }
            compare?.getOrNull(i)?.let { c -> val y = (size.height - c / maxV * size.height).toFloat(); drawLine(compareColor, Offset(x - 3f, y), Offset(x + bw + 3f, y), 6f) }
        }
    }
}

private fun delta(now: Double?, prev: Double?, unit: String, dp: Int = 0): String? {
    if (now == null || prev == null) return null
    val d = now - prev
    val s = if (dp == 0) f0(kotlin.math.abs(d)) else f1(kotlin.math.abs(d))
    return "${if (d >= 0) "▲" else "▼"} $s $unit vs previous period"
}

@OptIn(ExperimentalMaterial3Api::class)
fun LazyListScope.reportsSection(vm: AppViewModel, m: DashboardModel, state: ReportsState) {
    // The doctor's report: show it on the phone in the appointment, or email the PDF to your GP
    item(key = "doctor_report") {
        val nav = uk.matty77o.leanline.ui.LocalNav.current
        AppCard(onClick = { nav.push(uk.matty77o.leanline.ui.Route.Report) }, padding = 16.dp) {
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("🩺", fontSize = 30.sp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Report for your doctor", style = MaterialTheme.typography.titleMedium)
                    Text("Show it on this phone in the appointment, or email the PDF to your GP", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Text("›", style = MaterialTheme.typography.titleLarge, color = Muted)
            }
        }
    }
    item {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            PillRow(listOf("Day", "Week", "Month", "3 mo", "Custom"), state.period) { state.period = it; if (it == 4) state.pickRange = true }
        }
    }
    item { ReportsBody(vm, m, state) }
}

class ReportsState {
    var period by mutableStateOf(1)
    var pickRange by mutableStateOf(false)
    var from by mutableStateOf(Dates.today() - 6)
    var to by mutableStateOf(Dates.today())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportsBody(vm: AppViewModel, m: DashboardModel, st: ReportsState) {
    val today = Dates.today()
    val (from, to) = when (st.period) { 0 -> today to today; 1 -> today - 6 to today; 2 -> today - 29 to today; 3 -> today - 89 to today; else -> st.from to st.to }
    val len = to - from + 1
    var days by remember { mutableStateOf<List<DaySummary>?>(null) }
    var prev by remember { mutableStateOf<List<DaySummary>>(emptyList()) }
    LaunchedEffect(from, to, m.trendKg) { days = null; days = vm.buildDays(from, to); prev = vm.buildDays(from - len, from - 1) }

    if (st.pickRange) {
        val rs = rememberDateRangePickerState()
        DatePickerDialog(onDismissRequest = { st.pickRange = false; if (st.period == 4 && rs.selectedEndDateMillis == null) st.period = 1 },
            confirmButton = { TextButton(onClick = {
                val s = rs.selectedStartDateMillis; val e = rs.selectedEndDateMillis ?: s
                if (s != null && e != null) { st.from = s / 86_400_000L; st.to = minOf(e / 86_400_000L, today) }
                st.pickRange = false
            }) { Text("Show") } }) {
            DateRangePicker(rs, modifier = Modifier.height(480.dp))
        }
    }

    val d = days
    Column {
        Text("${Dates.uk(from)} – ${Dates.uk(to)}" + if (len > 1) " · compared with the $len days before" else " · compared with the day before",
            style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp))
        if (d == null) AppCard { SkeletonRows(4) } else ReportCards(vm, m, d, prev, len)
    }
}

@Composable
private fun ReportCards(vm: AppViewModel, m: DashboardModel, d: List<DaySummary>, prev: List<DaySummary>, len: Long) {
    Column {
        val s = Reports.summarise(d); val p = Reports.summarise(prev)
        val t = m.targets

        AppCard {
            CardTitle(if (len <= 1) "Today in a sentence or two" else "Summary")
            Reports.weeklySummary(s, p.takeIf { it.loggedDays > 0 }, t.kcal, t.protein).forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 3.dp)) }
            m.alerts.forEach { Note("• $it") }
        }
        // The big ring's nutrient gets its own card first.
        val fxR = uk.matty77o.leanline.ui.focusNutrient()
        if (fxR != null) {
            fun of(x: DaySummary) = uk.matty77o.leanline.engine.TodayRings.foodValue(fxR, x.carbs, x.sugars, x.fat, x.satFat, x.salt, x.protein, x.fibre) ?: 0.0
            val logged = d.filter { it.kcalIn != null }; val loggedPrev = prev.filter { it.kcalIn != null }
            val avg = logged.takeIf { it.isNotEmpty() }?.map(::of)?.average()
            val avgPrev = loggedPrev.takeIf { it.isNotEmpty() }?.map(::of)?.average()
            val target = uk.matty77o.leanline.engine.TodayRings.targetOf(fxR, t) ?: 0.0
            val limit = fxR.kind == uk.matty77o.leanline.engine.TodayRings.Kind.LIMIT
            AppCard {
                CardTitle(fxR.label)
                KeyValue("Average a day", avg?.let { uk.matty77o.leanline.engine.TodayRings.foodText(fxR, it) } ?: "not enough logged", delta(avg, avgPrev, "g", 1))
                if (target > 0) KeyValue(if (limit) "Days within your limit" else "Days you hit your goal",
                    "${logged.count { if (limit) of(it) <= target else of(it) >= target }} of ${logged.size}", (if (limit) "Limit " else "Goal ") + uk.matty77o.leanline.engine.TodayRings.foodText(fxR, target))
                if (d.size > 1) Bars(d.map { x -> x.kcalIn?.let { of(x) } }, OneUi.Pink, target = target.takeIf { it > 0 })
            }
        }
        AppCard {
            CardTitle("Energy")
            KeyValue("Average eaten", s.avgIn?.let { "${f0(it)} kcal" } ?: "not enough logged", delta(s.avgIn, p.avgIn, "kcal"))
            KeyValue("Average used (estimated)", "${f0(s.avgOut)} kcal", delta(s.avgOut, p.avgOut, "kcal"))
            KeyValue("Average ${if ((s.avgBalance ?: 0.0) < 0) "deficit" else "surplus"}", s.avgBalance?.let { "${f0(kotlin.math.abs(it))} kcal" } ?: "-",
                "Only fully logged days (800+ kcal) count, so a forgotten day doesn't look like a huge deficit", if ((s.avgBalance ?: 0.0) < 0) OneUi.Green else OneUi.Orange)
            if (d.size > 1) {
                Bars(d.map { it.kcalIn }, OneUi.Blue, d.map { it.kcalOut }, target = t.kcal)
                Legend(listOf("Eaten" to OneUi.Blue, "Used" to OneUi.Orange, "Budget" to OneUi.Green))
            }
        }
        AppCard {
            CardTitle("Nutrients (daily average)")
            MacroBar("Protein", s.avgProtein ?: 0.0, t.protein, "g", OneUi.Blue)
            MacroBar("Fat", s.avgFat ?: 0.0, t.fat, "g", OneUi.Amber, limit = true)
            MacroBar("Saturates", s.avgSatFat ?: 0.0, t.satFat, "g", OneUi.Orange, limit = true, dp = 1)
            MacroBar("Carbohydrate", s.avgCarbs ?: 0.0, t.carbs, "g", OneUi.Teal)
            MacroBar("Sugars", s.avgSugars ?: 0.0, t.sugars, "g", OneUi.Pink, limit = true)
            MacroBar("Fibre", s.avgFibre ?: 0.0, t.fibre, "g", OneUi.Green, dp = 1)
            MacroBar("Salt", s.avgSalt ?: 0.0, t.salt, "g", OneUi.Purple, limit = true, dp = 1)
        }
        AppCard {
            CardTitle("Activity and sleep")
            KeyValue("Steps a day", s.avgSteps?.let { f0(it) } ?: "-", delta(s.avgSteps, p.avgSteps, "steps"))
            if (d.size > 1) Bars(d.map { it.steps?.toDouble() }, OneUi.Orange, target = m.profile.typicalSteps.toDouble(), height = 110.dp)
            KeyValue("Workout energy (above resting)", "${f0(s.exerciseKcal)} kcal in total")
            KeyValue("Sleep a night", s.avgSleep?.let { uk.matty77o.leanline.engine.Hm.of(it) } ?: "-", delta(s.avgSleep, p.avgSleep, "h", 1))
            s.avgSleep?.let { h -> KeyValue("Energy used asleep", "${f0(h * m.expenditure.kcalOf("Resting metabolism") / 24)} kcal a night", "Part of resting metabolism, not extra") }
            if (d.size > 1 && d.any { it.sleepH != null }) Bars(d.map { it.sleepH }, OneUi.Purple, target = 7.0, height = 100.dp)
        }
        AppCard {
            CardTitle("Hydration")
            val target = vm.water.value.targetMl.toDouble()
            KeyValue("Water a day", "${f1(s.avgWater / 1000)} L", delta(s.avgWater, p.avgWater, "ml"))
            if (d.size > 1) Bars(d.map { it.waterMl.toDouble() }, OneUi.Teal, target = target, height = 110.dp)
        }
        AppCard {
            CardTitle("Toilet")
            KeyValue("Wees a day", f1(s.avgUrine)); KeyValue("Bowel movements a day", f1(s.avgBowel)); KeyValue("Night-time visits", f1(s.avgNight))
            s.avgUrineMl?.let { KeyValue("Urine on days you measured", "${f0(it)} ml") }
            val r = Reports.pearson(d.map { it.eveningDrinksMl.toDouble() }, d.map { it.nightVisits.toDouble() })
            Note(r?.let { "Evening drinks (after 18:00) and night-time toilet trips show ${Reports.describeCorrelation(it)} (r = ${f2(it)}, ${d.size} days). This is a pattern, not a diagnosis." }
                ?: "Log drinks and toilet visits for a week or more to see whether evening drinks relate to night-time trips.")
        }
        AppCard {
            CardTitle("Weight")
            KeyValue("Trend change", s.trendChangeKg?.let { uk.matty77o.leanline.ui.signedKg(it) } ?: "-", "Trend weight, not single readings")
            s.trendChangeKg?.let { ch ->
                val ff = BodyComposition.fatFractionOfLoss(BodyComposition.fatMassKg(m.metabolic.body(m.trendKg)))
                KeyValue("of which fat (estimate)", uk.matty77o.leanline.ui.signedKg(ch * ff), "Forbes model share ${f0(ff * 100)}%", OneUi.Green)
            }
            s.avgBalance?.let { b -> KeyValue("Expected from your logged deficit", uk.matty77o.leanline.ui.signedKg(b * s.loggedDays / BodyComposition.energyDensity(BodyComposition.fatMassKg(m.metabolic.body(m.trendKg)))),
                "If these two differ a lot, intake or activity may be mis-logged, or water is masking the change") }
        }
    }
}
