package uk.matty77o.leanline.ui.screens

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

@Composable
fun DiaryScreen(vm: AppViewModel, m: DashboardModel) {
    val day by vm.selectedDay.collectAsState()
    val logs by vm.dayLogs.collectAsState()
    val ex by vm.dayExercises.collectAsState()
    val de by vm.dayEntity.collectAsState()
    val glucose by vm.glucose.collectAsState()
    val total = Nutrients.sum(logs.map { it.nutrients() })
    val isToday = day == Dates.today()

    TabPage("Diary", "${f0(total.kcal)} kcal eaten" + if (isToday) " · ${f0(m.targets.kcal - total.kcal)} left" else "") {
        item { WeekStrip(day) { vm.selectedDay.value = it } }
        Meal.entries.forEach { meal ->
            item(key = meal.name) { MealCard(vm, meal, day, logs.filter { it.meal == meal.name }, glucose, if (isToday) m.meals.first { it.meal == meal }.adjusted.kcal else null) }
        }
        item { ExerciseCard(vm, m, day, ex) }
        item { StepsSleepCard(vm, de, day) }
        item { WaterCard(vm, de?.waterMl ?: 0, de?.hcWaterMl ?: 0, day) }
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
private fun MealCard(vm: AppViewModel, meal: Meal, day: Long, items: List<FoodLogEntity>, glucose: List<uk.matty77o.leanline.data.GlucoseEntity>, suggested: Double?) {
    val nav = LocalNav.current
    AppCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(meal.emoji, meal.tint, 46.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(meal.label, style = MaterialTheme.typography.titleLarge)
                Text(
                    if (items.isEmpty()) suggested?.let { "Suggested ${f0(it)} kcal" } ?: "Nothing logged"
                    else "${f0(items.sumOf { it.kcal })} kcal · P ${f0(items.sumOf { it.protein })} · F ${f0(items.sumOf { it.fat })} · C ${f0(items.sumOf { it.carbs })}",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable { nav.push(Route.AddFood(meal, day)) },
                contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Add to ${meal.label}", tint = Color.White) }
        }
        if (items.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            items.forEach { LogRow(it) { vm.deleteLog(it) } }
            if (glucose.isNotEmpty()) {
                val first = items.minOf { it.minuteOfDay }
                val t0 = LocalDate.ofEpochDay(day).atStartOfDay(Dates.zone).toInstant().toEpochMilli() + first * 60_000L
                val before = Glucose.near(glucose, t0); val after = Glucose.near(glucose, t0 + 2 * 3_600_000L)
                if (before != null || after != null) Text(
                    "Glucose ${before?.let { f1(it.mmol) } ?: "-"} → ${after?.let { f1(it.mmol) } ?: "-"} mmol/L (2 h after)",
                    style = MaterialTheme.typography.labelLarge, color = OneUi.Red, modifier = Modifier.padding(top = 10.dp))
            }
        } else if (day <= Dates.today()) {
            Text("Copy from yesterday", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(50)).clickable { vm.copyMeal(day - 1, meal, day) }.padding(horizontal = 4.dp, vertical = 6.dp))
        }
    }
}

@Composable
private fun LogRow(l: FoodLogEntity, onDelete: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(l.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${f0(l.grams)} g · ${Dates.time(l.minuteOfDay)}", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Text("${f0(l.kcal)} kcal", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
        if (confirm) TextButton(onClick = onDelete) { Text("Delete", color = OneUi.Red) }
        else IconButton(onClick = { confirm = true }) { Icon(Icons.Rounded.DeleteOutline, "Delete", tint = Muted) }
    }
}

@Composable
private fun ExerciseCard(vm: AppViewModel, m: DashboardModel, day: Long, ex: List<ExerciseEntity>) {
    val nav = LocalNav.current
    AppCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.FitnessCenter, OneUi.Orange, 46.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Exercise", style = MaterialTheme.typography.titleLarge)
                val body = m.metabolic.body(m.trendKg)
                val net = ex.map { Exercise.evaluate(body, it.toInput()) }.filter { it.counted }.sumOf { it.netKcal }
                Text(if (ex.isEmpty()) "Workouts from Samsung Health appear here" else "${f0(net)} kcal above resting", style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable { nav.push(Route.AddExercise(day)) },
                contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Add exercise", tint = Color.White) }
        }
        ex.forEach { e ->
            val r = Exercise.evaluate(m.metabolic.body(m.trendKg), e.toInput())
            var confirm by remember(e.id) { mutableStateOf(false) }
            HorizontalDivider(Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(runCatching { ExerciseType.valueOf(e.type).label }.getOrDefault(e.type) + " · ${f0(e.minutes)} min", style = MaterialTheme.typography.bodyLarge)
                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Tag(e.source, if (e.externalId != null) OneUi.Blue else OneUi.Purple)
                        r.check?.let { Tag(it.verdict.label, if (it.verdict.name == "PLAUSIBLE") OneUi.Green else OneUi.Orange) }
                        if (!r.counted) Tag("in steps", OneUi.Orange)
                    }
                }
                Text("${f0(r.netKcal)} kcal", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                if (confirm) TextButton(onClick = { vm.deleteExercise(e) }) { Text("Delete", color = OneUi.Red) }
                else IconButton(onClick = { confirm = true }) { Icon(Icons.Rounded.DeleteOutline, "Delete", tint = Muted) }
            }
        }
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

@Composable
private fun WaterCard(vm: AppViewModel, manual: Int, hc: Int, day: Long) {
    val haptic = LocalHapticFeedback.current
    val total = manual + hc
    val glasses = 8
    val full = (total / 250).coerceAtMost(glasses)
    AppCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.WaterDrop, OneUi.Teal, 46.dp); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Water", style = MaterialTheme.typography.titleLarge)
                Text("${f1(total / 1000.0)} of 2.0 L" + if (hc > 0) " · ${f0(hc.toDouble())} ml from Health Connect" else "",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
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
