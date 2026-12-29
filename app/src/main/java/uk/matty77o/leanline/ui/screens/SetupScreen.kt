package uk.matty77o.leanline.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import uk.matty77o.leanline.data.ProfileEntity
import uk.matty77o.leanline.engine.HealthProfile
import uk.matty77o.leanline.engine.ActivityLevel
import uk.matty77o.leanline.lemy.LemyView
import uk.matty77o.leanline.lemy.Mood
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.Nav
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.toDoubleUk

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.ui.Note
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.SleepCoach
import uk.matty77o.leanline.glucose.CamApsListener
import uk.matty77o.leanline.lemy.AskLemy
import uk.matty77o.leanline.setup.AppSetup
import uk.matty77o.leanline.sleep.SleepCoachPrefs
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.ButtonText
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.TextFieldRow
import uk.matty77o.leanline.ui.TimeChip

/**
 * Setup: a friendly, step-by-step wizard with Lemy that covers everything, from your details and goals to glucose,
 * sleep, Lemy, reminders and permissions. Progress is saved on every step, so popping out to Android's settings and
 * coming back carries on where you were.
 */
@Composable
fun SetupScreen(vm: AppViewModel?, existing: ProfileEntity?, startStep: Int? = null, onFinish: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("me", android.content.Context.MODE_PRIVATE) }
    // Details (kept across rotation, trips to Settings and short app restarts)
    var name by rememberSaveable { mutableStateOf(prefs.getString("name", "").orEmpty()) }
    var birthYear by rememberSaveable { mutableStateOf(existing?.birthYear?.toString() ?: "") }
    var sex by rememberSaveable { mutableStateOf(existing?.sex ?: "") }
    var height by rememberSaveable { mutableStateOf(existing?.heightCm?.let { f0(it) } ?: "") }
    var weight by rememberSaveable { mutableStateOf(existing?.startWeightKg?.let { "%.1f".format(it) } ?: "") }
    var goal by rememberSaveable { mutableStateOf(existing?.targetWeightKg?.let { "%.1f".format(it) } ?: "") }
    var rate by rememberSaveable { mutableStateOf(existing?.goalKgPerWeek ?: 0.5) }
    var activity by rememberSaveable { mutableStateOf(existing?.activity ?: "") }
    var steps by rememberSaveable { mutableStateOf(existing?.typicalSteps?.toString() ?: "") }
    // Goals and health travel as their stored text so they survive trips to Settings.
    var healthStr by rememberSaveable { mutableStateOf(existing?.health ?: "") }
    val health = HealthProfile.decode(healthStr)
    fun setHealth(n: HealthProfile) { healthStr = n.encode() }
    // Today's layout follows the goals and health answers.
    val focus: AppSetup.Focus? = when {
        health.goals.isEmpty() && health.diabetes == HealthProfile.Diabetes.NOT_SET -> if (AppSetup.done(ctx)) AppSetup.focus(ctx) else null
        health.glucoseRelevant && health.goals.none { it in setOf(HealthProfile.Goal.LOSE_WEIGHT, HealthProfile.Goal.RECOMPOSITION, HealthProfile.Goal.BUILD_MUSCLE) } -> AppSetup.Focus.SUGAR_SLEEP
        health.glucoseRelevant -> AppSetup.Focus.BOTH
        else -> AppSetup.Focus.WEIGHT
    }
    var source by rememberSaveable { mutableStateOf(if (AppSetup.done(ctx)) AppSetup.source(ctx) else AppSetup.draftSource(ctx)) }
    var step by rememberSaveable { mutableIntStateOf(startStep
        ?: AppSetup.takeWizardGoto(ctx)?.let { name -> SetupStep.entries.filter { it != SetupStep.GLUCOSE || health.glucoseRelevant }.indexOfFirst { it.name == name }.takeIf { it >= 0 } }
        ?: AppSetup.wizardStep(ctx)) }
    LaunchedEffect(step) { if (startStep == null) AppSetup.setWizardStep(ctx, step) }

    val first = name.trim().split(' ').firstOrNull().orEmpty().ifBlank { "friend" }
    val year = java.time.LocalDate.now().year
    val by = birthYear.toIntOrNull(); val h = height.toDoubleUk(); val w = weight.toDoubleUk(); val g = goal.toDoubleUk(); val st = steps.toIntOrNull()
    val age = by?.let { year - it }

    fun saveProfile() {
        if (vm == null || by == null || h == null || w == null || g == null || st == null || activity.isEmpty() || sex.isEmpty()) return
        val p = (existing ?: ProfileEntity(sex = sex, birthYear = by, heightCm = h, startWeightKg = w, startEpochDay = Dates.today(), activity = activity, typicalSteps = st))
            .copy(sex = sex, birthYear = by, heightCm = h, targetWeightKg = g, activity = activity, typicalSteps = st, goalKgPerWeek = rate, usesInsulin = health.usesInsulin(existing?.usesInsulin ?: false), health = healthStr.ifBlank { null },
                startWeightKg = existing?.startWeightKg ?: w)
        vm.saveProfile(p, existing == null)
        // A changed current weight for someone already set up is a new weigh-in, never a silent edit of the start.
        if (existing != null && kotlin.math.abs(existing.startWeightKg - w) > 0.05 && vm.dashboard.value?.trendKg?.let { kotlin.math.abs(it - w) > 0.3 } == true)
            vm.addWeight(w, null, Dates.today())
    }
    fun finish() {
        saveProfile()
        AppSetup.save(ctx, focus ?: AppSetup.Focus.WEIGHT, source ?: AppSetup.GlucoseSource.NONE)
        AppSetup.setWizardStep(ctx, 0)
        onFinish()
    }

    // The glucose page only appears for people with diabetes, prediabetes or a glucose goal.
    val steps_ = SetupStep.entries.filter { it != SetupStep.GLUCOSE || health.glucoseRelevant }
    val cur = steps_[step.coerceIn(0, steps_.size - 1)]
    val canNext = when (cur) {
        SetupStep.HELLO -> name.isNotBlank()
        SetupStep.ABOUT -> by != null && by in 1920..(year - 16) && sex.isNotEmpty() && h != null && h in 120.0..230.0
        SetupStep.BODY -> w != null && w in 35.0..300.0 && g != null && g in 35.0..300.0
        SetupStep.DAY -> activity.isNotEmpty() && st != null && st in 0..60000
        SetupStep.FOCUS -> health.goals.isNotEmpty()
        SetupStep.HEALTH -> health.diabetes != HealthProfile.Diabetes.NOT_SET
        SetupStep.GLUCOSE -> source != null
        else -> true
    }
    // First run can't be skipped until the essentials (needed for calorie maths) are in.
    val canSkip = existing != null && cur != SetupStep.DONE

    // Short trips to other screens (Connections, Lemy, Reminders) stay inside the wizard, and Back returns here.
    val detour = remember { Nav() }
    detour.stack.lastOrNull()?.let { r ->
        androidx.activity.compose.BackHandler { detour.pop() }
        CompositionLocalProvider(LocalNav provides detour) {
            if (vm != null) when (r) {
                Route.Connections -> ConnectionsScreen(vm)
                Route.Lemy -> LemyScreen(vm)
                Route.Reminders -> RemindersScreen(vm)
                else -> detour.pop()
            }
        }
        return
    }
    androidx.activity.compose.BackHandler(step > 0) { step-- }

    // First time only: a big welcome from Lemy before any questions.
    var welcomed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(existing != null) }
    if (!welcomed) { SetupWelcome { welcomed = true }; return }

    CompositionLocalProvider(LocalNav provides detour) {
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${step + 1} of ${steps_.size}", color = Muted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            if (canSkip) uk.matty77o.leanline.ui.SoftPillButton(onClick = { finish() }) { ButtonText("Save and close") }
            else Spacer(Modifier.height(48.dp))
        }
        val progress by animateFloatAsState((step + 1f) / steps_.size, spring(dampingRatio = 0.7f, stiffness = 120f), label = "progress")
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                .background(Brush.horizontalGradient(listOf(OneUi.Blue, OneUi.Teal))))
        }
        AnimatedContent(step, modifier = Modifier.weight(1f), label = "setup",
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(spring(dampingRatio = 0.8f, stiffness = 300f)) { it * dir / 2 } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it * dir / 3 } + fadeOut())
            }) { i ->
            val page = steps_[i]
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                item {
                    LemySays(page.mood, lemyLine(page, first, focus, age), big = page == SetupStep.HELLO || page == SetupStep.DONE)
                }
                item {
                    Appear(0) {
                        Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) {
                            Text(page.title(first), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                var n = 1
                fun card(content: @Composable () -> Unit) { val k = n++; item { Appear(k) { content() } } }
                when (page) {
                    SetupStep.HELLO -> {
                        card { AppCard { TextFieldRow("Your first name (or a nickname)", name, { name = it; prefs.edit().putString("name", it.trim()).apply() }) } }
                        card { Note("It goes on your doctor's report and it's how I'll talk to you. Everything stays on this phone.", Modifier.padding(horizontal = 24.dp)) }
                    }
                    SetupStep.ABOUT -> {
                        card { AppCard {
                            NumField("Year you were born", birthYear, { birthYear = it.filter(Char::isDigit).take(4) }, decimal = false)
                            age?.takeIf { by in 1920..(year - 16) }?.let { Text("So you're about $it.", color = OneUi.Blue) }
                        } }
                        card { AppCard {
                            Text("Sex (for the calorie maths)", style = MaterialTheme.typography.labelLarge)
                            PillRow(listOf("Male", "Female"), when (sex) { "MALE" -> 0; "FEMALE" -> 1; else -> -1 }) { sex = if (it == 0) "MALE" else "FEMALE" }
                            Text("The energy equations were built on male and female bodies, so this keeps your numbers accurate.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        } }
                        card { AppCard { NumField("Height", height, { height = it }, suffix = "cm") } }
                    }
                    SetupStep.BODY -> {
                        card { AppCard {
                            NumField(if (existing == null) "Weight today" else "Weight now", weight, { weight = it }, suffix = "kg")
                            Text("Best on the same scales, in the morning after the toilet. Roughly is fine for now.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        } }
                        card { AppCard { NumField("Goal weight", goal, { goal = it }, suffix = "kg") } }
                        card { AppCard {
                            Text("How fast?", style = MaterialTheme.typography.labelLarge)
                            val rates = listOf(0.25, 0.5, 0.75, 1.0)
                            PillRow(rates.map { "${if (it == 1.0) "1" else it.toString().trimEnd('0')} kg" }, rates.indexOf(rate)) { rate = rates[it] }
                            Text("per week. 0.5 kg is steady and easier to keep up.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        } }
                        if (w != null && g != null && w > g && h != null) card {
                            val weeks = kotlin.math.ceil((w - g) / rate).toInt()
                            val bmiGoal = g / ((h / 100) * (h / 100))
                            AppCard {
                                CardTitle("🎯 Your journey")
                                Text("${"%.1f".format(w - g)} kg to go. At ${rate} kg a week that's about $weeks weeks, so around ${
                                    java.time.LocalDate.now().plusWeeks(weeks.toLong()).format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.UK))}.",
                                    style = MaterialTheme.typography.bodyLarge)
                                if (bmiGoal < 18.5) Text("That goal would be under a healthy BMI for your height. You might want to aim a little higher.", color = OneUi.Orange)
                                else Text("Small steps, every day. I'll be with you the whole way, $first.", color = Muted)
                            }
                        }
                    }
                    SetupStep.DAY -> {
                        ActivityLevel.entries.forEach { a -> card { Choice(a.label, activityHint(a), activity == a.name) { activity = a.name } } }
                        card { AppCard {
                            NumField("Steps on a usual day", steps, { steps = it.filter(Char::isDigit) }, decimal = false)
                            Text("A guess is fine; Health Connect or your phone will fill in the real number.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        } }
                    }
                    SetupStep.FOCUS -> {
                        card { GoalsCard(health) { setHealth(it) } }
                        card { Note("Change these any time in Me → Goals and health. Your targets, plans and reports follow.", Modifier.padding(horizontal = 24.dp)) }
                    }
                    SetupStep.HEALTH -> {
                        card { DiabetesCard(health) { setHealth(it) } }
                        if (health.usesInsulin(false)) card { AppCard {
                            Text("💉 Before you change carbs or activity", style = MaterialTheme.typography.titleMedium)
                            Text("Lemy never gives insulin dosing or treatment advice. Eating fewer carbs, eating less overall or moving more can change how much insulin you need and raise the risk of hypos. " +
                                "Please talk to your diabetes team before changing your calorie or carb targets, and keep treating hypos as your team has told you.",
                                style = MaterialTheme.typography.bodyMedium)
                        } }
                        card { AppCard {
                            ToggleCardRow("Pregnant", health.pregnant) { setHealth(health.copy(pregnant = it)) }
                            ToggleCardRow("Breastfeeding", health.breastfeeding) { setHealth(health.copy(breastfeeding = it)) }
                            Text("Medication, allergies, diet, exercise background and meal timing can be added later in Me → Goals and health.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        } }
                    }
                    SetupStep.GLUCOSE -> {
                        AppSetup.GlucoseSource.entries.forEach { s -> card { Choice(s.title, s.detail, source == s) { source = s; AppSetup.saveDraft(ctx, null, source) } } }
                        if (source == AppSetup.GlucoseSource.CAMAPS) {
                            card { Guide(listOf("Tap Open notification access below", "Find Lemy in the list and switch it on", "Tap Allow, then come back here. I'll keep your place.")) }
                            card { CamApsAccessCard() }
                        }
                        if (source == AppSetup.GlucoseSource.NIGHTSCOUT) {
                            card { Guide(listOf("Tap Connect Nightscout", "Paste your Nightscout address (https://…)", "Add your read token if your site needs one, tap Test, then Back")) }
                            card { GuideLink("Connect Nightscout", "Opens Connections") { detour.push(Route.Connections) } }
                        }
                        if (source != null && source != AppSetup.GlucoseSource.NONE) card { HypoPlanCard() }
                    }
                    SetupStep.SLEEP -> {
                        card { SleepCoachSetupCard() }
                        card { Note(if (focus == AppSetup.Focus.WEIGHT) "Optional, but tired days make cravings louder. Skip it if your sleep's already sorted."
                            else "Recommended for you. I'll show tonight's times on Today from 9pm.", Modifier.padding(horizontal = 24.dp)) }
                    }
                    SetupStep.LEMY -> {
                        card { LemyCompanionStep() }
                        card { ToggleCard("Ask ${uk.matty77o.leanline.lemy.LemyName.value} in the notification tray", "Tap it when a craving hits and I'll pop out over any app.", AskLemy.enabled(ctx)) { AskLemy.setEnabled(ctx, it) } }
                        card { LemyTipsSettingsCard() }
                        card { GuideLink("Exercise lock and more", "Opens my page") { detour.push(Route.Lemy) } }
                    }
                    SetupStep.REMINDERS -> {
                        card { PicksCard(focus, first) }
                        card { MoodSettingsCard() }
                        card { ToggleCard("💧 Water reminders" + rec(focus, AppSetup.Focus.WEIGHT, AppSetup.Focus.BOTH), "A nudge every couple of hours until you hit your water goal.",
                            uk.matty77o.leanline.remind.WaterPrefs.get(ctx).remind) { on -> uk.matty77o.leanline.remind.WaterPrefs.save(ctx, uk.matty77o.leanline.remind.WaterPrefs.get(ctx).copy(remind = on)) } }
                        card { ToggleCard("🚶 A quick move every hour" + rec(focus, AppSetup.Focus.WEIGHT), "From when you get up until 10pm. A loud alarm keeps going until you've walked them.",
                            uk.matty77o.leanline.move.MoveReminder.enabled(ctx)) { uk.matty77o.leanline.move.MoveReminder.setEnabled(ctx, it) } }
                        card { ToggleCard("📣 Daily pep talk", "A full-screen pep talk late morning that you read out loud.",
                            uk.matty77o.leanline.motivate.PepTalkPrefs.enabled(ctx)) { uk.matty77o.leanline.motivate.PepTalkPrefs.setEnabled(ctx, it) } }
                        card { ToggleCard("🍫 Snack heads-up" + rec(focus, AppSetup.Focus.WEIGHT, AppSetup.Focus.SUGAR_SLEEP, AppSetup.Focus.BOTH), "A warning just before the times you usually snack.",
                            uk.matty77o.leanline.remind.SnackAlerts.enabled(ctx)) { uk.matty77o.leanline.remind.SnackAlerts.setEnabled(ctx, it) } }
                        card { GuideLink("Fine-tune times", "Opens all reminders") { detour.push(Route.Reminders) } }
                    }
                    SetupStep.PERMISSIONS -> {
                        card { PermissionsStep() }
                        card { GuideLink("Health Connect (steps, sleep, workouts)", "Opens Connections") { detour.push(Route.Connections) } }
                    }
                    SetupStep.DONE -> {
                        card { AppCard {
                            CardTitle("Your plan, $first")
                            listOfNotNull(
                                w?.let { ww -> g?.let { "Goal" to "${"%.1f".format(ww)} → ${"%.1f".format(it)} kg" } },
                                "Pace" to "$rate kg a week",
                                "Goals" to (health.goals.joinToString(", ") { it.label }.ifBlank { "Not chosen" }),
                                "Health" to health.diabetes.label,
                                "Glucose" to (source?.title ?: "None"),
                                "Sleep coach" to (SleepCoachPrefs.plan(ctx)?.let { "Tonight ${SleepCoach.hhmm(it.bed)}" } ?: "Off"),
                                "Mood check-ins" to if (uk.matty77o.leanline.mood.MoodCheck.enabled(ctx)) "10am, 3pm, 10pm" else "Off",
                                "${uk.matty77o.leanline.lemy.LemyName.value} Tips" to "${uk.matty77o.leanline.remind.LemyTipsReminder.perDay(ctx)} a day").forEach { (k, v) ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Text(k, Modifier.weight(1f), color = Muted); Text(v, fontWeight = FontWeight.SemiBold) }
                            }
                        } }
                        card { Note("Add food with the round + button. Everything here can be changed from Me → Focus and setup.", Modifier.padding(horizontal = 24.dp)) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 0) uk.matty77o.leanline.ui.OutlinePillButton(onClick = { step-- }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { ButtonText("Back") }
            uk.matty77o.leanline.ui.PillButton(enabled = canNext, onClick = {
                if (cur == SetupStep.DAY) saveProfile()
                if (cur == SetupStep.DONE) finish() else step++
            }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                ButtonText(when (cur) { SetupStep.HELLO -> "Nice to meet you"; SetupStep.DONE -> "Let's do this, $first!"; else -> "Next" })
            }
        }
    }
    // The last page: confetti while Lemy celebrates with you.
    if (cur == SetupStep.DONE && existing == null) SetupConfetti()
    }
    }
}

private enum class SetupStep(val emoji: String, val mood: Mood) {
    HELLO("👋", Mood.HAPPY), ABOUT("🙂", Mood.CHEEKY), BODY("⚖️", Mood.HAPPY), DAY("🚶", Mood.HAPPY), FOCUS("🎯", Mood.PROUD), HEALTH("🩺", Mood.HAPPY),
    GLUCOSE("🩸", Mood.HAPPY), SLEEP("😴", Mood.SLEEPY), LEMY("🐆", Mood.CHEEKY), REMINDERS("⏰", Mood.HAPPY), PERMISSIONS("🔐", Mood.WORRIED), DONE("🎉", Mood.PROUD);
    fun title(name: String) = when (this) {
        HELLO -> "Good to meet you!"
        ABOUT -> "A bit about you, $name"
        BODY -> "Where you are and where you're heading"
        DAY -> "Your usual day"
        FOCUS -> "Your goals"
        HEALTH -> "Your health"
        GLUCOSE -> "Your glucose"
        SLEEP -> "Sleep coach"
        LEMY -> "How much of me do you want?"
        REMINDERS -> "Check-ins and reminders"
        PERMISSIONS -> "A few permissions"
        DONE -> "You're all set, $name!"
    }
}

private fun lemyLine(s: SetupStep, name: String, focus: AppSetup.Focus?, age: Int?) = when (s) {
    SetupStep.HELLO -> "Right then, first things first. What should I call you?"
    SetupStep.ABOUT -> "Lovely to meet you, $name! These help me work out your calories properly."
    SetupStep.BODY -> "No judgement here, ever. This is just our starting line."
    SetupStep.DAY -> "Tell me how active a normal day is. Honest answers give the best numbers."
    SetupStep.FOCUS -> "Pick as many goals as you like. I'll set your calories, protein and exercise plan around them."
    SetupStep.HEALTH -> "This helps me show what's relevant to you, and hide what isn't. It's private to this phone."
    SetupStep.GLUCOSE -> if (focus == AppSetup.Focus.WEIGHT) "If you wear a sensor, I can show your sugars next to your meals. If not, just pick none." else "Let's get your sugars flowing in, so I can spot drops early."
    SetupStep.SLEEP -> "Good sleep makes everything easier, even saying no to snacks."
    SetupStep.LEMY -> "I can pop up in shopping apps, sit in your notifications and share tips. Your call!"
    SetupStep.REMINDERS -> "Pick the nudges that help, $name. I've marked the ones I'd choose for you."
    SetupStep.PERMISSIONS -> "Android needs your OK for a few things. I only use them for what's written here."
    SetupStep.DONE -> "We're a team now, $name. Small steps, big changes, and I'll be with you for every one of them."
}

private fun activityHint(a: ActivityLevel) = when (a) {
    ActivityLevel.MOSTLY_SITTING -> "Desk, sofa or driving most of the day"
    ActivityLevel.MIXED -> "Some sitting, some standing and walking about"
    ActivityLevel.ON_FEET -> "Shop floor, nursing, retail: on your feet a lot"
    ActivityLevel.MANUAL -> "Building, warehouse, physical work"
}

private fun rec(focus: AppSetup.Focus?, vararg forFocus: AppSetup.Focus) = if (focus != null && focus in forFocus) "  ★" else ""

/** Lemy's recommended reminders for this focus, in one tap. */
@Composable
private fun PicksCard(focus: AppSetup.Focus?, name: String) {
    val ctx = LocalContext.current
    var done by remember { mutableStateOf(false) }
    AppCard {
        CardTitle("★ ${uk.matty77o.leanline.lemy.LemyName.value}'s picks for you")
        Text(when (focus) {
            AppSetup.Focus.SUGAR_SLEEP -> "Mood check-ins, snack heads-up, 3 tips a day and falling-sugar warnings."
            AppSetup.Focus.BOTH -> "Mood check-ins, water, snack heads-up and 2 tips a day."
            else -> "Water, a quick move every hour, snack heads-up, mood check-ins and 2 tips a day."
        }, color = Muted)
        uk.matty77o.leanline.ui.SoftPillButton(enabled = !done, onClick = {
            uk.matty77o.leanline.mood.MoodCheck.setEnabled(ctx, true)
            uk.matty77o.leanline.remind.SnackAlerts.setEnabled(ctx, true)
            when (focus) {
                AppSetup.Focus.SUGAR_SLEEP -> { uk.matty77o.leanline.remind.LemyTipsReminder.setPerDay(ctx, 3); AppSetup.setFallingAlerts(ctx, true) }
                AppSetup.Focus.BOTH -> { uk.matty77o.leanline.remind.LemyTipsReminder.setPerDay(ctx, 2)
                    uk.matty77o.leanline.remind.WaterPrefs.save(ctx, uk.matty77o.leanline.remind.WaterPrefs.get(ctx).copy(remind = true)) }
                else -> { uk.matty77o.leanline.remind.LemyTipsReminder.setPerDay(ctx, 2); uk.matty77o.leanline.move.MoveReminder.setEnabled(ctx, true)
                    uk.matty77o.leanline.remind.WaterPrefs.save(ctx, uk.matty77o.leanline.remind.WaterPrefs.get(ctx).copy(remind = true)) }
            }
            done = true
        }) { ButtonText(if (done) "Done! Nice one, $name" else "Turn on ${uk.matty77o.leanline.lemy.LemyName.value}'s picks") }
        if (done) Text("Switches below update next time you open this page.", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

/** Lemy with a speech bubble. He pops out of his cave on the first and last pages. */
@Composable
private fun LemySays(mood: Mood, line: String, big: Boolean) {
    val reduced = uk.matty77o.leanline.ui.LocalReducedMotion.current
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 6.dp), verticalAlignment = Alignment.Bottom) {
        // First and last pages: he climbs out of his cave. In between: just Lemy, bouncing along with you.
        if (big) androidx.compose.ui.viewinterop.AndroidView(
            factory = { c -> LemyView(c).apply { cave = true; this.mood = mood; if (reduced) showInstantly() else emerge() } },
            update = { it.mood = mood },
            modifier = Modifier.wrapContentSize())
        else androidx.compose.ui.viewinterop.AndroidView(
            factory = { c -> LemyView(c).apply { cave = false; this.mood = mood; showInstantly() } },
            update = { it.mood = mood },
            modifier = Modifier.size(92.dp))
        val bubble = remember { Animatable(0f) }
        LaunchedEffect(line) { bubble.snapTo(0f); bubble.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
        Box(Modifier.weight(1f).padding(bottom = if (big) 40.dp else 24.dp)
            .graphicsLayer { scaleX = 0.6f + 0.4f * bubble.value; scaleY = 0.6f + 0.4f * bubble.value; alpha = bubble.value.coerceIn(0f, 1f)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f) }
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 6.dp))
            .background(Color(0xFFFFF3E0)).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(line, color = Color(0xFF3A2A1C), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Cards slide up and fade in one after another. */
@Composable
private fun Appear(index: Int, content: @Composable () -> Unit) {
    val reduced = uk.matty77o.leanline.ui.LocalReducedMotion.current
    val a = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) { kotlinx.coroutines.delay(90L * index.coerceAtMost(8)); a.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 220f)) } }
    Box(Modifier.graphicsLayer { alpha = a.value.coerceIn(0f, 1f); translationY = (1f - a.value) * 60f }) { content() }
}

/** A numbered how-to. */
@Composable
private fun Guide(steps: List<String>) {
    AppCard {
        CardTitle("How to")
        steps.forEachIndexed { i, s ->
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(26.dp).clip(androidx.compose.foundation.shape.CircleShape).background(OneUi.Blue.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", color = OneUi.Blue, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(12.dp)); Text(s, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun GuideLink(title: String, sub: String, onClick: () -> Unit) {
    AppCard(onClick = onClick, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(sub, color = Muted) }
            Text("›", fontSize = 28.sp, color = Muted)
        }
    }
}

@Composable
internal fun ToggleCardRow(title: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Switch(on, set)
    }
}

@Composable
private fun ToggleCard(title: String, detail: String, initial: Boolean, onChange: (Boolean) -> Unit) {
    var on by remember { mutableStateOf(initial) }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { CardTitle(title); Text(detail, color = Muted) }
            Switch(on, { on = it; onChange(it) })
        }
    }
}

/** Lemy lives in Android's accessibility settings, so it's a guided step. */
@Composable
private fun LemyCompanionStep() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(uk.matty77o.leanline.lemy.LemyPrefs.serviceOn(ctx)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) on = uk.matty77o.leanline.lemy.LemyPrefs.serviceOn(ctx) }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    if (on) AppCard { CardTitle("✅ ${uk.matty77o.leanline.lemy.LemyName.value} is on"); Text("${uk.matty77o.leanline.lemy.LemyP.Theyll} pop up in shopping and takeaway apps with lighter swaps.", color = Muted) }
    else {
        Guide(listOf("Tap Open accessibility settings", "Tap Installed apps (on Samsung), then Lemy", "Switch it on and tap Allow", "Come back here: this card turns green"))
        uk.matty77o.leanline.ui.TonalPillButton(onClick = { ctx.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
            shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { ButtonText("Open accessibility settings") }
    }
}

/** Notifications, step counting and location, each with a tick when allowed. */
@Composable
private fun PermissionsStep() {
    val ctx = LocalContext.current
    fun has(p: String) = androidx.core.content.ContextCompat.checkSelfPermission(ctx, p) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val items = buildList {
        if (android.os.Build.VERSION.SDK_INT >= 33) add(Triple(android.Manifest.permission.POST_NOTIFICATIONS, "Notifications", "For ${uk.matty77o.leanline.lemy.LemyName.value}, reminders, tips and mood check-ins"))
        if (android.os.Build.VERSION.SDK_INT >= 29) add(Triple(android.Manifest.permission.ACTIVITY_RECOGNITION, "Physical activity", "Counts steps for the hourly walk and mood check-ins"))
        add(Triple(android.Manifest.permission.ACCESS_FINE_LOCATION, "Precise location", "Only while tracking a walk outside (GPS walks and outdoor strolls)"))
    }
    var tick by remember { mutableIntStateOf(0) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { tick++ }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    AppCard {
        CardTitle("Allow these")
        items.forEach { (perm, title, why) ->
            val ok = remember(tick) { has(perm) }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(why, color = Muted, style = MaterialTheme.typography.bodySmall) }
                if (ok) Text("✅", fontSize = 22.sp) else uk.matty77o.leanline.ui.SoftPillButton(onClick = { launcher.launch(perm) }) { ButtonText("Allow") }
            }
        }
        val exact = remember(tick) { android.os.Build.VERSION.SDK_INT < 31 || ctx.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms() }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Alarms and reminders", style = MaterialTheme.typography.titleMedium); Text("So reminders arrive on time", color = Muted, style = MaterialTheme.typography.bodySmall) }
            if (exact) Text("✅", fontSize = 22.sp) else uk.matty77o.leanline.ui.SoftPillButton(onClick = {
                runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }) { ButtonText("Allow") }
        }
    }
}

@Composable
private fun Choice(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, shape = RoundedCornerShape(26.dp),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) OneUi.Blue else MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = if (selected) OneUi.Blue else MaterialTheme.colorScheme.onSurface)
            Text(detail, color = Muted)
        }
    }
}

/** Android only lets an app read another app's notification once you allow it in Settings. */
@Composable
fun CamApsAccessCard() {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(CamApsListener.accessGranted(ctx)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) granted = CamApsListener.accessGranted(ctx) }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    AppCard {
        CardTitle(if (granted) "✅ Reading CamAPS FX" else "Let Lemy read CamAPS FX")
        if (granted) {
            val last = CamApsListener.lastValue
            Text(last?.let { "Latest: ${"%.1f".format(it.mmol)} mmol/L ${it.arrow.orEmpty()}" } ?: "Waiting for CamAPS FX's next update (usually within 5 minutes).", color = Muted)
        } else {
            Text("Android asks you to allow notification access. Lemy only looks at CamAPS FX's ongoing glucose notification and keeps the readings on this phone.", color = Muted)
            uk.matty77o.leanline.ui.TonalPillButton(onClick = { ctx.startActivity(CamApsListener.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, shape = RoundedCornerShape(50)) { ButtonText("Open notification access") }
        }
    }
}

/** Your hypo treatment from your diabetes team. Lemy never makes up amounts; Lemy just reminds you of your plan. */
@Composable
fun HypoPlanCard() {
    val ctx = LocalContext.current
    val plan = remember { AppSetup.hypoPlan(ctx) }
    var fast by remember { mutableStateOf(plan?.fast.orEmpty()) }
    var slow by remember { mutableStateOf(plan?.slow.orEmpty()) }
    var alerts by remember { mutableStateOf(AppSetup.fallingAlerts(ctx)) }
    var saved by remember { mutableStateOf(false) }
    AppCard {
        CardTitle("Your hypo plan")
        Text("Type in what your diabetes team told you. When your sugar's dropping fast, ${uk.matty77o.leanline.lemy.LemyName.value} shows the fast-acting one; when it's drifting down, the slower one. ${uk.matty77o.leanline.lemy.LemyP.They} won't suggest amounts of ${uk.matty77o.leanline.lemy.LemyP.their} own.", color = Muted)
        TextFieldRow("Fast-acting (e.g. what and how much)", fast, { fast = it; saved = false })
        TextFieldRow("Slower-acting follow-up", slow, { slow = it; saved = false })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Warn me when sugar's falling", Modifier.weight(1f))
            Switch(alerts, { alerts = it; AppSetup.setFallingAlerts(ctx, it) })
        }
        var hypoLock by remember { mutableStateOf(uk.matty77o.leanline.data.HypoLock.enabled(ctx)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Hypo lock")
                uk.matty77o.leanline.ui.MoreText("While you're low and for 30 minutes after: no exercise lock, move alarm or walks, and chosen workout apps are blocked. Calories carry on as normal.")
            }
            Switch(hypoLock, { hypoLock = it; uk.matty77o.leanline.data.HypoLock.setEnabled(ctx, it) })
        }
        var tips by remember { mutableStateOf(uk.matty77o.leanline.glucose.GlucoseLemy.tipsOn(ctx)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${uk.matty77o.leanline.lemy.LemyName.value}'s glucose tips (rises after meals, steady readings)", Modifier.weight(1f))
            Switch(tips, { tips = it; uk.matty77o.leanline.glucose.GlucoseLemy.setTipsOn(ctx, it) })
        }
        var pop by remember { mutableStateOf(uk.matty77o.leanline.glucose.GlucoseLemy.popUp(ctx)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${uk.matty77o.leanline.lemy.LemyName.value} pops up over other apps for lows, drops and highs", Modifier.weight(1f))
            Switch(pop, { pop = it; uk.matty77o.leanline.glucose.GlucoseLemy.setPopUp(ctx, it) })
        }
        if (pop && !uk.matty77o.leanline.lemy.LemyService.running && !uk.matty77o.leanline.glucose.GlucoseLemy.canDrawOver(ctx)) {
            Text("To pop up over other apps, ${uk.matty77o.leanline.lemy.LemyName.value} needs \"Display over other apps\" (or ${uk.matty77o.leanline.lemy.LemyP.their} helper switched on in Me → ${uk.matty77o.leanline.lemy.LemyName.value}). Until then, lows and drops show as a full-screen alert.", color = Muted, style = MaterialTheme.typography.bodySmall)
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { ButtonText("Allow display over other apps") }
        }
        if (uk.matty77o.leanline.net.Nightscout.config(ctx) != null && AppSetup.source(ctx) != AppSetup.GlucoseSource.CAMAPS) {
            var follow by remember { mutableStateOf(uk.matty77o.leanline.glucose.GlucoseLemy.followNs(ctx)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Check Nightscout every 5 minutes in the background", Modifier.weight(1f))
                Switch(follow, { follow = it; uk.matty77o.leanline.glucose.GlucoseLemy.setFollowNs(ctx, it) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { AppSetup.saveHypoPlan(ctx, fast, slow); saved = true }) { ButtonText("Save plan") }
            if (saved) Text("Saved", color = OneUi.Green)
        }
    }
}

/** Set where you are now and where you want to be; both times move 15 minutes earlier each night. */
@Composable
fun SleepCoachSetupCard() {
    val ctx = LocalContext.current
    var plan by remember { mutableStateOf(SleepCoachPrefs.plan(ctx)) }
    var bed by remember { mutableIntStateOf(plan?.startBed?.let(SleepCoach::clock) ?: (1 * 60 + 30)) }
    var wake by remember { mutableIntStateOf(plan?.startWake?.let(SleepCoach::clock) ?: (11 * 60)) }
    var goalBed by remember { mutableIntStateOf(plan?.goalBed?.let(SleepCoach::clock) ?: (22 * 60 + 30)) }
    var goalWake by remember { mutableIntStateOf(plan?.goalWake?.let(SleepCoach::clock) ?: (7 * 60)) }
    AppCard {
        CardTitle("😴 Sleep coach")
        Text("Start from the times you actually sleep now. Each night ${uk.matty77o.leanline.lemy.LemyName.value} moves bedtime and wake-up 15 minutes earlier until you reach your goal. If you go to bed 30+ minutes late, ${uk.matty77o.leanline.lemy.LemyP.they} ${uk.matty77o.leanline.lemy.LemyP.v("hold", "holds")} the times for a night rather than pushing on.", color = Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { Text("Usual bedtime", style = MaterialTheme.typography.labelLarge); TimeChip(bed, "Bed") { bed = it } }
            Column(Modifier.weight(1f)) { Text("Usual wake-up", style = MaterialTheme.typography.labelLarge); TimeChip(wake, "Wake") { wake = it } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { Text("Goal bedtime", style = MaterialTheme.typography.labelLarge); TimeChip(goalBed, "Bed") { goalBed = it } }
            Column(Modifier.weight(1f)) { Text("Goal wake-up", style = MaterialTheme.typography.labelLarge); TimeChip(goalWake, "Wake") { goalWake = it } }
        }
        Row {
            uk.matty77o.leanline.ui.SoftPillButton(onClick = {
                val p = SleepCoach.start(bed, wake, goalBed, goalWake, Dates.today()); SleepCoachPrefs.save(ctx, p); plan = p
            }) { ButtonText(if (plan == null) "Start sleep coach" else "Restart from these times") }
            if (plan != null) uk.matty77o.leanline.ui.SoftPillButton(onClick = { SleepCoachPrefs.save(ctx, null); plan = null }) { ButtonText("Turn off") }
        }
        plan?.let { Text("Tonight: bed ${SleepCoach.hhmm(it.bed)}, up ${SleepCoach.hhmm(it.wake)}" + if (it.reachedGoal) " (goal reached)" else " · ${it.nightsToGo} nights to go", color = OneUi.Blue) }
    }
}

/** Today card for the sleep coach. */
@Composable
fun SleepCoachCard() {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    var plan by remember { mutableStateOf(SleepCoachPrefs.plan(ctx)) }
    LaunchedEffect(Unit) { plan = SleepCoachPrefs.refresh(ctx) }
    AppCard(onClick = { AppSetup.setWizardGoto(ctx, "SLEEP"); nav.push(Route.Setup) }) {
        CardTitle("😴 Sleep coach")
        val p = plan
        if (p == null) Text("Set your usual and goal bed times and ${uk.matty77o.leanline.lemy.LemyName.value} will bring them forward 15 minutes a night.", color = Muted)
        else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Bed tonight", color = Muted); Text(SleepCoach.hhmm(p.bed), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
                Column(Modifier.weight(1f)) { Text("Up tomorrow", color = Muted); Text(SleepCoach.hhmm(p.wake), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
            }
            Text(if (p.reachedGoal) "You're at your goal times. Keep them steady, weekends too." else "${p.nightsToGo} nights to your goal of ${SleepCoach.hhmm(p.goalBed)}–${SleepCoach.hhmm(p.goalWake)}", color = Muted)
            Spacer(Modifier.width(4.dp))
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { runCatching { ctx.startActivity(SleepCoachPrefs.alarmIntent(p.wake)) } }) { ButtonText("Set alarm for ${SleepCoach.hhmm(p.wake)}") }
        }
    }
}
