package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.engine.ClaimVerdict
import uk.matty77o.leanline.engine.DayInput
import uk.matty77o.leanline.engine.Energy
import uk.matty77o.leanline.engine.Exercise
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.engine.Expenditure
import uk.matty77o.leanline.engine.Intensity
import uk.matty77o.leanline.engine.Nutrients
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OCard
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Pill
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.ScreenHeader
import uk.matty77o.leanline.ui.Tag
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.f2
import uk.matty77o.leanline.ui.toDoubleUk
import uk.matty77o.leanline.ui.toInput

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivityScreen(vm: AppViewModel, m: DashboardModel) {
    val day by vm.selectedDay.collectAsState()
    val de by vm.dayEntity.collectAsState()
    val exercises by vm.dayExercises.collectAsState()
    val logs by vm.dayLogs.collectAsState()
    val body = m.metabolic.body(m.trendKg)

    var steps by remember(day, de?.steps) { mutableStateOf(de?.steps?.toString() ?: "") }
    var sleep by remember(day, de?.sleepHours) { mutableStateOf(de?.sleepHours?.toString() ?: "") }

    val eaten = Nutrients.sum(logs.map { it.nutrients() })
    val breakdown = Expenditure.day(DayInput(body, m.metabolic.activity, de?.steps, m.profile.typicalSteps, de?.sleepHours,
        exercises.map { it.toInput() }, eaten.protein, eaten.carbs, eaten.fat))

    LazyColumn {
        item { ScreenHeader("Activity", "${f0(breakdown.total)} kcal estimated for ${Dates.friendly(day).lowercase()}") }
        item { DaySwitcher(day) { vm.shiftDay(it) } }
        item {
            OCard {
                CardTitle("Steps and sleep")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NumField("Steps", steps, { steps = it.filter(Char::isDigit) }, Modifier.weight(1f), decimal = false)
                    NumField("Sleep", sleep, { sleep = it }, Modifier.weight(1f), suffix = "h")
                }
                Button(onClick = {
                    vm.updateDay(day) { it.copy(steps = steps.toIntOrNull(), sleepHours = sleep.toDoubleUk()?.takeIf { h -> h in 0.0..24.0 }) }
                }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Save") }
                de?.steps?.let {
                    KeyValue("Distance (from stride length)", "${f2(Energy.stepsToKm(it, body.sex, body.heightCm))} km")
                    KeyValue("Walking energy above resting", "${f2(Energy.walkingNetKcal(it, body))} kcal")
                }
                de?.sleepHours?.let {
                    KeyValue("Energy used asleep", "${f2(Energy.sleepKcal(body, it))} kcal", "≈ ${f2(Energy.resting(body) / 24)} kcal/h. Part of resting metabolism, not extra")
                }
                Text("Health Connect sync (Samsung Health steps, sleep and workouts) comes in the next update. Until then, enter them here.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item { AddExerciseCard(vm, day, m) }
        items(exercises, key = { it.id }) { e -> ExerciseRow(e, m) { vm.deleteExercise(e) } }
        item {
            OCard {
                CardTitle("Energy breakdown")
                breakdown.components.forEach { c ->
                    KeyValue(c.label + if (!c.addsToTotal) " (not added)" else "", "${f2(c.kcal)} kcal", "${c.basis.label} · ${c.note}")
                }
                KeyValue("Total", "${f2(breakdown.total)} kcal")
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddExerciseCard(vm: AppViewModel, day: Long, m: DashboardModel) {
    var type by remember { mutableStateOf(ExerciseType.HOME_WORKOUT) }
    var intensity by remember { mutableStateOf(Intensity.MODERATE) }
    var minutes by remember { mutableStateOf("") }
    var dist by remember { mutableStateOf("") }
    var hr by remember { mutableStateOf("") }
    var claimed by remember { mutableStateOf("") }
    var useClaimed by remember { mutableStateOf(false) }
    var inSteps by remember(type) { mutableStateOf(type.stepBased) }
    val mins = minutes.toDoubleUk()
    OCard {
        CardTitle("Log exercise")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ExerciseType.entries.forEach { t -> Pill(t.label, t == type) { type = t } }
        }
        Spacer(Modifier.height(10.dp))
        PillRow(Intensity.entries.map { it.label }, intensity.ordinal) { intensity = Intensity.entries[it] }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("Duration", minutes, { minutes = it }, Modifier.weight(1f), suffix = "min")
            NumField("Distance", dist, { dist = it }, Modifier.weight(1f), suffix = "km")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("Avg heart rate", hr, { hr = it }, Modifier.weight(1f), suffix = "bpm", decimal = false)
            NumField("App says", claimed, { claimed = it }, Modifier.weight(1f), suffix = "kcal")
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Text("Already counted by my step count", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Switch(inSteps, { inSteps = it })
        }
        if (claimed.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Use the app's figure instead of Leanline's estimate", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Switch(useClaimed, { useClaimed = it })
        }
        if (mins != null && mins > 0) {
            val entity = ExerciseEntity(epochDay = day, minuteOfDay = Dates.nowMinute(), type = type.name, intensity = intensity.name, minutes = mins,
                distanceKm = dist.toDoubleUk(), avgHr = hr.toDoubleUk(), claimedKcal = claimed.toDoubleUk(), useClaimed = useClaimed,
                countedInSteps = inSteps, source = if (claimed.isNotBlank()) "Manual + app figure" else "Manual")
            val r = Exercise.evaluate(m.metabolic.body(m.trendKg), entity.toInput())
            Spacer(Modifier.height(6.dp))
            KeyValue("Estimated burn (gross)", "${f2(r.grossKcal)} kcal", r.method)
            KeyValue("Above resting (net)", "${f2(r.netKcal)} kcal", if (r.counted) "This is what gets added" else "Not added: your steps already include it")
            r.check?.let { c -> ClaimLine(c.verdict, c.expectedLow, c.expectedHigh) }
            FilledTonalButton(onClick = { vm.addExercise(entity); minutes = ""; dist = ""; hr = ""; claimed = ""; useClaimed = false },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Save session") }
        }
    }
}

@Composable
private fun ClaimLine(v: ClaimVerdict, low: Double, high: Double) {
    val color = if (v == ClaimVerdict.PLAUSIBLE) OneUi.Green else OneUi.Orange
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Tag(v.label, color)
        Text("  expected range ${f0(low)}-${f0(high)} kcal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ExerciseRow(e: ExerciseEntity, m: DashboardModel, onDelete: () -> Unit) {
    val r = Exercise.evaluate(m.metabolic.body(m.trendKg), e.toInput())
    OCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(runCatching { ExerciseType.valueOf(e.type).label }.getOrDefault(e.type) + " · ${f0(e.minutes)} min", style = MaterialTheme.typography.titleMedium)
                Text("${Dates.time(e.minuteOfDay)} · ${e.source}" + (e.distanceKm?.let { " · ${f1(it)} km" } ?: ""), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        KeyValue("Net energy", "${f2(r.netKcal)} kcal", r.method + if (!r.counted) " · not added (in steps)" else "")
        r.check?.let { ClaimLine(it.verdict, it.expectedLow, it.expectedHigh) }
    }
}
