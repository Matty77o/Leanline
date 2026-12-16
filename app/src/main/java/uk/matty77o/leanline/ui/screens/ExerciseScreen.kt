package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.engine.ClaimVerdict
import uk.matty77o.leanline.engine.Exercise
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.engine.Intensity
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Pill
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.Tag
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.toDoubleUk
import uk.matty77o.leanline.ui.toInput

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddExerciseScreen(vm: AppViewModel, m: DashboardModel, r: Route.AddExercise) {
    val nav = LocalNav.current
    var type by remember { mutableStateOf(ExerciseType.HOME_WORKOUT) }
    var intensity by remember { mutableStateOf(Intensity.MODERATE) }
    var minutes by remember { mutableStateOf("") }
    var dist by remember { mutableStateOf("") }
    var hr by remember { mutableStateOf("") }
    var claimed by remember { mutableStateOf("") }
    var useClaimed by remember { mutableStateOf(false) }
    var inSteps by remember(type) { mutableStateOf(type.stepBased) }
    val mins = minutes.toDoubleUk()
    val entity = mins?.takeIf { it > 0 }?.let {
        ExerciseEntity(epochDay = r.day, minuteOfDay = Dates.nowMinute(), type = type.name, intensity = intensity.name, minutes = it,
            distanceKm = dist.toDoubleUk(), avgHr = hr.toDoubleUk(), claimedKcal = claimed.toDoubleUk(), useClaimed = useClaimed,
            countedInSteps = inSteps, source = if (claimed.isNotBlank()) "Manual + app figure" else "Manual")
    }
    val result = entity?.let { Exercise.evaluate(m.metabolic.body(m.trendKg), it.toInput()) }

    SubPage("Add exercise", { nav.pop() }, Dates.friendly(r.day)) {
        item {
            AppCard {
                CardTitle("Activity")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExerciseType.entries.forEach { t -> Pill(t.label, t == type) { type = t } }
                }
                Spacer(Modifier.height(18.dp))
                Text("Intensity", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                PillRow(Intensity.entries.map { it.label }, intensity.ordinal) { intensity = Intensity.entries[it] }
            }
        }
        item {
            AppCard {
                CardTitle("Details")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField("Duration", minutes, { minutes = it }, Modifier.weight(1f), suffix = "min")
                    NumField("Distance", dist, { dist = it }, Modifier.weight(1f), suffix = "km")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField("Avg heart rate", hr, { hr = it }, Modifier.weight(1f), suffix = "bpm", decimal = false)
                    NumField("App says", claimed, { claimed = it }, Modifier.weight(1f), suffix = "kcal")
                }
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Already in my step count", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Switch(inSteps, { inSteps = it })
                }
                if (claimed.isNotBlank()) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Use the app's figure", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Switch(useClaimed, { useClaimed = it })
                }
                Note("Walks and runs are usually already counted by your steps, so they're not added twice.")
            }
        }
        if (result != null) item {
            AppCard {
                CardTitle("Estimate")
                KeyValue("Total burned during session", "${f0(result.grossKcal)} kcal", result.method)
                KeyValue("Above resting", "${f0(result.netKcal)} kcal", if (result.counted) "This is what's added to your day" else "Not added: your steps include it")
                result.check?.let { c ->
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tag(c.verdict.label, if (c.verdict == ClaimVerdict.PLAUSIBLE) OneUi.Green else OneUi.Orange)
                        Text("  expected ${f0(c.expectedLow)}-${f0(c.expectedHigh)} kcal", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item {
            Button(onClick = { vm.addExercise(entity!!); nav.pop() }, enabled = entity != null, shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(58.dp)) {
                Text("Save session", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
