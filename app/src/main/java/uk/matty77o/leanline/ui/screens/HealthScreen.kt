package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.FastingGuide
import uk.matty77o.leanline.engine.HealthProfile
import uk.matty77o.leanline.engine.HealthProfile.Diabetes
import uk.matty77o.leanline.engine.HealthProfile.Goal
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.SectionLabel
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.TextFieldRow

/**
 * Goals and health: everything is optional and saves as you go. Questions only appear when they apply
 * (Type 1 questions for Type 1, muscle options for muscle goals, and so on). Changing anything updates targets,
 * Today, tips, exercise plans and reports from now on; past diary entries are never changed.
 */
@Composable
fun HealthScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val profile by vm.profile.collectAsState()
    val seizureEvents by vm.seizureEvents.collectAsState()
    val seizureEnd by vm.seizureRestrictionEndMs.collectAsState()
    val p = profile ?: return
    var h by remember(p.id) { mutableStateOf(p.healthProfile()) }
    var dirty by remember { mutableStateOf(false) }
    LaunchedEffect(h) { if (dirty) { delay(500); vm.saveHealth(h); dirty = false } }
    fun set(n: HealthProfile) { h = n; dirty = true }
    val age = java.time.LocalDate.ofEpochDay(Dates.today()).year - p.birthYear
    val bmi = p.startWeightKg / ((p.heightCm / 100) * (p.heightCm / 100))

    SubPage("Goals and health", { nav.pop() }, "Everything's optional and saves as you go. Lemy adapts targets, plans and reports to your answers.") {
        item { SectionLabel("Your goals") }
        item { GoalsCard(h) { set(it) } }
        item { SectionLabel("Diabetes") }
        item { DiabetesCard(h) { set(it) } }
        item { SectionLabel("Other health") }
        item { OtherHealthCard(h) { set(it) } }
        item { MedicineWeightCard(h, p.usesInsulin) { set(it) } }
        item { SectionLabel("Food") }
        item { FoodPrefsCard(h) { set(it) } }
        item { SectionLabel("Exercise") }
        item { ExerciseBackgroundCard(h) { set(it) } }
        if (h.hasEpilepsy || seizureEnd > System.currentTimeMillis()) item {
            AppCard {
                CardTitle("Epilepsy and seizures")
                if (seizureEvents.isEmpty()) Text("No seizure events have been recorded in Lemy.", color = Muted, style = MaterialTheme.typography.bodySmall)
                else {
                    Text("${seizureEvents.size} user-reported event(s). These are not medically verified diagnoses.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    seizureEvents.sortedByDescending { it.recordedAtMs }.take(10).forEach { event -> SeizureRow(vm, event) }
                }
                var recordSeizure by remember { mutableStateOf(false) }
                if (recordSeizure) SeizureDialog(vm, null) { recordSeizure = false }
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { recordSeizure = true }) { Text("Record a seizure") }
                var pickApps by remember { mutableStateOf(false) }
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { pickApps = true }) {
                    Text(if (h.glucoseRelevant) "Workout apps to block after a seizure or when your sugar is low" else "Workout apps to block after a seizure") }
                if (pickApps) SeizureAppPicker { pickApps = false }
                if (seizureEnd > System.currentTimeMillis()) Text("Exercise remains paused until " + java.time.Instant.ofEpochMilli(seizureEnd).atZone(Dates.zone).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", java.util.Locale.UK)), style = MaterialTheme.typography.bodySmall, color = OneUi.Red, modifier = Modifier.padding(top = 8.dp))
            }
        }
        item { CSectionCard() }
        item { SectionLabel("Meal timing") }
        item { MealTimingCard(h, age, bmi, p.usesInsulin) { set(it) } }
        item { SectionLabel("Weekly balancing and reports") }
        item {
            AppCard {
                ToggleRow("Balance going over across the week", "If you go over your calories, take up to 10% a day off the days left this week (weight loss only). Off means each day starts fresh.",
                    h.balanceOverspend) { set(h.copy(balanceOverspend = it)) }
                ToggleRow("Include health background in doctor's reports", "Conditions, diabetes details and goals.", h.reportBackground) { set(h.copy(reportBackground = it)) }
                ToggleRow("Include medication in doctor's reports", "Exactly as you've typed it, marked as user-entered.", h.reportMedication) { set(h.copy(reportMedication = it)) }
            }
        }
        item { Note("Lemy gives general nutrition and fitness guidance. It never prescribes or changes insulin, ratios or medication. Your doctor or diabetes team decide those.", Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoalsCard(h: HealthProfile, onChange: (HealthProfile) -> Unit) {
    AppCard {
        CardTitle("What are you working towards?")
        Text("Pick as many as you like. Lemy combines them.", color = Muted, style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            Goal.entries.forEach { g ->
                FilterChip(selected = g in h.goals, onClick = {
                    var n = if (g in h.goals) h.goals - g else h.goals + g
                    // Opposites can't both be on.
                    if (g == Goal.MAINTAIN && g in n) n = n - Goal.LOSE_WEIGHT
                    if (g == Goal.LOSE_WEIGHT && g in n) n = n - Goal.MAINTAIN - Goal.MAINTAIN_AFTER_LOSS
                    if (g == Goal.MAINTAIN_AFTER_LOSS && g in n) n = n - Goal.LOSE_WEIGHT
                    onChange(h.copy(goals = n))
                }, label = { Text(g.label) }, shape = RoundedCornerShape(50))
            }
        }
        h.goals.lastOrNull()?.let { Note(h.goals.joinToString(" · ") { it.detail }) }
        if (Goal.BUILD_MUSCLE in h.goals || Goal.BUILD_STRENGTH in h.goals) {
            Text("Building muscle", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
            PillRow(listOf("Same weight", "Small surplus"), h.muscleMode.ordinal) { onChange(h.copy(muscleMode = HealthProfile.MuscleMode.entries[it])) }
            Note(if (h.muscleMode == HealthProfile.MuscleMode.LEAN_SURPLUS) "About 150–300 kcal over maintenance: slow, steady gain with less fat." else "Maintenance calories with high protein: slower muscle gain, no weight gain.")
        }
    }
}

@Composable
fun DiabetesCard(h: HealthProfile, onChange: (HealthProfile) -> Unit) {
    AppCard {
        CardTitle("Do you have diabetes?")
        val options = listOf(Diabetes.NONE, Diabetes.TYPE1, Diabetes.TYPE2, Diabetes.PREDIABETES, Diabetes.GESTATIONAL)
        options.forEach { d ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.RadioButton(h.diabetes == d, { onChange(h.copy(diabetes = d)) })
                Text(d.label, style = MaterialTheme.typography.bodyLarge)
            }
        }
        when (h.diabetes) {
            Diabetes.TYPE1 -> Type1Questions(h, onChange)
            Diabetes.TYPE2 -> Type2Questions(h, onChange)
            Diabetes.PREDIABETES -> Note("Lemy will focus on eating habits, activity and weight, and show glucose readings only if you connect a monitor.")
            Diabetes.GESTATIONAL -> Note("No calorie deficits or fasting options are set during pregnancy. Follow your diabetes and maternity team's advice.")
            Diabetes.NONE -> Note("No diabetes features, glucose cards or hypo warnings will be shown.")
            Diabetes.NOT_SET -> Note("Answering this lets Lemy show (or hide) diabetes features.")
        }
        if (h.glucoseRelevant) DiabetesAppLock(h)
        if (h.hasDiabetes) Note("These answers are for context and your doctor's report. Lemy never suggests insulin doses or changes to ratios or medication.")
    }
}

@Composable
private fun YesNo(q: String, v: Boolean?, set: (Boolean) -> Unit) {
    Text(q, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
    PillRow(listOf("Yes", "No"), when (v) { true -> 0; false -> 1; null -> -1 }) { set(it == 0) }
}

@Composable
private fun Type1Questions(h: HealthProfile, onChange: (HealthProfile) -> Unit) {
    val t = h.type1
    fun up(n: HealthProfile.Type1) = onChange(h.copy(type1 = n))
    Text("How do you take insulin?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
    PillRow(listOf("Pump", "Injections"), t.delivery?.ordinal ?: -1) { up(t.copy(delivery = HealthProfile.Delivery.entries[it])) }
    TextFieldRow("Insulin types (e.g. Fiasp, Tresiba)", t.insulinTypes, { up(t.copy(insulinTypes = it)) })
    YesNo("Do you use a CGM?", t.cgm) { up(t.copy(cgm = it)) }
    if (t.cgm == true) TextFieldRow("Which CGM?", t.cgmName, { up(t.copy(cgmName = it)) })
    YesNo("Hybrid closed loop (e.g. CamAPS FX)?", t.closedLoop) { up(t.copy(closedLoop = it)) }
    YesNo("Do you carb count?", t.carbCounting) { up(t.copy(carbCounting = it)) }
    if (t.carbCounting == true) TextFieldRow("Your carb ratio, as your team set it (optional)", t.carbRatio, { up(t.copy(carbRatio = it)) })
    TextFieldRow("Correction factor / ISF from your team (optional)", t.correctionFactor, { up(t.copy(correctionFactor = it)) })
    TextFieldRow("Target range from your team (e.g. 4–10 mmol/L)", t.targetRange, { up(t.copy(targetRange = it)) })
    YesNo("Does exercise often cause you lows?", t.exerciseHypos) { up(t.copy(exerciseHypos = it)) }
    TextFieldRow("Foods or activities that affect your glucose (optional)", t.triggers, { up(t.copy(triggers = it)) })
    Note("Ratios and factors are stored exactly as you type them, for your own records and your diabetes team.")
}

@Composable
private fun Type2Questions(h: HealthProfile, onChange: (HealthProfile) -> Unit) {
    val t = h.type2
    fun up(n: HealthProfile.Type2) = onChange(h.copy(type2 = n))
    YesNo("Managed by diet and exercise alone?", t.dietAndExerciseOnly) { up(t.copy(dietAndExerciseOnly = it)) }
    if (t.dietAndExerciseOnly != true) {
        YesNo("Do you take metformin?", t.metformin) { up(t.copy(metformin = it)) }
        YesNo("Do you use insulin?", t.insulin) { up(t.copy(insulin = it)) }
        YesNo("A medicine your team says can cause hypos (e.g. gliclazide)?", t.hypoRiskMedicine) { up(t.copy(hypoRiskMedicine = it)) }
        TextFieldRow("Other diabetes medicines (optional)", t.otherMeds, { up(t.copy(otherMeds = it)) })
    }
    YesNo("Do you use a CGM?", t.cgm) { up(t.copy(cgm = it)) }
    YesNo("Do you check with a finger-prick meter?", t.fingerPrick) { up(t.copy(fingerPrick = it)) }
    YesNo("Do you ever have hypos?", t.hypos) { up(t.copy(hypos = it)) }
    TextFieldRow("Dietary advice you've been given (optional)", t.advisedDiet, { up(t.copy(advisedDiet = it)) })
}

@Composable
private fun OtherHealthCard(h: HealthProfile, onChange: (HealthProfile) -> Unit) {
    AppCard {
        TextFieldRow("Other health conditions (optional, e.g. epilepsy)", h.conditions, { onChange(h.copy(conditions = it)) })
        if (h.hasEpilepsy) Note("Epilepsy: the \"I had a seizure\" button, the 48-hour safety pause and workout app blocking are switched on. They're hidden for everyone else.")
        MedicineList(h.medications) { onChange(h.copy(medications = it)) }
        TextFieldRow("Injuries or physical limitations (optional)", h.limitations, { onChange(h.copy(limitations = it)) })
        ToggleRow("Pregnant", null, h.pregnant) { onChange(h.copy(pregnant = it)) }
        ToggleRow("Breastfeeding", null, h.breastfeeding) { onChange(h.copy(breastfeeding = it)) }
        ToggleRow("Past or current eating disorder", "If yes, Lemy keeps weight loss gentle and switches off fasting, the exercise lock, penalties, burn-off, snack alerts and body photos.", h.eatingDisorderHistory) { onChange(h.copy(eatingDisorderHistory = it)) }
        TextFieldRow("Previous weight-loss attempts (optional)", h.weightHistory, { onChange(h.copy(weightHistory = it)) })
        TextFieldRow("Sleep notes (optional, e.g. shifts, waking at night)", h.sleepNotes, { onChange(h.copy(sleepNotes = it)) })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FoodPrefsCard(h: HealthProfile, onChange: (HealthProfile) -> Unit) {
    AppCard {
        Text("Diet", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HealthProfile.DietPref.entries.forEach { d ->
                FilterChip(d in h.diet, { onChange(h.copy(diet = if (d in h.diet) h.diet - d else h.diet + d)) }, label = { Text(d.label) }, shape = RoundedCornerShape(50))
            }
        }
        TextFieldRow("Allergies (e.g. peanuts, egg)", h.allergies, { onChange(h.copy(allergies = it)) })
        TextFieldRow("Intolerances (e.g. lactose)", h.intolerances, { onChange(h.copy(intolerances = it)) })
        TextFieldRow("Foods you don't like (comma separated)", h.dislikes, { onChange(h.copy(dislikes = it)) })
        Text("Meals a day", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        PillRow(listOf("2", "3", "4", "5+"), (h.mealsPerDay ?: 0) - 2) { onChange(h.copy(mealsPerDay = it + 2)) }
        Note("Suggestions of foods skip anything matching your allergies, intolerances, diet and dislikes.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseBackgroundCard(h: HealthProfile, onChange: (HealthProfile) -> Unit) {
    AppCard {
        Text("Experience", style = MaterialTheme.typography.labelLarge)
        PillRow(listOf("New", "Some", "Experienced"), h.experience?.ordinal ?: -1) { onChange(h.copy(experience = HealthProfile.Experience.entries[it])) }
        Text("Days a week you could exercise", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        PillRow(listOf("2", "3", "4", "5", "6"), (h.exerciseDaysPerWeek ?: 0) - 2) { onChange(h.copy(exerciseDaysPerWeek = it + 2)) }
        Text("Equipment you have", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HealthProfile.Equipment.entries.forEach { e ->
                FilterChip(e in h.equipment, { onChange(h.copy(equipment = if (e in h.equipment) h.equipment - e else h.equipment + e)) }, label = { Text(e.label) }, shape = RoundedCornerShape(50))
            }
        }
        YesNo("Gym access?", h.gym) { onChange(h.copy(gym = it)) }
        Text("What you enjoy", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HealthProfile.ExercisePref.entries.forEach { e ->
                FilterChip(e in h.exercisePrefs, { onChange(h.copy(exercisePrefs = if (e in h.exercisePrefs) h.exercisePrefs - e else h.exercisePrefs + e)) }, label = { Text(e.label) }, shape = RoundedCornerShape(50))
            }
        }
        TextFieldRow("Job (helps judge daily activity, optional)", h.occupation, { onChange(h.copy(occupation = it)) })
    }
}

@Composable
fun MealTimingCard(h: HealthProfile, age: Int?, bmi: Double?, legacyInsulin: Boolean, onChange: (HealthProfile) -> Unit) {
    val opts = remember(h) { FastingGuide.assess(h, age, bmi, legacyInsulin) }
    AppCard {
        CardTitle("How you'd like to time meals")
        opts.forEach { o ->
            val allowed = FastingGuide.allowed(o)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Top) {
                androidx.compose.material3.RadioButton(h.mealTiming == o.timing, { if (allowed) onChange(h.copy(mealTiming = o.timing)) }, enabled = allowed)
                Column(Modifier.weight(1f).padding(top = 12.dp)) {
                    Text(o.timing.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                        color = if (allowed) MaterialTheme.colorScheme.onSurface else Muted)
                    Text(o.status.label, style = MaterialTheme.typography.labelMedium, color = when (o.status) {
                        FastingGuide.Status.SUITABLE -> OneUi.Green; FastingGuide.Status.CAUTION -> OneUi.Orange; else -> Muted })
                    o.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = Muted) }
                }
            }
        }
        if (h.mealTiming.windowHours != null) {
            Text("Window starts", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
            uk.matty77o.leanline.ui.TimeChip(h.eatingWindowStart, "Window starts") { onChange(h.copy(eatingWindowStart = it)) }
            Note("Eating window: ${Dates.time(h.eatingWindowStart)}–${Dates.time((h.eatingWindowStart + h.mealTiming.windowHours * 60) % 1440)}")
        }
        FastingGuide.ALWAYS.forEach { Note(it) }
    }
}

@Composable
private fun ToggleRow(title: String, detail: String?, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
        }
        Switch(on, set)
    }
}


/** C-section recovery: gentle exercises only, 6 months at a time. */
@Composable
fun CSectionCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var on by remember { mutableStateOf(uk.matty77o.leanline.lock.CSection.on(ctx)) }
    var until by remember { mutableStateOf(uk.matty77o.leanline.lock.CSection.until(ctx)) }
    fun refresh() { on = uk.matty77o.leanline.lock.CSection.on(ctx); until = uk.matty77o.leanline.lock.CSection.until(ctx) }
    AppCard {
        ToggleRow("C-section recovery", "Gentle exercises only on the exercise lock and in workouts: marching, mini squats, side steps and arm raises to shoulder height. No jumping, twisting, crunches or reaching overhead.",
            on) { v -> if (v) uk.matty77o.leanline.lock.CSection.turnOn(ctx) else uk.matty77o.leanline.lock.CSection.turnOff(ctx); refresh() }
        until?.let { u ->
            val due = u <= Dates.today()
            Text(if (due) "Your 6 months are up. Keep it on for another 6 months, or turn it off if you're ready." else "On until ${Dates.uk(u)}. ${uk.matty77o.leanline.lemy.LemyName.value} will ask you then whether to keep it for another 6 months.",
                style = MaterialTheme.typography.bodySmall, color = if (due) uk.matty77o.leanline.ui.OneUi.Orange else Muted, modifier = Modifier.padding(top = 6.dp))
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { uk.matty77o.leanline.lock.CSection.extend(ctx); refresh() }) { uk.matty77o.leanline.ui.ButtonText("Keep for 6 more months") }
        }
        uk.matty77o.leanline.ui.MoreText("General guidance only. Your GP, midwife or physio know your recovery best, so check with them before getting back to harder exercise.", modifier = Modifier.padding(top = 4.dp))
    }
}


/** Which medicines you've listed can affect weight: built-in trial evidence, plus official labels when you tap Look up. */
@Composable
private fun MedicineWeightCard(h: HealthProfile, usesInsulin: Boolean, onChange: (HealthProfile) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val meds = remember(h, usesInsulin) {
        uk.matty77o.leanline.engine.MedWeight.allNames(h, usesInsulin) }
    if (meds.isEmpty()) return
    var refresh by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val infos = remember(meds, refresh) { uk.matty77o.leanline.net.OpenFda.all(ctx, meds) }
    AppCard {
        CardTitle("Your medicines and weight")
        infos.forEach { i ->
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(i.name.replaceFirstChar { it.uppercase() } + ": " + i.effect.label, style = MaterialTheme.typography.titleSmall,
                    color = when (i.effect) { uk.matty77o.leanline.engine.MedWeight.Effect.GAIN -> OneUi.Orange; uk.matty77o.leanline.engine.MedWeight.Effect.LOSS -> OneUi.Green
                        uk.matty77o.leanline.engine.MedWeight.Effect.UNKNOWN -> Muted; else -> MaterialTheme.colorScheme.onSurface })
                Text(i.detail + (if (i.source.isNotEmpty()) " (${i.source})" else ""), style = MaterialTheme.typography.bodySmall, color = Muted)
                uk.matty77o.leanline.engine.MedWeight.entries(h.medications).firstOrNull { it.name.equals(i.name, true) }?.let { e -> uk.matty77o.leanline.engine.MedWeight.doseNote(e) }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = OneUi.Orange) }
            }
        }
        val missing = infos.filter { it.source.isEmpty() }
        if (missing.isNotEmpty()) {
            uk.matty77o.leanline.ui.TonalPillButton(enabled = !busy, onClick = {
                busy = true; error = null
                scope.launch {
                    missing.forEach { m -> runCatching { uk.matty77o.leanline.net.OpenFda.lookUp(ctx, m.name) }.onFailure { error = "Couldn't reach openFDA: ${it.message}" } }
                    busy = false; refresh++
                }
            }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(if (busy) "Looking up…" else "Look up ${missing.size} medicine${if (missing.size == 1) "" else "s"}")
            }
            Note("Sends only the medicine names (nothing else about you) to openFDA, the US medicines regulator's public database, and reads the side effects on each official label.")
        }
        error?.let { Note(it) }
        ToggleRow("Respond to weight gain after starting a medicine",
            "If your weight goes up after starting (or changing) a medicine linked to gain, Lemy takes 150 kcal a day off (never below your safe minimum, and never with insulin or hypo-risk medicines) and suggests more activity. Add the start date to each medicine above.",
            h.medicineAdjust) { onChange(h.copy(medicineAdjust = it)) }
        Note("If your weight is moving more slowly than planned, a medicine can be part of the reason, so Lemy mentions it. Never stop or change a medicine for weight without talking to your GP or pharmacist.")
    }
}


/**
 * Your medicines, one row each: name, dose and how often (for the weight check and your doctor's report).
 * Insulin has no dose box: Lemy doesn't record or use insulin doses. Saved as a readable comma-separated list.
 */
@Composable
private fun MedicineList(text: String, onChange: (String) -> Unit) {
    val rows = remember { androidx.compose.runtime.mutableStateListOf(*uk.matty77o.leanline.engine.MedWeight.entries(text).toTypedArray()) }
    fun save() = onChange(uk.matty77o.leanline.engine.MedWeight.format(rows))
    Text("Medicines (optional)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
    rows.forEachIndexed { i, e -> androidx.compose.runtime.key(i, rows.size) {
        uk.matty77o.leanline.ui.SwipeRow(onRemove = { rows.removeAt(i); save() }, removeLabel = "Remove medicine") {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            TextFieldRow("Medicine ${i + 1}", e.name, { rows[i] = e.copy(name = it); save() })
            TextFieldRow("Started or last changed (dd/mm/yyyy)", e.since, { rows[i] = e.copy(since = it); save() })
            if (e.insulin) Note("Insulin: no dose needed. Lemy never records or uses insulin doses.")
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextFieldRow("Dose (e.g. 500 mg)", e.dose, { rows[i] = e.copy(dose = it); save() }, Modifier.weight(1f))
                TextFieldRow("How often", e.often, { rows[i] = e.copy(often = it); save() }, Modifier.weight(1f))
            }
        }
        }
    } }
    if (rows.isNotEmpty()) Note("Swipe a medicine left to remove it.")
    uk.matty77o.leanline.ui.SoftPillButton(onClick = { rows.add(uk.matty77o.leanline.engine.MedWeight.Entry("")) }) { Text("+ Add a medicine") }
    Note("Or paste a list like \"Sertraline 50 mg once a day, Humalog\" into the first box and it's split up when you come back.")
}

/** Under the diabetes question: block workout apps while sugar is low. Epilepsy's own list covers this when it's set. */
@Composable
private fun DiabetesAppLock(h: HealthProfile) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    if (h.hasEpilepsy) {
        Note("Workout apps are blocked from your epilepsy settings below, which also cover low sugar.")
        return
    }
    var on by remember { mutableStateOf(uk.matty77o.leanline.data.SeizureAppBlock.hypoOn(ctx)) }
    var pick by remember { mutableStateOf(false) }
    ToggleRow("Block workout apps when my sugar is low", "While you're low and for 30 minutes after, chosen workout apps can't be opened.", on) {
        on = it; uk.matty77o.leanline.data.SeizureAppBlock.setHypoOn(ctx, it)
    }
    if (on) uk.matty77o.leanline.ui.SoftPillButton(onClick = { pick = true }) { Text("Choose workout apps to block") }
    if (pick) SeizureAppPicker(title = "Block when sugar is low") { pick = false }
}
