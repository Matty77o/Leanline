package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import uk.matty77o.leanline.data.ProfileEntity
import uk.matty77o.leanline.engine.ActivityLevel
import uk.matty77o.leanline.engine.Sex
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OCard
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Pill
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.toDoubleUk

/** Setup and profile editing. Only asks for measurements; nothing is assumed. */
@Composable
fun ProfileScreen(existing: ProfileEntity?, onBack: (() -> Unit)? = null, onSave: (ProfileEntity, Boolean) -> Unit) {
    val first = existing == null
    var sex by remember { mutableStateOf(existing?.sex ?: "") }
    var birthYear by remember { mutableStateOf(existing?.birthYear?.toString() ?: "") }
    var height by remember { mutableStateOf(existing?.heightCm?.toString() ?: "") }
    var start by remember { mutableStateOf(existing?.startWeightKg?.toString() ?: "") }
    var target by remember { mutableStateOf(existing?.targetWeightKg?.toString() ?: "70") }
    var activity by remember { mutableStateOf(existing?.activity ?: "") }
    var steps by remember { mutableStateOf(existing?.typicalSteps?.toString() ?: "") }
    var rate by remember { mutableStateOf(existing?.goalKgPerWeek ?: 0.5) }
    var exWeekly by remember { mutableStateOf(existing?.weeklyExerciseKcal?.toInt()?.toString() ?: "0") }
    var insulin by remember { mutableStateOf(existing?.usesInsulin ?: false) }
    var oKcal by remember { mutableStateOf(existing?.overrideKcal?.toInt()?.toString() ?: "") }
    var oProtein by remember { mutableStateOf(existing?.overrideProtein?.toInt()?.toString() ?: "") }
    var shares by remember { mutableStateOf(existing?.mealShares?.split(',')?.map { (it.toDoubleOrNull() ?: 0.0) * 100 }?.map { it.toInt().toString() } ?: listOf("25", "35", "30", "10")) }
    var activeDays by remember { mutableStateOf(existing?.activeDaysOfWeek?.split(',')?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()) }
    var activeBonus by remember { mutableStateOf(existing?.activeDayBonusKcal?.toInt()?.toString() ?: "150") }

    val by = birthYear.toIntOrNull(); val h = height.toDoubleUk(); val w = start.toDoubleUk(); val t = target.toDoubleUk(); val st = steps.toIntOrNull()
    val shareNums = shares.map { it.toDoubleOrNull() ?: -1.0 }
    val sharesOk = shareNums.all { it >= 0 } && kotlin.math.abs(shareNums.sum() - 100.0) < 0.5
    val activeBonusValue = activeBonus.toDoubleOrNull() ?: 0.0
    val weeklyPlanOk = activeDays.size <= 6 && activeBonusValue in 0.0..500.0 && (activeDays.isEmpty() || activeBonus.isNotBlank())
    val valid = sex.isNotEmpty() && by != null && by in 1920..(Dates.today().let { java.time.LocalDate.ofEpochDay(it).year } - 16) &&
        h != null && h in 120.0..230.0 && w != null && w in 35.0..300.0 && t != null && t in 35.0..300.0 &&
        activity.isNotEmpty() && st != null && st in 0..60000 && sharesOk && weeklyPlanOk

    val body: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
        item {
            OCard {
                CardTitle("About you")
                Text("Sex (used by the validated energy equations)", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                PillRow(listOf("Male", "Female"), when (sex) { "MALE" -> 0; "FEMALE" -> 1; else -> -1 }) { sex = if (it == 0) Sex.MALE.name else Sex.FEMALE.name }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Year of birth", birthYear, { birthYear = it.filter(Char::isDigit) }, Modifier.weight(1f), decimal = false)
                    NumField("Height", height, { height = it }, Modifier.weight(1f), suffix = "cm")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField(if (first) "Weight today" else "Starting weight", start, { start = it }, Modifier.weight(1f), suffix = "kg")
                    NumField("Target", target, { target = it }, Modifier.weight(1f), suffix = "kg")
                }
            }
        }
        item {
            OCard {
                CardTitle("Your day")
                Text("Apart from walking, how active is your day?", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                ActivityLevel.entries.forEach { a ->
                    Pill(a.label, activity == a.name, Modifier.fillMaxWidth().padding(vertical = 3.dp)) { activity = a.name }
                }
                Spacer(Modifier.height(8.dp))
                NumField("Typical steps a day", steps, { steps = it.filter(Char::isDigit) }, decimal = false)
                NumField("Typical exercise per week (energy above resting)", exWeekly, { exWeekly = it.filter(Char::isDigit) }, suffix = "kcal", decimal = false)
                Text("If unsure, leave 0. Once you log sessions, Lemy uses your real average instead.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            OCard {
                CardTitle("Weekly active and rest days")
                Text("Choose your usual active days. Lemy shifts part of the weekly calorie allowance onto those days and reduces rest-day budgets by an equivalent amount, keeping the planned weekly total steady.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { index, label ->
                        Pill(label, index + 1 in activeDays, Modifier.weight(1f)) {
                            activeDays = activeDays.toMutableSet().also { selected ->
                                if (!selected.add(index + 1)) selected.remove(index + 1)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                NumField("Extra allowance on each active day", activeBonus,
                    { activeBonus = it.filter(Char::isDigit) }, suffix = "kcal", decimal = false)
                Text(
                    if (activeDays.isEmpty()) "Off · select the days you usually train or are more active."
                    else "Selected: ${activeDays.size} active day(s). Rest days are adjusted automatically. Choose up to six active days.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (existing?.overrideKcal != null) Text("Your manual calorie override takes priority, so weekly redistribution is paused until you clear it.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!weeklyPlanOk) Text("Choose no more than six active days and enter an allowance from 0 to 500 kcal.", color = OneUi.Red, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            OCard {
                CardTitle("Pace")
                PillRow(listOf("Gentle\n0.25 kg/wk", "Steady\n0.5 kg/wk", "Faster\n0.75 kg/wk"), listOf(0.25, 0.5, 0.75).indexOf(rate)) {
                    rate = listOf(0.25, 0.5, 0.75)[it]
                }
                Text("Lemy caps the deficit at 25% of your maintenance and won't set calories below a safe minimum.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("I use insulin", style = MaterialTheme.typography.bodyLarge)
                        Text("Shows safety reminders. Lemy never suggests doses.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(insulin, { insulin = it })
                }
            }
        }
        if (!first) item {
            OCard {
                CardTitle("Manual overrides (optional)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Calories", oKcal, { oKcal = it.filter(Char::isDigit) }, Modifier.weight(1f), suffix = "kcal", decimal = false)
                    NumField("Protein", oProtein, { oProtein = it.filter(Char::isDigit) }, Modifier.weight(1f), suffix = "g", decimal = false)
                }
                Text("Leave blank to use the recommended targets. When set, the dashboard shows the recommended value alongside.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Text("Meal split (%)", style = MaterialTheme.typography.titleMedium)
                val mealColours = listOf(OneUi.Amber, OneUi.Green, OneUi.Purple, OneUi.Pink)
                listOf("Breakfast", "Lunch", "Dinner", "Snacks").withIndex().chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        pair.forEach { (i, label) ->
                            uk.matty77o.leanline.ui.NumberTile(label, shares[i], { v -> shares = shares.toMutableList().also { it[i] = v.filter(Char::isDigit) } },
                                "%", mealColours[i], Modifier.weight(1f), decimal = false)
                        }
                    }
                }
                if (!sharesOk) Text("The four must add up to 100%", color = OneUi.Red, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Button(onClick = {
                val p = ProfileEntity(
                    sex = sex, birthYear = by!!, heightCm = h!!, startWeightKg = w!!,
                    startEpochDay = existing?.startEpochDay ?: Dates.today(), targetWeightKg = t!!, activity = activity, typicalSteps = st!!,
                    goalKgPerWeek = rate, weeklyExerciseKcal = exWeekly.toDoubleOrNull() ?: 0.0, usesInsulin = insulin,
                    overrideKcal = oKcal.toDoubleOrNull()?.takeIf { it >= 1000 }, overrideProtein = oProtein.toDoubleOrNull()?.takeIf { it > 0 },
                    overrideFat = existing?.overrideFat, overrideCarbs = existing?.overrideCarbs,
                    mealShares = shareNums.joinToString(",") { (it / 100).toString() },
                    activeDaysOfWeek = activeDays.sorted().joinToString(","),
                    activeDayBonusKcal = if (activeDays.isEmpty()) 0.0 else activeBonusValue
                )
                onSave(p, first)
            }, enabled = valid, shape = androidx.compose.foundation.shape.RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(16.dp).height(58.dp)) {
                Text(if (first) "Start" else "Save")
            }
        }
        if (!valid) item {
            Text("Fill in every field to continue.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp))
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
    if (first || onBack == null) uk.matty77o.leanline.ui.TabPage("Welcome to Lemy", "A few measurements so the maths fits you", content = body)
    else uk.matty77o.leanline.ui.SubPage("Goals and details", onBack, "Targets recalculate as soon as you save", content = body)
}
