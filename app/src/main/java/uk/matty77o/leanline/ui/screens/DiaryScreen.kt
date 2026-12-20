package uk.matty77o.leanline.ui.screens


import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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

private fun waterLabel(ml: Int): String = if (ml < 1000) "$ml ml" else String.format(java.util.Locale.UK, "%.2f L", ml / 1000.0)

@Composable
fun DiaryScreen(vm: AppViewModel, m: DashboardModel) {
    val day by vm.selectedDay.collectAsState()
    val logs by vm.dayLogs.collectAsState()
    val ex by vm.dayExercises.collectAsState()
    val de by vm.dayEntity.collectAsState()
    val glucose by vm.glucose.collectAsState()
    val total = Nutrients.sum(logs.map { it.nutrients() })
    val isToday = day == Dates.today()
    var timeline by remember { mutableStateOf(false) }

    TabPage("Diary", "${f0(total.kcal)} kcal eaten" + if (isToday) " · ${f0(m.targets.kcal - total.kcal)} left" else "") {
        item { WeekStrip(day) { vm.selectedDay.value = it } }
        item { FoodTools() }
        item { DiaryNutritionSummary(total, m) }
        item {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                uk.matty77o.leanline.ui.PillRow(listOf("Diary", "Timeline"), if (timeline) 1 else 0) { timeline = it == 1 }
            }
        }
        if (timeline) item { TimelineView(vm, m, day) }
        else {
            Meal.entries.forEach { meal ->
                item(key = meal.name) { MealCard(vm, meal, day, logs.filter { it.meal == meal.name }, glucose, if (isToday) m.meals.first { it.meal == meal }.adjusted.kcal else null, m.targets) }
            }
            item { ExerciseCard(vm, m, day, ex) }
            item { StepsSleepCard(vm, de, day) }
            item { DrinksCard(vm, day) }
            item { ToiletCard(vm, day) }
        }
    }
}


@Composable
private fun DiaryNutritionSummary(total: Nutrients, m: DashboardModel) {
    val caloriesLeft = m.targets.kcal - total.kcal
    AppCard(padding = 18.dp) {
        Text("TODAY'S NUTRITION", style = MaterialTheme.typography.labelMedium, color = Muted, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Calories", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("${f0(total.kcal)} kcal", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("${if (caloriesLeft >= 0) f0(caloriesLeft) + " kcal left" else f0(-caloriesLeft) + " kcal over"}",
                    style = MaterialTheme.typography.bodySmall, color = if (caloriesLeft >= 0) OneUi.Green else OneUi.Orange)
            }
            Column(Modifier.weight(1f)) {
                Text("Carbohydrates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("${f1(total.carbs)} g", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = OneUi.Blue)
                Text("of ${f1(m.targets.carbs)} g target", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Protein", style = MaterialTheme.typography.labelLarge, color = Muted)
                Text("${f1(total.protein)} g", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Target ${f1(m.targets.protein)} g", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
            Column(Modifier.weight(1f)) {
                Text("Fat", style = MaterialTheme.typography.labelLarge, color = Muted)
                Text("${f1(total.fat)} g", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Target ${f1(m.targets.fat)} g", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
            Column(Modifier.weight(1f)) {
                Text("Fibre", style = MaterialTheme.typography.labelLarge, color = Muted)
                Text("${f1(total.fibre)} g", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Target ${f1(m.targets.fibre)} g", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
        }
        Text("Today's calorie target includes any allowance left over (or overspent) earlier this week, spread over the days left. It resets every Monday.", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun WeekStrip(selected: Long, onSelect: (Long) -> Unit) {
    val sel = LocalDate.ofEpochDay(selected)
    val monday = sel.with(DayOfWeek.MONDAY)
    val today = Dates.today()
    AppCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onSelect(selected - 7) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous week") }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                (0..6).forEach { i ->
                    val d = monday.plusDays(i.toLong()); val e = d.toEpochDay()
                    val isSel = e == selected; val future = e > today
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).then(if (!future) Modifier.clickable { onSelect(e) } else Modifier).padding(vertical = 4.dp, horizontal = 2.dp)) {
                        Text(d.dayOfWeek.name.take(1), style = MaterialTheme.typography.labelMedium, color = Muted)
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.size(36.dp).clip(CircleShape).background(when {
                            isSel -> MaterialTheme.colorScheme.primary
                            e == today -> MaterialTheme.colorScheme.secondaryContainer
                            else -> Color.Transparent
                        }), contentAlignment = Alignment.Center) {
                            Text(d.dayOfMonth.toString(), style = MaterialTheme.typography.labelLarge,
                                color = when { isSel -> MaterialTheme.colorScheme.onPrimary; future -> Muted.copy(alpha = 0.4f); else -> MaterialTheme.colorScheme.onSurface })
                        }
                    }
                }
            }
            IconButton(onClick = { onSelect((selected + 7).coerceAtMost(today)) }, enabled = selected < today) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next week") }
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
            Column(Modifier.weight(1f)) {
                Text(meal.label, style = MaterialTheme.typography.titleLarge)
                Text(
                    if (items.isEmpty()) suggested?.let { "Suggested ${f0(it)} kcal" } ?: "Nothing logged"
                    else "${f0(items.sumOf { it.kcal })} kcal · Carbs ${f1(items.sumOf { it.carbs })} g · Protein ${f1(items.sumOf { it.protein })} g · Fat ${f1(items.sumOf { it.fat })} g",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable { nav.push(Route.AddFood(meal, day)) },
                contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Add to ${meal.label}", tint = Color.White) }
        }
        if (items.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            items.forEach { LogRow(vm, it, targets) { vm.deleteLog(it) } }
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
                                before != null && after != null -> "CGM ${f1(before.mmol)} → ${f1(after.mmol)} mmol/L · around 15 min after"
                                after != null -> "CGM ${f1(after.mmol)} mmol/L · around 15 min after"
                                before != null && followUpPending -> "CGM ${f1(before.mmol)} mmol/L before · follow-up pending"
                                before != null -> "CGM ${f1(before.mmol)} mmol/L before · no matching follow-up reading"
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
                    if (after != null) "Glucose ${before?.let { f1(it.mmol) } ?: "?"} → ${f1(after.mmol)} mmol/L two hours later"
                    else "Glucose ${f1(before!!.mmol)} mmol/L at the meal · 2-hour reading not available yet",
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
                                Text("${f0(u.grams)} g · ${f0(u.kcal)} kcal", style = MaterialTheme.typography.labelSmall, color = Muted)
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

@Composable
private fun LogRow(vm: AppViewModel, l: FoodLogEntity, targets: Targets, onDelete: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { details = true }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(l.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text((if (l.name.endsWith("(takeaway)")) "${f0(l.grams)} portion · calories only" else "${f0(l.grams)} g") + " · ${Dates.time(l.minuteOfDay)}", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Text("${f0(l.kcal)} kcal", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
        if (confirm) TextButton(onClick = onDelete) { Text("Delete", color = OneUi.Red) }
        else IconButton(onClick = { confirm = true }) { Icon(Icons.Rounded.DeleteOutline, "Delete", tint = Muted) }
    }
    if (details) FoodNutritionDialog(vm, l, targets, { details = false }, onDelete)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FoodNutritionDialog(vm: AppViewModel, l: FoodLogEntity, targets: Targets, onDismiss: () -> Unit, onDelete: () -> Unit) {
    var edit by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(l.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${f0(l.grams)} g · ${Dates.time(l.minuteOfDay)}", style = MaterialTheme.typography.bodySmall, color = Muted)
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    FoodNutrientRing("Calories", f0(l.kcal), "kcal", l.kcal, targets.kcal, OneUi.Orange)
                    FoodNutrientRing("Carbohydrates", f1(l.carbs), "g", l.carbs, targets.carbs, OneUi.Blue)
                    FoodNutrientRing("Protein", f1(l.protein), "g", l.protein, targets.protein, OneUi.Green)
                    FoodNutrientRing("Fat", f1(l.fat), "g", l.fat, targets.fat, OneUi.Purple)
                    FoodNutrientRing("Fibre", f1(l.fibre), "g", l.fibre, targets.fibre, OneUi.Teal)
                    FoodNutrientRing("Sugars", f1(l.sugars), "g", l.sugars, targets.sugars, OneUi.Red)
                    FoodNutrientRing("Sat. fat", f1(l.satFat), "g", l.satFat, targets.satFat, OneUi.Orange)
                    FoodNutrientRing("Salt", f1(l.salt), "g", l.salt, 6.0, Muted)
                }
                Text("Rings show this food's share of your daily targets.", style = MaterialTheme.typography.labelSmall, color = Muted)
                if (edit) EditLogDialog(vm, l) { edit = false; onDismiss() }
            }
        },
        confirmButton = { TextButton(onClick = { edit = true }) { Text("Edit entry") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Delete", color = OneUi.Red) }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@Composable
private fun FoodNutrientRing(label: String, amount: String, unit: String, value: Double, target: Double, colour: Color) {
    val fraction = if (target > 0.0) (value / target).coerceIn(0.0, 1.0).toFloat() else 0f
    Column(
        modifier = Modifier.width(104.dp).padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().size(76.dp)) {
                drawArc(
                    color = colour.copy(alpha = 0.16f), startAngle = -90f, sweepAngle = 360f,
                    useCenter = false, style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = colour, startAngle = -90f, sweepAngle = 360f * fraction,
                    useCenter = false, style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(unit, style = MaterialTheme.typography.labelSmall, color = Muted)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 2)
        Text("${(fraction * 100).toInt()}% of target", style = MaterialTheme.typography.labelSmall, color = Muted)
    }
}

@Composable
fun EditLogDialog(vm: AppViewModel, l: FoodLogEntity, onDismiss: () -> Unit) {
    var grams by remember { mutableStateOf(f0(l.grams).replace(",", "")) }
    var minute by remember { mutableStateOf(l.minuteOfDay) }
    var meal by remember { mutableStateOf(runCatching { Meal.valueOf(l.meal) }.getOrDefault(Meal.SNACKS)) }
    val g = grams.toDoubleUk()
    AlertDialog(onDismissRequest = onDismiss, title = { Text(l.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                NumField("Amount", grams, { grams = it }, suffix = "g", error = g == null || g <= 0)
                g?.takeIf { it > 0 && l.grams > 0 }?.let { Note("${f0(l.kcal * it / l.grams)} kcal") }
                Spacer(Modifier.height(10.dp))
                uk.matty77o.leanline.ui.TimeChip(minute, "Eaten at") { minute = it }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { Meal.entries.forEach { m -> uk.matty77o.leanline.ui.Pill(m.label.take(5), m == meal, Modifier.weight(1f)) { meal = m } } }
            }
        },
        confirmButton = { TextButton(onClick = { vm.editLog(l, g!!, minute, meal); onDismiss() }, enabled = g != null && g > 0) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ExerciseCard(vm: AppViewModel, m: DashboardModel, day: Long, ex: List<ExerciseEntity>) {
    val nav = LocalNav.current
    val body = m.metabolic.body(m.trendKg)
    val results = ex.map { it to Exercise.evaluate(body, it.toInput()) }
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
                    inSteps > 0 -> "${f0(added)} kcal added · walks counted in steps"
                    else -> "${f0(added)} kcal above resting"
                }, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable { nav.push(Route.AddExercise(day)) },
                contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Add exercise", tint = Color.White) }
        }
        results.forEach { (e, r) ->
            HorizontalDivider(Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { nav.push(Route.ExerciseDetail(e.id)) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(runCatching { ExerciseType.valueOf(e.type).label }.getOrDefault(e.type) + " · ${f0(e.minutes)} min · ${Dates.time(e.minuteOfDay)}",
                        style = MaterialTheme.typography.bodyLarge)
                    androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Tag(e.source, if (e.externalId != null) OneUi.Blue else OneUi.Purple)
                        r.check?.let { Tag(it.verdict.label, if (it.verdict.name == "PLAUSIBLE") OneUi.Green else OneUi.Orange) }
                        if (e.verifiedBy != null) Tag("Verified", OneUi.Green)
                        if (!r.counted) Tag("in steps", Muted)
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
                Text(de?.sleepHours?.let { "${f1(it)} h sleep" } ?: "Sleep not recorded", style = MaterialTheme.typography.titleMedium)
                Text(de?.sleepSource ?: "Tap to enter", style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
    }
    if (edit) StepsSleepDialog(vm, de, day) { edit = false }
}

@Composable
fun StepsSleepDialog(vm: AppViewModel, de: uk.matty77o.leanline.data.DayEntity?, day: Long, onDismiss: () -> Unit) {
    var steps by remember { mutableStateOf(de?.steps?.toString() ?: "") }
    var sleep by remember { mutableStateOf(de?.sleepHours?.let { f1(it) } ?: "") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Steps and sleep") },
        text = {
            Column {
                NumField("Steps", steps, { steps = it.filter(Char::isDigit) }, decimal = false)
                NumField("Sleep", sleep, { sleep = it }, suffix = "hours")
                Note("Your own entry takes priority over Health Connect for this day.")
            }
        },
        confirmButton = { TextButton(onClick = {
            vm.updateDay(day) { it.copy(steps = steps.toIntOrNull(), stepsSource = if (steps.isNotBlank()) "Manual" else null,
                sleepHours = sleep.toDoubleUk()?.takeIf { h -> h in 0.0..24.0 }, sleepSource = if (sleep.isNotBlank()) "Manual" else null) }
            onDismiss()
        }) { Text("Save") } },
        dismissButton = { TextButton(onClick = {
            vm.updateDay(day) { it.copy(stepsSource = null, sleepSource = null) }; vm.syncAll(true); onDismiss()
        }) { Text("Use Health Connect") } })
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


/** Everything for planning and shopping, in one place: a row of One UI pill shortcuts. */
@Composable
private fun FoodTools() {
    val nav = LocalNav.current
    val tools = listOf(
        Triple("📅", "Meal plan", Route.MealPlan), Triple("🛒", "Shopping list", Route.Shopping), Triple("🥡", "Takeaway night", Route.Takeaway),
        Triple("🔗", "Recipe from a link", Route.RecipeLink), Triple("⚖️", "Compare products", Route.ProductCompare),
        Triple("🔎", "UK foods", Route.CofidFoods(uk.matty77o.leanline.ui.mealForNow(), Dates.today())))
    Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tools.forEach { (emoji, label, route) ->
            Row(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface)
                .border(1.dp, uk.matty77o.leanline.ui.glassEdge(), RoundedCornerShape(50)).clickable { nav.push(route) }
                .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(emoji, fontSize = 16.sp); Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
