package uk.matty77o.leanline.ui.screens

import uk.matty77o.leanline.ui.bouncyClick
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.ChartSeries
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.Expandable
import uk.matty77o.leanline.ui.GroupCard
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.Legend
import uk.matty77o.leanline.ui.LineChart
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.RowDivider
import uk.matty77o.leanline.ui.SectionLabel
import uk.matty77o.leanline.ui.Stat
import uk.matty77o.leanline.ui.TabPage
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.f2
import uk.matty77o.leanline.ui.signedKg
import uk.matty77o.leanline.ui.toDoubleUk

@Composable
fun ProgressScreen(vm: AppViewModel, m: DashboardModel) {
    val nav = uk.matty77o.leanline.ui.LocalNav.current
    val weights by vm.weights.collectAsState()
    var range by remember { mutableIntStateOf(1) }
    var logOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<uk.matty77o.leanline.data.WeightEntity?>(null) }
    val today = Dates.today()

    var mode by remember { mutableIntStateOf(0) }
    val reports = remember { ReportsState() }
    var change by remember { mutableStateOf<Pair<String, List<uk.matty77o.leanline.engine.Factor>>?>(null) }
    androidx.compose.runtime.LaunchedEffect(weights.size, m.latestKg) { change = vm.explainLastChange() }
    TabPage("Progress", "${f1(m.remainingKg)} kg to go to ${f1(m.profile.targetWeightKg)} kg", action = {
        IconButton(onClick = { logOpen = true }) { Icon(Icons.Rounded.Add, "Log weight") }
    }) {
        item { androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { PillRow(listOf("Weight", "Insights", "Reports"), mode) { mode = it } } }
        item(key = "ad") { uk.matty77o.leanline.plus.AdBanner("progress") }
        if (mode == 2) {
            item {
                AppCard {
                    CardTitle("Show my GP")
                    Text("Your weight, food, activity, glucose and more, ready to hold up in an appointment, or as a PDF to send.", style = MaterialTheme.typography.bodyMedium)
                    uk.matty77o.leanline.ui.PillButton(onClick = { nav.push(uk.matty77o.leanline.ui.Route.GpView(28)) },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Show my GP (last 4 weeks)") }
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = { nav.push(uk.matty77o.leanline.ui.Route.Report) },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("PDF or email to my GP") }
                }
            }
            reportsSection(vm, m, reports); return@TabPage
        }
        if (mode == 1) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val c = androidx.compose.ui.platform.LocalContext.current
                    InsightTile("📅", "${uk.matty77o.leanline.lemy.LemyName.value}'s week", "Your last 7 days", Modifier.weight(1f)) {
                        c.startActivity(uk.matty77o.leanline.insights.StoryActivity.intent(c, uk.matty77o.leanline.engine.LemyStory.Kind.WEEK)) }
                    InsightTile("🔍", "Patterns", "What Lemy has learned", Modifier.weight(1f)) { nav.push(uk.matty77o.leanline.ui.Route.Insights) }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InsightTile("📊", "Food insights", "Charts and meal timing", Modifier.weight(1f)) { nav.push(uk.matty77o.leanline.ui.Route.FoodInsights) }
                    InsightTile("✅", "Habits", "Streaks", Modifier.weight(1f)) { nav.push(uk.matty77o.leanline.ui.Route.Habits) }
                }
            }
            item { AchievementsCard(vm) }
            item {
                AppCard(onClick = { nav.push(uk.matty77o.leanline.ui.Route.Body) }) {
                    val ms by vm.measurements.collectAsState()
                    val ph by vm.photos.collectAsState()
                    CardTitle("Waist and progress photos", "›")
                    val w = ms.lastOrNull { it.waistCm != null }
                    Text(if (w != null) "Waist ${String.format(java.util.Locale.UK, "%.1f", w.waistCm)} cm on ${Dates.uk(w.epochDay)} · ${ph.size} photo${if (ph.size == 1) "" else "s"}"
                        else "Track your waist and take private progress photos.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                val ms = uk.matty77o.leanline.engine.Milestones.reached(m.profile.startWeightKg, m.trend)
                AppCard {
                    CardTitle("Milestones")
                    if (ms.isEmpty()) Note("Your first milestone is 1 kg down on the trend line.")
                    ms.takeLast(4).reversed().forEach { (kg, day) -> KeyValue("$kg kg lost", Dates.uk(day), null, OneUi.Green) }
                    val total = (m.profile.startWeightKg - m.profile.targetWeightKg)
                    listOf(0.25, 0.5, 0.75).forEach { q -> if (m.lostKg >= total * q) KeyValue("${f0(q * 100)}% of the way", "reached", null, OneUi.Green) }
                }
            }
            item { GlucoseAfterMeals(vm) }
            return@TabPage
        }
        item {
            AppCard {
                Row {
                    Column(Modifier.weight(1f)) {
                        uk.matty77o.leanline.ui.FitLine("${f1(m.nowKg)} kg", style = MaterialTheme.typography.displaySmall)
                        Text("your weight", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        uk.matty77o.leanline.ui.FitLine(signedKg(-m.actualLostKg), style = MaterialTheme.typography.headlineSmall, color = if (m.actualLostKg >= 0) OneUi.Green else OneUi.Orange)
                        Text("since ${Dates.uk(m.profile.startEpochDay)}", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    }
                }
                Spacer(Modifier.height(20.dp))
                PillRow(listOf("30 days", "90 days", "1 year", "All"), range) { range = it }
                Spacer(Modifier.height(16.dp))
                val days = listOf(30, 90, 365, 100000)[range]
                val pts = m.trend.filter { it.epochDay >= today - days }
                val pr = m.profile
                val firstDay = pts.firstOrNull()?.epochDay ?: today
                val forecast = m.prediction.central.curve.map { (d, w) -> (today + d.toLong()) to w }
                // Planned path: start weight, losing your chosen kg per week, levelling off at the goal (into the look-ahead too).
                val planFrom = maxOf(pr.startEpochDay, firstDay)
                val plan = (planFrom..today + 30).filter { (it - planFrom) % maxOf(1L, (today + 30 - planFrom) / 40) == 0L || it == today }.map { d ->
                    d to maxOf(pr.targetWeightKg, pr.startWeightKg - pr.goalKgPerWeek * (d - pr.startEpochDay) / 7.0)
                }
                WeightChart3(pts.map { WeightDay(it.epochDay, it.actual, it.trend) }, plan, forecast, pr.targetWeightKg, today)
                Legend(listOf("Weigh-ins" to OneUi.Blue.copy(alpha = 0.6f), "Trend" to OneUi.Blue, "Plan" to OneUi.Amber, "Forecast" to OneUi.Purple, "Goal" to OneUi.Green))
                val planToday = maxOf(pr.targetWeightKg, pr.startWeightKg - pr.goalKgPerWeek * (today - pr.startEpochDay) / 7.0)
                val vsPlan = m.trendKg - planToday
                Note(when {
                    vsPlan <= -0.1 -> "You're ${f1(-vsPlan)} kg ahead of your plan (${f1(planToday)} kg by today at ${f1(pr.goalKgPerWeek)} kg a week)."
                    vsPlan >= 0.1 -> "You're ${f1(vsPlan)} kg behind your plan (${f1(planToday)} kg by today at ${f1(pr.goalKgPerWeek)} kg a week)."
                    else -> "Right on your plan of ${f1(pr.goalKgPerWeek)} kg a week."
                })
                uk.matty77o.leanline.ui.PillButton(onClick = { logOpen = true }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(top = 20.dp).height(52.dp)) {
                    Text("Log weigh-in", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        item {
            AppCard {
                CardTitle("Your numbers")
                Row {
                    Stat("${uk.matty77o.leanline.ui.lostWord(m.actualLostKg)} on the scales", "${f1(kotlin.math.abs(m.actualLostKg))} kg", Modifier.weight(1f), uk.matty77o.leanline.ui.lostColor(m.actualLostKg))
                    Stat("fat ${m.meaning?.let { uk.matty77o.leanline.ui.lostWord(it.estFatLostKg) } ?: ""} (estimate)", m.meaning?.let { "${f1(kotlin.math.abs(it.estFatLostKg))} kg" } ?: "-", Modifier.weight(1f))
                }
                TrendLine(m)
                Spacer(Modifier.height(16.dp))
                Row {
                    Stat("per week now", "${f2(m.prediction.weeklyLossKg)} kg", Modifier.weight(1f))
                    Stat("goal date", m.prediction.central.daysToTarget?.let { Dates.uk(today + it) } ?: "-", Modifier.weight(1f))
                }
            }
        }
        if (showBmi(m)) item { BmiCard(m) }
        change?.let { (title, factors) -> item {
            AppCard {
                CardTitle("Why the scales moved")
                Text(title, style = MaterialTheme.typography.titleMedium)
                Expandable("See the breakdown") {
                factors.forEach { f ->
                    KeyValue(f.label, f.kg?.let { signedKg(it) } ?: "unknown", f.note, when (f.kind) { "fat" -> OneUi.Green; "water" -> OneUi.Teal; "gut" -> OneUi.Amber; else -> Muted })
                }
                Note("Only the first line is fat or lean tissue. Everything else is water, food and waste moving through, which is why one day's reading says little about fat loss.")
                }
            }
        } }
        item { WeightAverages(weights.map { it.epochDay to it.kg }, today) }
        item {
            AppCard {
                CardTitle("What the scales mean")
                m.meaning?.let { w -> KeyValue("Fat ${uk.matty77o.leanline.ui.lostWord(w.estFatLostKg)} (estimate)", "${f1(kotlin.math.abs(w.estFatLostKg))} kg", null, uk.matty77o.leanline.ui.lostColor(w.estFatLostKg)) }
                Expandable("More detail") {
                m.meaning?.let { w ->
                    KeyValue("Scale reading", "${f1(w.actualKg)} kg", "Measured")
                    KeyValue("Smoothed average", "${f1(w.trendKg)} kg", "Only used behind the scenes for goal-date predictions")
                    KeyValue("Fat ${uk.matty77o.leanline.ui.lostWord(w.estFatLostKg)} (estimate)", "${f1(kotlin.math.abs(w.estFatLostKg))} kg", "The leaner you get, the smaller the fat share", uk.matty77o.leanline.ui.lostColor(w.estFatLostKg))
                    KeyValue("Lean tissue and its water ${uk.matty77o.leanline.ui.lostWord(w.estLeanLostKg)} (estimate)", "${f1(kotlin.math.abs(w.estLeanLostKg))} kg")
                    KeyValue("Today vs smoothed average", signedKg(w.shortTermKg), "Water, glycogen and gut contents. Temporary")
                    w.notes.forEach { Note(it) }
                }
                Expandable("Why the scales jump around") {
                    listOf(
                        "Glycogen: each gram of stored carbohydrate holds about 3 g of water, so a high-carb day can add 1-2 kg overnight.",
                        "Salt makes the body hold on to extra water for a day or two.",
                        "Food not yet digested, and a wee or a bowel movement, all change the scales without any change in fat.",
                        "Sweat loss comes straight back when you drink.",
                        "Real fat loss is slow and steady: about 7-9 kcal per gram, so a good deficit is only tens of grams a day."
                    ).forEach { Note("• $it") }
                }
                }
            }
        }
        item { SectionLabel("History") }
        item {
            GroupCard {
                var allW by remember { mutableStateOf(false) }
                val list = weights.reversed().take(if (allW) 60 else 5)
                if (list.isEmpty()) Note("No weigh-ins yet", Modifier.padding(20.dp))
                list.forEachIndexed { i, w -> androidx.compose.runtime.key(w.id) {
                    // Swipe left to delete (with Undo), right to edit.
                    uk.matty77o.leanline.ui.SwipeRow(removeLabel = "Delete", onRemove = { vm.deleteWeightWithUndo(w) }, onEdit = { editing = w }) {
                    Row(Modifier.fillMaxWidth().clickable { editing = w }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${f1(w.kg)} kg" + (w.bodyFatPct?.let { " · ${f1(it)}% fat" } ?: ""), style = MaterialTheme.typography.bodyLarge)
                            Text("${Dates.uk(w.epochDay)} ${Dates.time(w.minuteOfDay)} · ${w.source}", style = MaterialTheme.typography.bodyMedium, color = Muted)
                            w.morningKg?.let { mk -> Text("After eating: counted as ${f1(mk)} kg (about ${f1(w.kg - mk)} kg was food and drink)", style = MaterialTheme.typography.bodySmall, color = OneUi.Orange) }
                            val wc = uk.matty77o.leanline.engine.WeighContext.decode(w.context)
                            if (wc.clean) Text("✓ Clean weigh-in", style = MaterialTheme.typography.bodySmall, color = OneUi.Green)
                            else if (wc.answered) Text(wc.describe(), style = MaterialTheme.typography.bodySmall, color = Muted)
                            else if (w.source == "Manual" && w.epochDay >= Dates.today() - 14)
                                Text("Tap to say if you'd eaten, been to the toilet and what you wore", style = MaterialTheme.typography.bodySmall, color = OneUi.Blue)
                        }
                    }
                    }
                    if (i < list.size - 1) RowDivider(20.dp)
                } }
                if (weights.size > 5) uk.matty77o.leanline.ui.SoftPillButton(onClick = { allW = !allW }, modifier = Modifier.padding(start = 8.dp)) { Text(if (allW) "Show fewer" else "Show all ${minOf(weights.size, 60)}") }
            }
        }
    }
    if (logOpen) LogWeightDialog(vm, today, onDismiss = { logOpen = false }) { kg, bf, min, c -> vm.addWeight(kg, bf, today, min, c); logOpen = false }
    editing?.let { w -> LogWeightDialog(vm, w.epochDay, w, onDismiss = { editing = null }, onRemove = { vm.deleteWeightWithUndo(w); editing = null }) { kg, bf, min, c -> vm.editWeight(w, kg, bf, min, c); editing = null } }
}

/**
 * Log a weigh-in, or edit one ([existing]). The time matters: a reading after eating or drinking is counted at its
 * empty-stomach equivalent, so pick when you actually stood on the scales.
 */
@Composable
fun LogWeightDialog(vm: AppViewModel, day: Long, existing: uk.matty77o.leanline.data.WeightEntity? = null, onDismiss: () -> Unit,
                    onRemove: (() -> Unit)? = null,
                    onSave: (kg: Double, bodyFat: Double?, minute: Int, ctx: uk.matty77o.leanline.engine.WeighContext) -> Unit) {
    val haptic = LocalHapticFeedback.current
    var kg by remember { mutableStateOf(existing?.kg?.let { f2(it) } ?: "") }
    var bf by remember { mutableStateOf(existing?.bodyFatPct?.let { f1(it) } ?: "") }
    var minute by remember { mutableStateOf(existing?.minuteOfDay ?: Dates.nowMinute()) }
    val startCtx = remember { uk.matty77o.leanline.engine.WeighContext.decode(existing?.context) }
    var empty by remember { mutableStateOf(startCtx.emptyStomach) }
    var toilet by remember { mutableStateOf(startCtx.toilet) }
    var clothes by remember { mutableStateOf(startCtx.clothes) }
    val transit by androidx.compose.runtime.produceState<Double?>(null, minute) {
        value = runCatching { vm.temporaryWeight(0.0, existing?.epochDay ?: day, minute).temporaryKg }.getOrNull()
    }
    val v = kg.toDoubleUk(); val bfv = bf.toDoubleUk()
    // The empty-stomach answer decides whether food and drink are estimated, so it's needed.
    val valid = v != null && v in 30.0..300.0 && (bf.isBlank() || (bfv != null && bfv in 3.0..70.0)) && empty != null
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "Log weigh-in" else "Edit weigh-in") },
        text = {
            val history by vm.weights.collectAsState()
            val past = history.filter { it.id != existing?.id }.takeLast(14)
            val last = past.lastOrNull()?.kg
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                uk.matty77o.leanline.ui.NumberDial("Weight", kg, { kg = it }, "kg", OneUi.Blue, step = 0.1, decimals = 1, min = 30.0, max = 300.0,
                    start = last, hint = last?.let { l -> v?.let { uk.matty77o.leanline.ui.signedKg(it - l) + " since last" } ?: "last ${f1(l)} kg" })
                if (past.size >= 2) uk.matty77o.leanline.ui.MiniTrend(past.map { it.kg } + listOfNotNull(v?.takeIf { it in 30.0..300.0 }), OneUi.Blue,
                    caption = "Your last ${past.size} weigh-ins", modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 12.dp))
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 12.dp)) {
                    uk.matty77o.leanline.ui.NumberTile("Body fat (optional)", bf, { bf = it }, "%", OneUi.Orange, Modifier.weight(1f))
                    Column(Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text("Weighed at", style = MaterialTheme.typography.labelMedium, color = Muted)
                        uk.matty77o.leanline.ui.TimeChip(minute, "Weighed at") { minute = it }
                    }
                }
                if (bf.isNotBlank()) {
                    val ctxBf = androidx.compose.ui.platform.LocalContext.current
                    var measured by remember { mutableStateOf(uk.matty77o.leanline.ui.BodyFatPrefs.measured) }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Measured properly", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                            uk.matty77o.leanline.ui.MoreText("A DEXA or Bod Pod scan, or callipers by a trained person. Then Lemy uses your lean mass for resting calories. Bathroom scales are too rough for this, so leave it off for them.")
                        }
                        androidx.compose.material3.Switch(measured, { measured = it; uk.matty77o.leanline.ui.BodyFatPrefs.set(ctxBf, it) })
                    }
                }
                Column { run {
                Text("Had anything to eat or drink yet?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
                uk.matty77o.leanline.ui.PillRow(listOf("No, empty", "Yes"), when (empty) { true -> 0; false -> 1; null -> -1 }) { empty = it == 0 }
                Text("Been to the toilet first?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                uk.matty77o.leanline.ui.PillRow(listOf("Yes", "No"), when (toilet) { true -> 0; false -> 1; null -> -1 }) { toilet = it == 0 }
                Text("Wearing?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                uk.matty77o.leanline.ui.PillRow(listOf("Nothing", "Light", "Dressed"), clothes?.ordinal ?: -1) { clothes = uk.matty77o.leanline.engine.WeighContext.Clothes.entries[it] }
                val c = uk.matty77o.leanline.engine.WeighContext(empty, toilet, clothes)
                val t = transit
                when {
                    c.clean -> Note("Clean weigh-in: the most accurate kind. It counts fully, and it's what \"lost\" is measured from.")
                    empty == true -> Note("Empty stomach, so nothing is taken off. " + (if (toilet == false || clothes == uk.matty77o.leanline.engine.WeighContext.Clothes.DRESSED) "Before the toilet or dressed counts a bit less towards your trend." else ""))
                    empty == false && t != null && t >= 0.1 -> Note("About ${f1(t)} kg of today's logged food and drink was still in you then, so it counts as " +
                        (v?.let { "${f1(it - t)} kg" } ?: "less") + " and only half as much towards your trend.")
                    empty == false -> Note("Nothing logged yet today, so I can't estimate the food and drink. It counts half as much towards your trend.")
                    else -> Note("Answer the first question so I know whether to allow for food and drink.")
                }
                } }
            }
        },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onSave(v!!, bfv, minute, uk.matty77o.leanline.engine.WeighContext(empty, toilet, clothes)) }, enabled = valid) { Text("Save") } },
        dismissButton = { androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            if (onRemove != null) uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = onRemove) { Text("Remove") }
            uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDismiss) { Text("Cancel") } } })
}

/** Weekly and monthly averages of your scale readings, with the change from the period before. */
@Composable
private fun WeightAverages(readings: List<Pair<Long, Double>>, today: Long) {
    if (readings.size < 3) return
    AppCard {
        CardTitle("Weekly and monthly averages")
        val td = java.time.LocalDate.ofEpochDay(today)
        var all by remember { mutableStateOf(false) }
        val weeks = (0 until (if (all) 6 else 4)).map { i ->
            val start = td.with(java.time.DayOfWeek.MONDAY).minusWeeks(i.toLong()).toEpochDay()
            Triple(if (i == 0) "This week" else "w/c ${Dates.uk(start)}", start, start + 6)
        }
        val months = (0 until (if (all) 6 else 3)).map { i ->
            val first = td.withDayOfMonth(1).minusMonths(i.toLong())
            Triple(first.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.UK) + " " + first.year,
                first.toEpochDay(), first.plusMonths(1).toEpochDay() - 1)
        }
        listOf("Weeks" to weeks, "Months" to months).forEach { (label, periods) ->
            Text(label, style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
            val avgs = periods.map { (name, a, b) -> name to readings.filter { it.first in a..b }.map { it.second }.takeIf { it.isNotEmpty() }?.average() }
            avgs.forEachIndexed { i, (name, avg) ->
                if (avg != null) {
                    val prev = avgs.drop(i + 1).firstOrNull { it.second != null }?.second
                    KeyValue(name, "${f1(avg)} kg", prev?.let { "${signedKg(avg - it)} vs the one before" },
                        if (prev != null && avg < prev) OneUi.Green else Muted)
                }
            }
        }
        uk.matty77o.leanline.ui.SoftPillButton(onClick = { all = !all }) { Text(if (all) "Show fewer" else "Show more") }
    }
}

/** How your CGM moved around each meal: a reading at the meal and about 2 hours later. Display only. */
@Composable
private fun GlucoseAfterMeals(vm: AppViewModel) {
    var rows by remember { mutableStateOf<List<AppViewModel.MealGlucose>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { rows = runCatching { vm.mealGlucose() }.getOrDefault(emptyList()) }
    if (rows.isEmpty()) return
    AppCard {
        CardTitle("Glucose after meals")
        Text("Last 14 days, biggest rises first", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(bottom = 6.dp))
        rows.sortedByDescending { it.after - it.before }.take(8).forEach { r ->
            val rise = r.after - r.before
            KeyValue("${Dates.uk(r.day)} · ${r.meal.lowercase().replaceFirstChar { it.uppercase() }}",
                "${uk.matty77o.leanline.ui.d1(r.before)} → ${uk.matty77o.leanline.ui.d1(r.after)} mmol/L",
                "${r.foods.take(70)} · ${f0(r.kcal)} kcal · ${f0(r.carbs)} g carbs",
                if (rise >= 3) OneUi.Red else if (rise >= 1.5) OneUi.Orange else OneUi.Green)
        }
        Note("CGM readings shown for your information only. Not treatment or insulin advice; talk to your diabetes team about patterns.")
    }
}

/** A square-ish tile for the Insights page. */
@Composable
private fun InsightTile(emoji: String, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.height(112.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surface)
        .bouncyClick(onClick).padding(16.dp)) {
        Text(emoji, fontSize = 24.sp)
        Spacer(Modifier.weight(1f))
        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

