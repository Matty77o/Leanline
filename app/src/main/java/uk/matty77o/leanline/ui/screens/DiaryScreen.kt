package uk.matty77o.leanline.ui.screens


import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.rounded.Close
import uk.matty77o.leanline.ui.CardTitle
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.data.FoodLogEntity
import uk.matty77o.leanline.engine.Exercise
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.engine.Nutrients
import uk.matty77o.leanline.engine.Targets
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.EmojiBadge
import uk.matty77o.leanline.ui.Glucose
import uk.matty77o.leanline.ui.IconBadge
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.bouncyClick
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.TabPage
import uk.matty77o.leanline.ui.Tag
import uk.matty77o.leanline.ui.emoji
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.tint
import uk.matty77o.leanline.ui.toDoubleUk
import uk.matty77o.leanline.ui.toInput
import java.time.DayOfWeek
import java.time.LocalDate

private fun waterLabel(ml: Int): String = uk.matty77o.leanline.engine.Fluid.label(ml)

@Composable
fun DiaryScreen(vm: AppViewModel, m: DashboardModel) {
    val day by vm.selectedDay.collectAsState()
    val logs by vm.dayLogs.collectAsState()
    val ex by vm.dayExercises.collectAsState()
    val de by vm.dayEntity.collectAsState()
    val glucose by vm.glucose.collectAsState()
    val total = Nutrients.sum(logs.map { it.nutrients() })
    val isToday = day == Dates.today()
    // Rest mode after a seizure: today's diary has no calorie summary, meal budgets, exercise or steps.
    val restEndSeizure by vm.seizureRestrictionEndMs.collectAsState()
    val restEndBreak by vm.breakEndMs.collectAsState()
    val restEnd = maxOf(restEndSeizure, restEndBreak)
    val onBreakNow = System.currentTimeMillis() < restEndBreak && System.currentTimeMillis() >= restEndSeizure
    val feastDay = uk.matty77o.leanline.engine.FeastDays.on(day)
    val rest = isToday && restEnd > System.currentTimeMillis() || feastDay != null
    var timeline by remember { mutableStateOf(false) }

    val focus = uk.matty77o.leanline.ui.RingPrefs.load(androidx.compose.ui.platform.LocalContext.current).collectAsState().value.hero
    val headline = if (focus == uk.matty77o.leanline.engine.TodayRings.Metric.CALORIES || focus == uk.matty77o.leanline.engine.TodayRings.Metric.WATER || focus == uk.matty77o.leanline.engine.TodayRings.Metric.STEPS)
        "${f0(total.kcal)} kcal eaten" + if (isToday) " · ${f0(m.targets.kcal - total.kcal)} left" else ""
    else {
        val (v, t) = when (focus) {
            uk.matty77o.leanline.engine.TodayRings.Metric.CARBS -> total.carbs to m.targets.carbs; uk.matty77o.leanline.engine.TodayRings.Metric.SUGARS -> total.sugars to m.targets.sugars
            uk.matty77o.leanline.engine.TodayRings.Metric.FAT -> total.fat to m.targets.fat; uk.matty77o.leanline.engine.TodayRings.Metric.SAT_FAT -> total.satFat to m.targets.satFat
            uk.matty77o.leanline.engine.TodayRings.Metric.SALT -> total.salt to m.targets.salt; uk.matty77o.leanline.engine.TodayRings.Metric.PROTEIN -> total.protein to m.targets.protein
            else -> total.fibre to m.targets.fibre }
        val word = focus.label.lowercase()
        "${uk.matty77o.leanline.engine.TodayRings.fmt(focus, v)} g $word" + (if (isToday) " · " + (if (focus.kind == uk.matty77o.leanline.engine.TodayRings.Kind.LIMIT)
            (if (v <= t) "${uk.matty77o.leanline.engine.TodayRings.fmt(focus, t - v)} g left" else "${uk.matty77o.leanline.engine.TodayRings.fmt(focus, v - t)} g over")
            else "of ${uk.matty77o.leanline.engine.TodayRings.fmt(focus, t)} g") else "") + " · ${f0(total.kcal)} kcal"
    }
    TabPage("Diary", Dates.friendly(day)) {
        item { WeekStrip(day) { vm.selectedDay.value = it } }
        item { FoodTools() }
        // Plan ahead: future days hold planned food (counted only once ticked); copy a day or a meal anywhere.
        item { PlanAndCopy(vm, m, day, logs.isNotEmpty()) }
        if (!rest) item { DiaryNutritionSummary(total, m) }
        if (!rest) item(key = "missed") { MissedNote(vm, day, logs.size) }
        else item { uk.matty77o.leanline.ui.Note(if (feastDay != null && !onBreakNow && restEnd <= System.currentTimeMillis()) "${feastDay.emoji} ${feastDay.name}: unlimited, no need to log. Anything you do log is just for you." else if (onBreakNow) "On a break: no calories or targets until it ends. Logging is optional." else "Rest mode after a seizure: no calories or targets until the pause ends. Logging is optional.") }
        item {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                uk.matty77o.leanline.ui.PillRow(listOf("Diary", "Timeline"), if (timeline) 1 else 0) { timeline = it == 1 }
            }
        }
        if (timeline) item { TimelineView(vm, m, day) }
        else {
            Meal.entries.forEach { meal ->
                item(key = meal.name) { MealCard(vm, meal, day, logs.filter { it.meal == meal.name }, glucose, if (isToday && !rest) m.meals.first { it.meal == meal }.adjusted.kcal else null, m.targets) }
            }
            if (!rest) {
                item { ExerciseCard(vm, m, day, ex) }
                item { StepsSleepCard(vm, de, day) }
            }
            item { DrinksCard(vm, day) }
            item { ToiletCard(vm, day) }
        }
        item(key = "ad") { uk.matty77o.leanline.plus.AdBanner("diary") }
    }
}


@Composable
private fun DiaryNutritionSummary(total: Nutrients, m: DashboardModel) {
    val caloriesLeft = m.targets.kcal - total.kcal
    // The first figure is whatever's in the big ring on Today; calories sit beside it if they're not the focus.
    val focus = uk.matty77o.leanline.ui.RingPrefs.load(androidx.compose.ui.platform.LocalContext.current).collectAsState().value.hero
    fun amount(mt: uk.matty77o.leanline.engine.TodayRings.Metric) = when (mt) {
        uk.matty77o.leanline.engine.TodayRings.Metric.CARBS -> total.carbs to m.targets.carbs; uk.matty77o.leanline.engine.TodayRings.Metric.SUGARS -> total.sugars to m.targets.sugars; uk.matty77o.leanline.engine.TodayRings.Metric.FAT -> total.fat to m.targets.fat
        uk.matty77o.leanline.engine.TodayRings.Metric.SAT_FAT -> total.satFat to m.targets.satFat; uk.matty77o.leanline.engine.TodayRings.Metric.SALT -> total.salt to m.targets.salt; uk.matty77o.leanline.engine.TodayRings.Metric.PROTEIN -> total.protein to m.targets.protein
        uk.matty77o.leanline.engine.TodayRings.Metric.FIBRE -> total.fibre to m.targets.fibre; else -> total.kcal to m.targets.kcal }
    val first = if (focus == uk.matty77o.leanline.engine.TodayRings.Metric.WATER || focus == uk.matty77o.leanline.engine.TodayRings.Metric.STEPS) uk.matty77o.leanline.engine.TodayRings.Metric.CALORIES else focus
    val second = if (first == uk.matty77o.leanline.engine.TodayRings.Metric.CALORIES) uk.matty77o.leanline.engine.TodayRings.Metric.CARBS else uk.matty77o.leanline.engine.TodayRings.Metric.CALORIES
    AppCard(padding = 18.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(first, second).forEachIndexed { i, mt ->
                val (v, t) = amount(mt)
                val unit = if (mt == uk.matty77o.leanline.engine.TodayRings.Metric.CALORIES) "kcal" else "g"
                Column(Modifier.weight(1f)) {
                    Text(if (mt == uk.matty77o.leanline.engine.TodayRings.Metric.CARBS) "Carbohydrates" else mt.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("${uk.matty77o.leanline.engine.TodayRings.fmt(mt, v)} $unit", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = if (i == 0) MaterialTheme.colorScheme.onSurface else OneUi.Blue)
                    if (mt.kind == uk.matty77o.leanline.engine.TodayRings.Kind.LIMIT) { val left = t - v
                        Text(if (left >= 0) "${uk.matty77o.leanline.engine.TodayRings.fmt(mt, left)} $unit left" else "${uk.matty77o.leanline.engine.TodayRings.fmt(mt, -left)} $unit over", style = MaterialTheme.typography.bodySmall,
                            color = if (left >= 0) OneUi.Green else OneUi.Orange) }
                    else Text("of ${uk.matty77o.leanline.engine.TodayRings.fmt(mt, t)} $unit target", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        }
        @Suppress("UNUSED_VARIABLE") val unused = caloriesLeft
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Protein", style = MaterialTheme.typography.labelLarge, color = Muted)
                Text("${f0(total.protein)} g", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Target ${f0(m.targets.protein)} g", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
            Column(Modifier.weight(1f)) {
                Text("Fat", style = MaterialTheme.typography.labelLarge, color = Muted)
                Text("${f0(total.fat)} g", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Target ${f0(m.targets.fat)} g", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
            Column(Modifier.weight(1f)) {
                Text("Fibre", style = MaterialTheme.typography.labelLarge, color = Muted)
                Text("${f0(total.fibre)} g", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Target ${f0(m.targets.fibre)} g", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
        }
    }
}

@Composable
private fun WeekStrip(selected: Long, onSelect: (Long) -> Unit) {
    val sel = LocalDate.ofEpochDay(selected)
    val monday = sel.with(DayOfWeek.MONDAY)
    val today = Dates.today()
    AppCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onSelect(selected - 7) }, modifier = Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous week") }
            Row(Modifier.weight(1f)) {
                (0..6).forEach { i ->
                    val d = monday.plusDays(i.toLong()); val e = d.toEpochDay()
                    val isSel = e == selected; val future = e > today
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).then(if (e <= today + 14) Modifier.clickable { onSelect(e) } else Modifier).padding(vertical = 4.dp)) {
                        uk.matty77o.leanline.ui.FitLine(d.dayOfWeek.name.take(1), style = MaterialTheme.typography.labelMedium, color = Muted)
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.size(34.dp).clip(CircleShape).background(when {
                            isSel -> MaterialTheme.colorScheme.primary
                            e == today -> MaterialTheme.colorScheme.secondaryContainer
                            else -> Color.Transparent
                        }), contentAlignment = Alignment.Center) {
                            uk.matty77o.leanline.ui.FitLine(d.dayOfMonth.toString(), style = MaterialTheme.typography.labelLarge,
                                color = when { isSel -> MaterialTheme.colorScheme.onPrimary; future -> Muted.copy(alpha = 0.4f); else -> MaterialTheme.colorScheme.onSurface })
                        }
                    }
                }
            }
            IconButton(onClick = { onSelect((selected + 7).coerceAtMost(today + 14)) }, enabled = selected < today + 14, modifier = Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next week") }
        }
    }
}

@Composable
private fun MealCard(vm: AppViewModel, meal: Meal, day: Long, items: List<FoodLogEntity>, glucose: List<uk.matty77o.leanline.data.GlucoseEntity>, suggested: Double?, targets: Targets) {
    val nav = LocalNav.current
    AppCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(meal.emoji, meal.tint, 46.dp)
            Spacer(Modifier.width(14.dp))
            var mealOpen by remember { mutableStateOf(false) }
            if (mealOpen) MealNutritionDialog(vm, meal, items, targets) { mealOpen = false }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                .then(if (items.isNotEmpty()) Modifier.clickable { mealOpen = true } else Modifier)) {
                Text(meal.label, style = MaterialTheme.typography.titleLarge)
                val fx = uk.matty77o.leanline.ui.focusNutrient()
                val fTotal = fx?.let { m -> items.sumOf { uk.matty77o.leanline.engine.TodayRings.foodValue(m, it.carbs, it.sugars, it.fat, it.satFat, it.salt, it.protein, it.fibre) ?: 0.0 } }
                Text(
                    if (items.isEmpty()) suggested?.let { "Suggested " + (fx?.let { f -> uk.matty77o.leanline.engine.TodayRings.mealShare(f, targets, it) }?.let { t -> "$t · " } ?: "") + "${f0(it)} kcal" } ?: "Nothing logged"
                    else (if (fx != null && fTotal != null) uk.matty77o.leanline.engine.TodayRings.foodText(fx, fTotal).replaceFirstChar { it.uppercase() } + " · " else "") + "${f0(items.sumOf { it.kcal })} kcal" +
                        (items.mapNotNull { it.lemyPoints }.takeIf { it.isNotEmpty() }?.let { " · 🟢 ${f0(it.sum())} LP" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // Macros as one tidy line underneath instead of a long wrapping sentence.
                if (items.isNotEmpty()) uk.matty77o.leanline.ui.FitLine("C ${f0(items.sumOf { it.carbs })} g  ·  P ${f0(items.sumOf { it.protein })} g  ·  F ${f0(items.sumOf { it.fat })} g",
                    style = MaterialTheme.typography.labelMedium, color = Muted, minScale = 0.8f)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable { nav.push(Route.AddFood(meal, day)) },
                contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Add to ${meal.label}", tint = MaterialTheme.colorScheme.onPrimary) }
        }
        if (items.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            items.forEach { androidx.compose.runtime.key(it.id) { LogRow(vm, it, targets) { vm.deleteLog(it) } } }
            // Until the first swipe: a hint that foods can be swiped.
            val hctx = androidx.compose.ui.platform.LocalContext.current
            if (!SwipeHint.used(hctx) && SwipeHint.showHere(meal, day))
                Note("Tip: swipe a food left to remove it, or right to change it.")
            if (glucose.isNotEmpty() && meal == Meal.SNACKS) {
                val dayStart = LocalDate.ofEpochDay(day).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
                // Each distinct snack time is its own event; never use the first snack as the
                // reference point for every other snack logged during the day.
                items.groupBy { it.minuteOfDay }.toSortedMap().forEach { (minute, _) ->
                    val snackMs = dayStart + minute * 60_000L
                    val before = Glucose.beforeSnack(glucose, snackMs)
                    val after = Glucose.afterSnack(glucose, snackMs)
                    val followUpPending = day == Dates.today() &&
                        System.currentTimeMillis() < snackMs + 25 * 60_000L
                    if (before != null || after != null || followUpPending) {
                        Text("Snack · ${Dates.time(minute)}",
                            style = MaterialTheme.typography.labelMedium, color = Muted,
                            modifier = Modifier.padding(top = 10.dp))
                        Text(
                            when {
                                before != null && after != null -> "CGM ${uk.matty77o.leanline.ui.d1(before.mmol)} → ${uk.matty77o.leanline.ui.d1(after.mmol)} mmol/L · around 15 min after"
                                after != null -> "CGM ${uk.matty77o.leanline.ui.d1(after.mmol)} mmol/L · around 15 min after"
                                before != null && followUpPending -> "CGM ${uk.matty77o.leanline.ui.d1(before.mmol)} mmol/L before · follow-up pending"
                                before != null -> "CGM ${uk.matty77o.leanline.ui.d1(before.mmol)} mmol/L before · no matching follow-up reading"
                                else -> "Waiting for a follow-up CGM reading"
                            },
                            style = MaterialTheme.typography.labelLarge, color = OneUi.Red)
                    }
                }
                Text("Individual snack times · CGM display only, not treatment advice.",
                    style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
            } else if (glucose.isNotEmpty()) {
                val first = items.minOf { it.minuteOfDay }
                val t0 = LocalDate.ofEpochDay(day).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + first * 60_000L
                val before = Glucose.near(glucose, t0); val after = Glucose.near(glucose, t0 + 2 * 3_600_000L)
                if (before != null || after != null) Text(
                    if (after != null) "Glucose ${before?.let { uk.matty77o.leanline.ui.d1(it.mmol) } ?: "?"} → ${uk.matty77o.leanline.ui.d1(after.mmol)} mmol/L two hours later"
                    else "Glucose ${uk.matty77o.leanline.ui.d1(before!!.mmol)} mmol/L at the meal · 2-hour reading not available yet",
                    style = MaterialTheme.typography.labelLarge, color = OneUi.Red, modifier = Modifier.padding(top = 10.dp))
            }
        }
        val usualMap by vm.usuals.collectAsState()
        val usual = usualMap[meal.name].orEmpty().filter { u -> items.none { it.name.equals(u.name, true) } }
        if (usual.isNotEmpty() && day <= Dates.today()) {
            Text("Your usuals · tap to log", style = MaterialTheme.typography.labelMedium, color = Muted, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            usual.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    row.forEach { u ->
                        androidx.compose.material3.Surface(
                            shape = RoundedCornerShape(14.dp), color = meal.tint.copy(alpha = 0.14f),
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { vm.logUsual(u, day) }
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text("+ ${u.name}", style = MaterialTheme.typography.labelLarge, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("${f0(u.grams)} ${unitOf(u.isLiquid)} · ${f0(u.kcal)} kcal", style = MaterialTheme.typography.labelSmall, color = Muted)
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (items.isEmpty() && day <= Dates.today()) {
            Text("Copy from yesterday", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(50)).clickable { vm.copyMeal(day - 1, meal, day) }.padding(horizontal = 4.dp, vertical = 6.dp))
        }
    }
}

/** Shows the swipe tip once per day's first meal with food, until a swipe has been used. */
internal object SwipeHint {
    private var shownFor: Pair<Long, Meal>? = null
    fun used(ctx: android.content.Context) = ctx.getSharedPreferences("diary_hint", android.content.Context.MODE_PRIVATE).getBoolean("swiped", false)
    fun markUsed(ctx: android.content.Context) = ctx.getSharedPreferences("diary_hint", android.content.Context.MODE_PRIVATE).edit().putBoolean("swiped", true).apply()
    fun showHere(meal: Meal, day: Long): Boolean {
        val s = shownFor
        if (s == null || s.first != day) { shownFor = day to meal; return true }
        return s.second == meal
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogRow(vm: AppViewModel, l: FoodLogEntity, targets: Targets, onDelete: () -> Unit) {
    var details by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val ctxS = androidx.compose.ui.platform.LocalContext.current
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    // Swipe left to remove (with Undo), swipe right to edit the amount, time or meal.
    uk.matty77o.leanline.ui.SwipeRow(onRemove = { SwipeHint.markUsed(ctxS); vm.deleteLogWithUndo(l) },
        onEdit = { SwipeHint.markUsed(ctxS); editing = true }, removeLabel = "Remove ${l.name}", editLabel = "Change ${l.name}") {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).clickable { details = true }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(l.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text((if (l.name.endsWith("(takeaway)")) "${f0(l.grams)} portion · calories only" else "${f0(l.grams)} ${unitOf(l.isLiquid)}") + " · ${Dates.time(l.minuteOfDay)}" + (l.lemyPoints?.let { " · 🟢 ${uk.matty77o.leanline.engine.LemyPoints.label(it, l.kcal)}" } ?: ""), style = MaterialTheme.typography.bodySmall, color = Muted)
            // A high-sugar snack logged while glucose was under 3.9.
            val hypo by vm.hypoIds.collectAsState()
            if (l.id in hypo) Row(Modifier.padding(top = 4.dp)) { uk.matty77o.leanline.ui.Tag("HYPO TREATMENT", OneUi.Red) }
        }
        Spacer(Modifier.width(12.dp))
        val fx = uk.matty77o.leanline.ui.focusNutrient()
        val fv = fx?.let { uk.matty77o.leanline.engine.TodayRings.foodValue(it, l.carbs, l.sugars, l.fat, l.satFat, l.salt, l.protein, l.fibre) }
        if (fx != null && fv != null) Column(horizontalAlignment = Alignment.End) {
            Text(uk.matty77o.leanline.engine.TodayRings.foodText(fx, fv), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
            Text("${f0(l.kcal)} kcal", style = MaterialTheme.typography.labelSmall, color = Muted)
        } else Text("${f0(l.kcal)} kcal", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
    }
    }
    if (details) FoodNutritionDialog(vm, l, targets, { details = false }, onDelete)
    if (editing) EditLogDialog(vm, l) { editing = false }
}

@Composable
private fun FoodNutritionDialog(vm: AppViewModel, l: FoodLogEntity, targets: Targets, onDismiss: () -> Unit, onDelete: () -> Unit) {
    var edit by remember { mutableStateOf(false) }
    uk.matty77o.leanline.ui.LemyDialog(
        onDismissRequest = onDismiss,
        title = null,
        text = {
            val prof by vm.profile.collectAsState()
            val ctxP = androidx.compose.ui.platform.LocalContext.current
            Column {
                // The photo kept from photo logging, if this was logged that way.
                val photo = remember(l.foodId) { uk.matty77o.leanline.net.FoodPhoto.photoFor(ctxP, l.foodId) }
                photo?.let { f -> remember(f) { runCatching { android.graphics.BitmapFactory.decodeFile(f.absolutePath, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }.getOrNull() }
                    ?.let { androidx.compose.foundation.Image(it, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(18.dp))); Spacer(Modifier.height(10.dp)) } }
                FoodNutritionContent(l, targets, prof?.healthProfile())
            }
            if (edit) EditLogDialog(vm, l) { edit = false; onDismiss() }
        },
        confirmButton = {
            uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { edit = true }) { Text("Edit") }
        },
        dismissButton = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = onDelete, modifier = Modifier.weight(1f)) { Text("Delete") }
                uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Close") }
            }
        }
    )
}

/** Tap a meal's name: everything in it added up, in the same layout as one food, plus what made up the calories. */
@Composable
private fun MealNutritionDialog(vm: AppViewModel, meal: Meal, items: List<FoodLogEntity>, targets: Targets, onDismiss: () -> Unit) {
    val prof by vm.profile.collectAsState()
    val total = remember(items) { mealTotal(meal, items) }
    val takeaway = items.any { it.name.endsWith("(takeaway)") }
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onDismiss, title = null,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FoodNutritionContent(total, targets, prof?.healthProfile(),
                    subtitle = "${items.size} ${if (items.size == 1) "item" else "items"} · " +
                        (if (takeaway || items.any { it.isLiquid } != items.all { it.isLiquid }) "" else "${f0(total.grams)} ${unitOf(total.isLiquid)} · ") + Dates.time(items.minOf { it.minuteOfDay }) +
                        (items.maxOf { it.minuteOfDay }.takeIf { it != items.minOf { m -> m.minuteOfDay } }?.let { "–${Dates.time(it)}" } ?: ""),
                    trafficLights = !takeaway)
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Text("Where the calories came from", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                MealBreakdown(items, meal.tint)
            }
        },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDismiss) { Text("Close") } })
}

/** One food log adding up every item in a meal (for the shared nutrition layout). */
internal fun mealTotal(meal: Meal, items: List<FoodLogEntity>) = FoodLogEntity(
    epochDay = items.firstOrNull()?.epochDay ?: 0, minuteOfDay = items.minOfOrNull { it.minuteOfDay } ?: 0, meal = meal.name, foodId = null,
    name = meal.label, grams = items.sumOf { it.grams }, kcal = items.sumOf { it.kcal }, protein = items.sumOf { it.protein },
    fat = items.sumOf { it.fat }, satFat = items.sumOf { it.satFat }, carbs = items.sumOf { it.carbs }, sugars = items.sumOf { it.sugars },
    fibre = items.sumOf { it.fibre }, salt = items.sumOf { it.salt }, polyols = items.sumOf { it.polyols },
    isLiquid = items.isNotEmpty() && items.all { it.isLiquid })

/** Each item's share of the meal's calories, biggest first. */
@Composable
internal fun MealBreakdown(items: List<FoodLogEntity>, tint: Color) {
    val total = items.sumOf { it.kcal }.takeIf { it > 0 } ?: 1.0
    items.sortedByDescending { it.kcal }.forEach { f ->
        val share = (f.kcal / total).coerceIn(0.0, 1.0)
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text("${f0(f.kcal)} kcal", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(pct(f.kcal, total), style = MaterialTheme.typography.labelSmall, color = Muted,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(40.dp))
            }
            Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(tint.copy(alpha = 0.16f))) {
                Box(Modifier.fillMaxWidth(share.toFloat()).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(tint))
            }
        }
    }
}

/** The body of the food pop-up (also used for screenshots). */
@Composable
internal fun FoodNutritionContent(l: FoodLogEntity, targets: Targets, health: uk.matty77o.leanline.engine.HealthProfile? = null,
                                  subtitle: String? = null, trafficLights: Boolean = true) {
    val portion = l.name.endsWith("(takeaway)") || !trafficLights
            Column {
                Text(l.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle ?: ((if (portion) "1 portion" else "${f0(l.grams)} ${unitOf(l.isLiquid)}") + " · ${Dates.time(l.minuteOfDay)}"), style = MaterialTheme.typography.bodyMedium, color = Muted)
                Spacer(Modifier.height(14.dp))
                // Calories ring + where they come from
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val frac = if (targets.kcal > 0) (l.kcal / targets.kcal).coerceIn(0.0, 1.0).toFloat() else 0f
                    Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.foundation.Canvas(Modifier.size(72.dp)) {
                            drawArc(OneUi.Orange.copy(alpha = 0.16f), -90f, 360f, false, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
                            drawArc(OneUi.Orange, -90f, 360f * frac.coerceAtLeast(0.02f), false, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(f0(l.kcal), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text("kcal", style = MaterialTheme.typography.labelSmall, color = Muted)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${pct(l.kcal, targets.kcal)} of today's ${f0(targets.kcal)} kcal", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2)
                        Spacer(Modifier.height(8.dp))
                        MacroSplit(l)
                    }
                }
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Spacer(Modifier.height(6.dp))
                // UK front-of-pack traffic lights for fat, saturates, sugars and salt: per 100 g for food, and the
                // stricter drink limits per 100 ml (half the food ones, as the FSA guidance sets them) for drinks.
                val per100 = if (!portion && l.grams > 0) 100.0 / l.grams else null
                val drink = l.isLiquid
                // Most relevant first for this person; everything is always shown.
                val order = nutrientOrder(health, uk.matty77o.leanline.ui.RingPrefs.focus(androidx.compose.ui.platform.LocalContext.current))
                order.forEach { key -> when (key) {
                    "carbs" -> { NutrientLine("Carbs", l.carbs, targets.carbs, OneUi.Blue)
                        NutrientLine("Sugars", l.sugars, targets.sugars, OneUi.Red, indent = true, light = per100?.let { light(l.sugars * it, if (drink) 2.5 else 5.0, if (drink) 11.25 else 22.5) }) }
                    "protein" -> NutrientLine("Protein", l.protein, targets.protein, OneUi.Green)
                    "fat" -> { NutrientLine("Fat", l.fat, targets.fat, OneUi.Purple, light = per100?.let { light(l.fat * it, if (drink) 1.5 else 3.0, if (drink) 8.75 else 17.5) })
                        NutrientLine("Saturates", l.satFat, targets.satFat, OneUi.Purple, indent = true, light = per100?.let { light(l.satFat * it, if (drink) 0.75 else 1.5, if (drink) 2.5 else 5.0) }) }
                    "fibre" -> NutrientLine("Fibre", l.fibre, targets.fibre, OneUi.Teal)
                    "salt" -> NutrientLine("Salt", l.salt, 6.0, Muted, light = per100?.let { light(l.salt * it, 0.3, if (drink) 0.75 else 1.5) })
                } }
                // A single food whose label doesn't add up: say so, and what's most likely wrong (nothing is changed).
                if (trafficLights && !portion && l.grams > 0 && l.foodId != null) {
                    val chk = uk.matty77o.leanline.engine.Nutrition.check(l.nutrients().scale(100.0 / l.grams))
                    if (!chk.ok) Row(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(OneUi.Orange.copy(alpha = 0.12f))
                        .padding(12.dp)) {
                        Text("⚠️", modifier = Modifier.padding(end = 10.dp))
                        Text("The label's calories don't add up from its carbs, protein and fat (${f0(chk.declaredKcal)} vs about ${f0(chk.computedKcal)} kcal per 100 g)." +
                            (chk.likelyCause?.let { " $it." } ?: " Check the pack.") + " Lemy uses the label's figure.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                if (health?.glucoseRelevant == true && l.carbs > 0) Note("${grams(l.carbs)} carbs in this portion. Use your own diabetes plan for anything to do with insulin.")
                if (per100 != null) {
                    Spacer(Modifier.height(6.dp))
                    Text("Bars: share of your daily targets. Dots: UK traffic lights per 100 g.", style = MaterialTheme.typography.labelSmall, color = Muted)
                }
    }
}

/** Which nutrients lead, by goal and health. */
internal fun nutrientOrder(h: uk.matty77o.leanline.engine.HealthProfile?, focus: uk.matty77o.leanline.engine.TodayRings.Metric? = null): List<String> {
    val base = baseNutrientOrder(h)
    // Whatever's in the big ring on Today comes first (sugar sits under carbs, saturates under fat).
    val key = when (focus) {
        uk.matty77o.leanline.engine.TodayRings.Metric.CARBS, uk.matty77o.leanline.engine.TodayRings.Metric.SUGARS -> "carbs"
        uk.matty77o.leanline.engine.TodayRings.Metric.FAT, uk.matty77o.leanline.engine.TodayRings.Metric.SAT_FAT -> "fat"
        uk.matty77o.leanline.engine.TodayRings.Metric.PROTEIN -> "protein"; uk.matty77o.leanline.engine.TodayRings.Metric.FIBRE -> "fibre"
        uk.matty77o.leanline.engine.TodayRings.Metric.SALT -> "salt"; else -> null }
    return if (key != null && key in base) listOf(key) + (base - key) else base
}

private fun baseNutrientOrder(h: uk.matty77o.leanline.engine.HealthProfile?): List<String> {
    if (h == null) return listOf("carbs", "protein", "fat", "fibre", "salt")
    return when {
        h.glucoseRelevant -> listOf("carbs", "fibre", "protein", "fat", "salt")
        uk.matty77o.leanline.engine.HealthProfile.Goal.BUILD_MUSCLE in h.goals || uk.matty77o.leanline.engine.HealthProfile.Goal.BUILD_STRENGTH in h.goals || uk.matty77o.leanline.engine.HealthProfile.Goal.RECOMPOSITION in h.goals -> listOf("protein", "carbs", "fat", "fibre", "salt")
        uk.matty77o.leanline.engine.HealthProfile.Goal.LOSE_WEIGHT in h.goals -> listOf("protein", "fibre", "carbs", "fat", "salt")
        else -> listOf("carbs", "protein", "fat", "fibre", "salt")
    }
}

private fun pct(v: Double, t: Double) = when {
    t <= 0 -> "–"
    v > 0 && v / t < 0.005 -> "<1%"
    else -> "${kotlin.math.round(v / t * 100).toInt()}%"
}

/** 1 decimal under 10 g, whole numbers above; never "0.00". */
private fun grams(v: Double) = when {
    v <= 0.0 -> "0 g"
    v < 0.1 -> "<0.1 g"
    v < 10 -> "${"%.1f".format(v).removeSuffix(".0")} g"
    else -> "${kotlin.math.round(v).toInt()} g"
}

/** UK front-of-pack colour: green = low, amber = medium, red = high. */
private fun light(per100: Double, low: Double, high: Double) = when {
    per100 <= low -> Color(0xFF34A853)
    per100 > high -> Color(0xFFE5484D)
    else -> Color(0xFFF2A100)
}

/** Where this food's calories come from: carbs, protein and fat as one bar. */
@Composable
private fun MacroSplit(l: FoodLogEntity) {
    val c = l.carbs * 4; val p = l.protein * 4; val f = l.fat * 9
    val total = c + p + f
    if (total <= 0) { Text("No macro breakdown for this entry", style = MaterialTheme.typography.bodySmall, color = Muted); return }
    Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
        listOf(c to OneUi.Blue, p to OneUi.Green, f to OneUi.Purple).filter { it.first > 0 }.forEach { (v, col) ->
            Box(Modifier.weight((v / total).toFloat()).fillMaxHeight().background(col))
        }
    }
    Spacer(Modifier.height(6.dp))
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(Triple("Carbs", c, OneUi.Blue), Triple("Protein", p, OneUi.Green), Triple("Fat", f, OneUi.Purple)).filter { it.second / total >= 0.005 }.forEach { (n, v, col) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(col))
                Spacer(Modifier.width(4.dp))
                Text("$n ${kotlin.math.round(v / total * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1)
            }
        }
    }
}

@Composable
private fun NutrientLine(label: String, value: Double, target: Double, colour: Color, indent: Boolean = false, light: Color? = null) {
    val frac = if (target > 0) (value / target).coerceIn(0.0, 1.0).toFloat() else 0f
    // Dots all sit in one column on the left; only the label text is indented for "sugars" and "saturates".
    Row(Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(light ?: Color.Transparent))
        Spacer(Modifier.width(if (indent) 22.dp else 10.dp))
        Text(label, style = if (indent) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            color = if (indent) Muted else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(44.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(colour.copy(alpha = 0.16f))) {
            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(colour))
        }
        Text(grams(value), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(56.dp), maxLines = 1)
        Text(pct(value, target), style = MaterialTheme.typography.labelSmall, color = Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(40.dp), maxLines = 1)
    }
}

@Composable
fun EditLogDialog(vm: AppViewModel, l: FoodLogEntity, onDismiss: () -> Unit) {
    var grams by remember { mutableStateOf(f0(l.grams).replace(",", "")) }
    var minute by remember { mutableStateOf(l.minuteOfDay) }
    var meal by remember { mutableStateOf(runCatching { Meal.valueOf(l.meal) }.getOrDefault(Meal.SNACKS)) }
    val g = grams.toDoubleUk()
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onDismiss, title = { Text(l.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                uk.matty77o.leanline.ui.NumberDial("Amount", grams, { grams = it }, if (l.isLiquid) "ml" else "grams", OneUi.Green, step = 5.0, max = 5000.0,
                    hint = if (l.grams > 0) "was ${f0(l.grams)} ${unitOf(l.isLiquid)}" else null, error = g == null || g <= 0)
                if (l.isLiquid) uk.matty77o.leanline.ui.DrinkSizes(Modifier.padding(top = 10.dp)) { grams = it.toString() }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(g?.takeIf { it > 0 && l.grams > 0 }?.let { "${f0(l.kcal * it / l.grams)} kcal" } ?: "– kcal",
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text("for this amount", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    uk.matty77o.leanline.ui.TimeChip(minute, "Eaten at") { minute = it }
                }
                Spacer(Modifier.height(12.dp))
                // Two rows of two so every meal name fits in full.
                Meal.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        pair.forEach { m -> uk.matty77o.leanline.ui.Pill(m.label, m == meal, Modifier.weight(1f)) { meal = m } }
                    }
                }
            }
        },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { vm.editLog(l, g!!, minute, meal); onDismiss() }, enabled = g != null && g > 0) { Text("Save") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDismiss) { Text("Cancel") } })
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ExerciseCard(vm: AppViewModel, m: DashboardModel, day: Long, ex: List<ExerciseEntity>) {
    val nav = LocalNav.current
    val body = m.metabolic.body(m.trendKg)
    // One outing recorded by Google Fit, Samsung Health and GPS shows once; its page lists the other recordings.
    val groups = walkGroups(ex)
    val hidden = uk.matty77o.leanline.engine.WalkGroups.hidden(groups)
    val results = ex.filter { it.id !in hidden }.map { it to Exercise.evaluate(body, it.toInput()) }
    AppCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.FitnessCenter, OneUi.Orange, 46.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Exercise", style = MaterialTheme.typography.titleLarge)
                val added = results.filter { it.second.counted }.sumOf { it.second.netKcal }
                val inSteps = results.count { !it.second.counted }
                Text(when {
                    ex.isEmpty() -> "Add any workout, or track a walk with GPS"
                    inSteps > 0 && added < 1 -> "Walks are counted in your steps"
                    inSteps > 0 -> "${f0(added)} kcal added · walks in steps"
                    else -> "${f0(added)} kcal above resting"
                }, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable { nav.push(Route.AddExercise(day)) },
                contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Add exercise", tint = MaterialTheme.colorScheme.onPrimary) }
        }
        results.forEach { (e, r) ->
            HorizontalDivider(Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { nav.push(Route.ExerciseDetail(e.id)) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    // Name on one line, time and length underneath (no more wrapping "· 1 min · 10:00").
                    Text(e.notes.takeIf { it.isNotBlank() && !it.startsWith("≈") } ?: runCatching { ExerciseType.valueOf(e.type).label }.getOrDefault(e.type),
                        style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${Dates.time(e.minuteOfDay)} · ${f0(e.minutes)} min", style = MaterialTheme.typography.bodySmall, color = Muted)
                    androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Tag(e.source, if (e.externalId != null) OneUi.Blue else OneUi.Purple)
                        r.check?.let { Tag(it.verdict.label, if (it.verdict.name == "PLAUSIBLE") OneUi.Green else OneUi.Orange) }
                        if (e.verifiedBy != null) Tag("Verified", OneUi.Green)
                        if (!r.counted) Tag("in steps", Muted)
                        groups[e.id]?.size?.let { n -> Tag("+$n merged", Muted) }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${f0(r.netKcal)} kcal", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = if (r.counted) MaterialTheme.colorScheme.onSurface else Muted)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Muted)
                }
            }
        }
        Text("Track a walk with GPS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(50)).clickable { nav.push(Route.Track) }.padding(horizontal = 4.dp, vertical = 6.dp))
    }
}

@Composable
private fun StepsSleepCard(vm: AppViewModel, de: uk.matty77o.leanline.data.DayEntity?, day: Long) {
    var edit by remember { mutableStateOf(false) }
    AppCard(padding = 18.dp, onClick = { edit = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.AutoMirrored.Rounded.DirectionsWalk, OneUi.Orange, 46.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(de?.steps?.let { "${f0(it.toDouble())} steps" } ?: "Steps not recorded", style = MaterialTheme.typography.titleMedium)
                Text(listOfNotNull(de?.distanceKm?.let { "${f1(it)} km" }, de?.stepsSource).joinToString(" · ").ifBlank { "Tap to enter" },
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Bedtime, OneUi.Purple, 46.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(de?.sleepHours?.let { "${uk.matty77o.leanline.engine.Hm.of(it)} sleep" } ?: "Sleep not recorded", style = MaterialTheme.typography.titleMedium)
                Text(de?.sleepSource ?: "Tap to enter", style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
    }
    if (edit) StepsSleepDialog(vm, de, day) { edit = false }
}

@Composable
fun StepsSleepDialog(vm: AppViewModel, de: uk.matty77o.leanline.data.DayEntity?, day: Long, onDismiss: () -> Unit) {
    var steps by remember { mutableStateOf(de?.steps?.toString() ?: "") }
    var sleepMin by remember { mutableStateOf(de?.sleepHours?.let { Math.round(it * 60).toInt() }) }
    val week by remember(day) { vm.daysFlow(day - 6, day) }.collectAsState(initial = emptyList())
    val byDay = week.associateBy { it.epochDay }
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onDismiss, title = { Text("Steps and sleep") },
        text = {
            StepsSleepBody(day, steps, { steps = it }, sleepMin, { sleepMin = it },
                (6 downTo 1).map { byDay[day - it]?.steps?.toDouble() }, (6 downTo 1).map { byDay[day - it]?.sleepHours })
        },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = {
            vm.updateDay(day) { it.copy(steps = steps.toIntOrNull(), stepsSource = if (steps.isNotBlank()) "Manual" else null,
                sleepHours = sleepMin?.let { m -> m / 60.0 }?.takeIf { h -> h in 0.0..24.0 }, sleepSource = if (sleepMin != null) "Manual" else null) }
            onDismiss()
        }) { Text("Save") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = {
            vm.updateDay(day) { it.copy(stepsSource = null, sleepSource = null) }; vm.syncAll(true); onDismiss()
        }) { Text("Use Health Connect") } })
}

/** The inside of the Steps and sleep pop-up: two dials, each with the last week as little bars (this day last). */
@Composable
fun StepsSleepBody(day: Long, steps: String, onSteps: (String) -> Unit, sleepMin: Int?, onSleep: (Int?) -> Unit,
                   stepsBefore: List<Double?>, sleepBefore: List<Double?>) {
    val letters = uk.matty77o.leanline.ui.dayLetters(day)
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        uk.matty77o.leanline.ui.NumberDial("Steps", steps, { onSteps(it) }, "steps", OneUi.Orange, step = 500.0, max = 100_000.0, start = 0.0,
            hint = steps.toIntOrNull()?.let { "${it * 100 / 10_000}% of 10,000" })
        uk.matty77o.leanline.ui.MiniBars(stepsBefore + steps.toDoubleOrNull(), letters, OneUi.Orange, goal = 10_000.0,
            caption = "Last 7 days · dashed line is 10,000", modifier = Modifier.padding(horizontal = 6.dp))
        Spacer(Modifier.height(4.dp))
        uk.matty77o.leanline.ui.DurationDial("Sleep", sleepMin, onSleep, OneUi.Purple,
            hint = sleepMin?.let { m -> when { m < 7 * 60 -> "under 7 h"; m <= 9 * 60 -> "in the healthy range"; else -> "a long one" } })
        uk.matty77o.leanline.ui.MiniBars(sleepBefore + sleepMin?.let { it / 60.0 }, letters, OneUi.Purple, goal = 7.0,
            caption = "Last 7 nights · dashed line is 7 hours", modifier = Modifier.padding(horizontal = 6.dp))
        Note("Your own entry takes priority over Health Connect for this day.")
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun WaterCard(vm: AppViewModel, manual: Int, hc: Int, day: Long, target: Int) {
    val haptic = LocalHapticFeedback.current
    val total = manual + hc
    val glasses = (target / 250).coerceIn(4, 16)
    val full = (total / 250).coerceAtMost(glasses)
    AppCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.WaterDrop, OneUi.Teal, 46.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Water", style = MaterialTheme.typography.titleLarge)
                Text("${waterLabel(total)} of ${waterLabel(target)}" + if (hc > 0) " · ${f0(hc.toDouble())} ml from Health Connect" else "",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
        Spacer(Modifier.height(16.dp))
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (0 until glasses).forEach { i ->
                val filled = i < full
                Box(Modifier.size(34.dp, 44.dp).clip(RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp, topStart = 4.dp, topEnd = 4.dp))
                    .background(if (filled) OneUi.Teal else OneUi.Teal.copy(alpha = 0.12f))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val target = if (filled && i == full - 1) i * 250 else (i + 1) * 250
                        vm.updateDay(day) { it.copy(waterMl = (target - it.hcWaterMl).coerceAtLeast(0)) }
                    }, contentAlignment = Alignment.Center) {
                    if (!filled && i == full) Icon(Icons.Rounded.Add, null, tint = OneUi.Teal, modifier = Modifier.size(18.dp))
                }
            }
        }
        Note("Each glass is 250 ml. Tap the last full glass to undo.")
    }
}


/** Planning and shopping: four shortcuts, and More for everything else (so the Diary stays calm). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FoodTools() {
    val nav = LocalNav.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var more by remember { mutableStateOf(false) }
    val main = listOf(Triple("🗓️", "Planner", Route.WeekPlan), Triple("🛒", "Shopping", Route.Shopping), Triple("🍽️", "Eating out", Route.Restaurant))
    val all = listOf(
        Triple("🍕", "Meal & exercise", Route.TreatScheduler), Triple("🌍", "Recipe ideas", Route.WorldRecipes), Triple("📊", "Food insights", Route.FoodInsights),
        Triple("✅", "Habits", Route.Habits), Triple("📅", "Meal plan", Route.MealPlan), Triple("🥡", "Takeaway night", Route.Takeaway),
        Triple("🔗", "Recipe from a link", Route.RecipeLink), Triple("⚖️", "Compare products", Route.ProductCompare),
        Triple("🔎", "UK foods", Route.CofidFoods(uk.matty77o.leanline.ui.mealForNow(), Dates.today())), Triple("🎮", "Snack games", Route.Cravings))
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable fun tile(emoji: String, label: String, mod: Modifier, onClick: () -> Unit) =
            Column(mod.height(84.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface).bouncyClick(onClick).padding(horizontal = 6.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(emoji, fontSize = 24.sp)
                uk.matty77o.leanline.ui.FitLine(label, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, minScale = 0.7f)
            }
        main.forEach { (e, l, r) -> tile(e, l, Modifier.weight(1f)) { nav.push(r) } }
        tile("✨", "More", Modifier.weight(1f)) { more = true }
    }
    if (more) androidx.compose.material3.ModalBottomSheet(onDismissRequest = { more = false }, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("Food tools", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 12.dp))
            (listOf(Triple("📷", "Snap a meal", Route.Connections as Route?), Triple("🧾", "Takeaway order", null as Route?), Triple("🟢", "LemyPoints", Route.LemyPoints as Route?)) + all).chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (e, l, r) ->
                        // Every tile the same size, whether its name takes one line or two.
                        Column(Modifier.weight(1f).height(104.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                            .bouncyClick { more = false
                                when {
                                    l == "Snap a meal" -> if (uk.matty77o.leanline.net.FoodPhoto.configured(ctx)) PhotoMealActivity.start(ctx, false) else nav.push(Route.Connections)
                                    r == null -> PhotoMealActivity.takeaway(ctx)
                                    else -> nav.push(r)
                                } }.padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(e, fontSize = 26.sp)
                            Box(Modifier.height(36.dp).padding(top = 4.dp), contentAlignment = Alignment.Center) {
                                Text(l, style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2, lineHeight = 15.sp)
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}


/** Planned food for this day (future, or still to eat today), with ticks, plus copying a day or a meal. */
@Composable
private fun PlanAndCopy(vm: AppViewModel, m: DashboardModel, day: Long, hasLogs: Boolean) {
    val today = Dates.today()
    val planned by vm.planned(day).collectAsState(initial = emptyList())
    var copying by remember { mutableStateOf(false) }
    if (day > today || planned.isNotEmpty()) AppCard(padding = 18.dp) {
        val total = planned.sumOf { it.kcal }
        CardTitle(if (day > today) "Plan for ${Dates.friendly(day).lowercase()}" else "Still planned for today")
        if (planned.isEmpty()) Text("Add food with the meal buttons below and it goes into the plan. Nothing counts until you tick it off.", color = Muted,
            style = MaterialTheme.typography.bodyMedium)
        else {
            Text("${f0(total)} of ${f0(m.baseKcal)} kcal planned" + if (total > m.baseKcal) " · ${f0(total - m.baseKcal)} over" else " · ${f0(m.baseKcal - total)} to spare",
                color = if (total > m.baseKcal) OneUi.Orange else Muted, style = MaterialTheme.typography.bodyMedium)
            Meal.entries.forEach { meal ->
                val items = planned.filter { it.meal == meal.name }
                if (items.isNotEmpty()) {
                    Text(meal.label, style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 10.dp))
                    items.forEach { p -> androidx.compose.runtime.key(p.id) {
                        uk.matty77o.leanline.ui.SwipeRow(onRemove = { vm.deletePlannedWithUndo(p) }) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.bodyLarge)
                                Text("${f0(p.grams)} ${unitOf(p.isLiquid)} · ${f0(p.kcal)} kcal", style = MaterialTheme.typography.bodySmall, color = Muted)
                            }
                            if (day <= today) uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.eatPlanned(p) }) { Text("Eaten ✓") }
                        }
                        }
                    }
                    }
                }
            }
        }
    }
    if (hasLogs) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.End) {
        uk.matty77o.leanline.ui.SoftPillButton(onClick = { copying = true }) { Text("Copy this day or a meal…") }
    }
    if (copying) {
        var meal by remember { mutableStateOf<Meal?>(null) }
        val targets = listOf(today + 1 to "Tomorrow", today to "Today", today + 2 to Dates.friendly(today + 2), today + 3 to Dates.friendly(today + 3))
            .filter { it.first != day }
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { copying = false }, title = { Text("Copy from ${Dates.friendly(day).lowercase()}") },
            text = {
                Column {
                    Text("What", style = MaterialTheme.typography.labelLarge, color = Muted)
                    uk.matty77o.leanline.ui.PillRow(listOf("Whole day") + Meal.entries.map { it.label }, meal?.let { Meal.entries.indexOf(it) + 1 } ?: 0) {
                        meal = if (it == 0) null else Meal.entries[it - 1] }
                    Text("To", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 12.dp))
                    targets.forEach { (d, label) ->
                        uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.copyFood(day, d, meal); copying = false }) {
                            Text(label + if (d > today) " (as a plan)" else "")
                        }
                    }
                }
            },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { copying = false }) { Text("Cancel") } })
    }
}

/** "ml" for drinks, "g" for everything else. */
internal fun unitOf(liquid: Boolean) = if (liquid) "ml" else "g"

/** A day that looks unfinished next to your normal days (learned on the phone). Never changes anything itself. */
@Composable
private fun MissedNote(vm: AppViewModel, day: Long, count: Int) {
    var m by remember(day, count) { mutableStateOf<uk.matty77o.leanline.engine.Learned.Missed?>(null) }
    androidx.compose.runtime.LaunchedEffect(day, count) { m = runCatching { vm.missedFor(day) }.getOrNull() }
    val x = m ?: return
    if (x.missingMeals.isEmpty() && day == Dates.today()) return
    uk.matty77o.leanline.ui.AppCard {
        Text("📝 " + (if (x.missingMeals.isNotEmpty()) "No ${x.missingMeals.joinToString(" or ") { it.lowercase() }} logged yet" else "This day looks unfinished"),
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text("You usually log it, and your days are usually around ${f0(x.usualKcal)} kcal. If you missed something, add it. " +
            "Unfinished days are left out when Lemy learns your real calorie burn.", style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}
