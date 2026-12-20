package uk.matty77o.leanline.ui.screens

import android.content.Intent
import androidx.compose.animation.togetherWith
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

/** First-run setup (and from Me): a step-by-step wizard that covers every setting in one go. */
@Composable
fun SetupScreen(startStep: Int = 0) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    var focus by remember { mutableStateOf(AppSetup.focus(ctx).takeIf { AppSetup.done(ctx) }) }
    var source by remember { mutableStateOf(AppSetup.source(ctx).takeIf { AppSetup.done(ctx) }) }
    var step by remember { mutableIntStateOf(startStep) }
    val steps = SetupStep.entries
    val cur = steps[step]
    fun finish() { AppSetup.save(ctx, focus ?: AppSetup.Focus.WEIGHT, source ?: AppSetup.GlucoseSource.NONE); nav.pop() }
    val canNext = when (cur) { SetupStep.YOU -> focus != null; SetupStep.GLUCOSE -> source != null; else -> true }

    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        // Progress
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Step ${step + 1} of ${steps.size}", color = Muted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            if (cur != SetupStep.DONE) TextButton(onClick = { finish() }) { ButtonText(if (AppSetup.done(ctx)) "Close" else "Skip setup") }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            steps.forEachIndexed { i, _ ->
                Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp))
                    .background(if (i <= step) OneUi.Blue else MaterialTheme.colorScheme.surfaceVariant))
            }
        }
        androidx.compose.animation.AnimatedContent(step, modifier = Modifier.weight(1f), label = "setup",
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (androidx.compose.animation.slideInHorizontally { it * dir / 3 } + androidx.compose.animation.fadeIn()) togetherWith
                    (androidx.compose.animation.slideOutHorizontally { -it * dir / 3 } + androidx.compose.animation.fadeOut())
            }) { i ->
            val st = steps[i]
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp)) {
                        Text(st.emoji, fontSize = 44.sp)
                        Text(st.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(st.subtitle, color = Muted, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                when (st) {
                    SetupStep.WELCOME -> {
                        listOf("🍽️" to "Log food fast with UK barcodes and official chain calories",
                            "🐆" to "Lemy, your leopard cub, nudges you towards lighter choices",
                            "🩸" to "Glucose from Nightscout or CamAPS FX, alongside your meals",
                            "😴" to "A sleep coach, mood check-ins and tips at the right times",
                            "🩺" to "A detailed report for your GP or diabetes team").forEach { (e, t) ->
                            item { Row(Modifier.padding(horizontal = 24.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(e, fontSize = 26.sp); Spacer(Modifier.width(14.dp)); Text(t, style = MaterialTheme.typography.bodyLarge) } }
                        }
                        item { Note("Takes about 2 minutes. You can change anything later from Me → Focus and setup.", Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) }
                    }
                    SetupStep.YOU -> {
                        item { NameField() }
                        item { Text("What's your main focus?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp)) }
                        AppSetup.Focus.entries.forEach { f -> item { Choice(f.title, f.detail, focus == f) { focus = f } } }
                        item { GuideLink("Goal weight and daily calories", "Set in Goals and plan") { nav.push(Route.Goals) } }
                    }
                    SetupStep.GLUCOSE -> {
                        AppSetup.GlucoseSource.entries.forEach { s -> item { Choice(s.title, s.detail, source == s) { source = s } } }
                        if (source == AppSetup.GlucoseSource.CAMAPS) {
                            item { Guide(listOf("Tap Open notification access below", "Find Leanline in the list and switch it on", "Tap Allow, then come back here")) }
                            item { CamApsAccessCard() }
                        }
                        if (source == AppSetup.GlucoseSource.NIGHTSCOUT) {
                            item { Guide(listOf("Open Connections", "Paste your Nightscout address (https://…)", "Add your read token if your site needs one, then tap Test")) }
                            item { GuideLink("Connect Nightscout", "Opens Connections") { nav.push(Route.Connections) } }
                        }
                        if (source != null && source != AppSetup.GlucoseSource.NONE) item { HypoPlanCard() }
                    }
                    SetupStep.SLEEP -> {
                        item { SleepCoachSetupCard() }
                        item { Note(if (focus == AppSetup.Focus.WEIGHT) "Optional. Good sleep makes it easier to manage hunger. Skip if your sleep's already sorted."
                            else "Recommended for your focus. The card shows on Today from 9pm.", Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
                    }
                    SetupStep.LEMY -> {
                        item { LemyCompanionStep() }
                        item { ToggleCard("🐆 Ask Lemy in the notification tray", "A quiet notification. Tap it when a craving hits and Lemy pops out over any app.",
                            AskLemy.enabled(ctx)) { AskLemy.setEnabled(ctx, it) } }
                        item { LemyTipsSettingsCard() }
                        item { GuideLink("Exercise lock and more Lemy options", "Opens Lemy's page") { nav.push(Route.Lemy) } }
                    }
                    SetupStep.REMINDERS -> {
                        item { MoodSettingsCard() }
                        item { ToggleCard("💧 Water reminders", "A nudge every couple of hours from 9am to 9pm until you hit your water goal.",
                            uk.matty77o.leanline.remind.WaterPrefs.get(ctx).remind) { on ->
                            uk.matty77o.leanline.remind.WaterPrefs.save(ctx, uk.matty77o.leanline.remind.WaterPrefs.get(ctx).copy(remind = on)) } }
                        item { ToggleCard("🚶 100 steps every hour", "From when you get up until 10pm. A loud alarm keeps going until you've walked 100 steps.",
                            uk.matty77o.leanline.move.MoveReminder.enabled(ctx)) { uk.matty77o.leanline.move.MoveReminder.setEnabled(ctx, it) } }
                        item { ToggleCard("📣 Daily pep talk", "A full-screen pep talk late morning that you read out loud.",
                            uk.matty77o.leanline.motivate.PepTalkPrefs.enabled(ctx)) { uk.matty77o.leanline.motivate.PepTalkPrefs.setEnabled(ctx, it) } }
                        item { ToggleCard("🍫 Snack heads-up", "A warning just before the times you usually snack.",
                            uk.matty77o.leanline.remind.SnackAlerts.enabled(ctx)) { uk.matty77o.leanline.remind.SnackAlerts.setEnabled(ctx, it) } }
                        item { GuideLink("Fine-tune times", "Opens all reminders") { nav.push(Route.Reminders) } }
                    }
                    SetupStep.PERMISSIONS -> {
                        item { PermissionsStep() }
                        item { GuideLink("Health Connect (steps, sleep, workouts)", "Opens Connections") { nav.push(Route.Connections) } }
                    }
                    SetupStep.DONE -> {
                        item {
                            AppCard {
                                CardTitle("Your setup")
                                listOf("Focus" to (focus?.title ?: "Lose weight and get fit"),
                                    "Glucose" to (source?.title ?: "None"),
                                    "Sleep coach" to (SleepCoachPrefs.plan(ctx)?.let { "On, tonight ${SleepCoach.hhmm(it.bed)}" } ?: "Off"),
                                    "Ask Lemy" to if (AskLemy.enabled(ctx)) "On" else "Off",
                                    "Mood check-ins" to if (uk.matty77o.leanline.mood.MoodCheck.enabled(ctx)) "10am, 3pm, 10pm" else "Off",
                                    "Lemy Tips" to "${uk.matty77o.leanline.remind.LemyTipsReminder.perDay(ctx)} a day").forEach { (k, v) ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Text(k, Modifier.weight(1f), color = Muted); Text(v, fontWeight = FontWeight.SemiBold) }
                                }
                            }
                        }
                        item { Note("Tip: add food with the round + button. Lemy, reminders and this setup are all on the Me tab.", Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
                    }
                }
            }
        }
        // Back / Next
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 0) androidx.compose.material3.OutlinedButton(onClick = { step-- }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(54.dp)) { ButtonText("Back") }
            Button(enabled = canNext, onClick = { if (cur == SetupStep.DONE) finish() else step++ }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(54.dp)) {
                ButtonText(when (cur) { SetupStep.WELCOME -> "Let's go"; SetupStep.DONE -> "Start using Leanline"; else -> "Next" })
            }
        }
    }
}

private enum class SetupStep(val emoji: String, val title: String, val subtitle: String) {
    WELCOME("👋", "Welcome to Leanline", "Let's set it up around you, all in one go."),
    YOU("🎯", "About you", "Your name for reports, and what you want most from the app."),
    GLUCOSE("🩸", "Glucose", "Where your sugar readings come from, if you use a monitor."),
    SLEEP("😴", "Sleep coach", "Bring your bedtime and wake-up earlier, 15 minutes a night."),
    LEMY("🐆", "Lemy", "Your leopard cub coach: how much of him you want."),
    REMINDERS("⏰", "Check-ins and reminders", "Pick the nudges that help. Turn any off later."),
    PERMISSIONS("🔐", "Permissions", "What Android needs you to allow for these to work."),
    DONE("🎉", "All set!", "Here's how Leanline is set up for you.")
}

@Composable
private fun NameField() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("me", android.content.Context.MODE_PRIVATE) }
    var name by remember { mutableStateOf(prefs.getString("name", "").orEmpty()) }
    AppCard {
        CardTitle("Your name")
        TextFieldRow("Name (shown on your doctor's report)", name, { name = it; prefs.edit().putString("name", it.trim()).apply() })
    }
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
    if (on) AppCard { CardTitle("✅ Lemy is on"); Text("He'll pop up in shopping and takeaway apps with lighter swaps.", color = Muted) }
    else {
        Guide(listOf("Tap Open accessibility settings", "Tap Installed apps (on Samsung), then Leanline", "Switch it on and tap Allow", "Come back here: this card turns green"))
        FilledTonalButton(onClick = { ctx.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
            shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { ButtonText("Open accessibility settings") }
    }
}

/** Notifications, step counting and location, each with a tick when allowed. */
@Composable
private fun PermissionsStep() {
    val ctx = LocalContext.current
    fun has(p: String) = androidx.core.content.ContextCompat.checkSelfPermission(ctx, p) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val items = buildList {
        if (android.os.Build.VERSION.SDK_INT >= 33) add(Triple(android.Manifest.permission.POST_NOTIFICATIONS, "Notifications", "For Lemy, reminders, tips and mood check-ins"))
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
                if (ok) Text("✅", fontSize = 22.sp) else TextButton(onClick = { launcher.launch(perm) }) { ButtonText("Allow") }
            }
        }
        val exact = remember(tick) { android.os.Build.VERSION.SDK_INT < 31 || ctx.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms() }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Alarms and reminders", style = MaterialTheme.typography.titleMedium); Text("So reminders arrive on time", color = Muted, style = MaterialTheme.typography.bodySmall) }
            if (exact) Text("✅", fontSize = 22.sp) else TextButton(onClick = {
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
        CardTitle(if (granted) "✅ Reading CamAPS FX" else "Let Leanline read CamAPS FX")
        if (granted) {
            val last = CamApsListener.lastValue
            Text(last?.let { "Latest: ${"%.1f".format(it.mmol)} mmol/L ${it.arrow.orEmpty()}" } ?: "Waiting for CamAPS FX's next update (usually within 5 minutes).", color = Muted)
        } else {
            Text("Android asks you to allow notification access. Leanline only looks at CamAPS FX's ongoing glucose notification and keeps the readings on this phone.", color = Muted)
            FilledTonalButton(onClick = { ctx.startActivity(CamApsListener.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, shape = RoundedCornerShape(50)) { ButtonText("Open notification access") }
        }
    }
}

/** Your hypo treatment from your diabetes team. Leanline never makes up amounts; Lemy just reminds you of your plan. */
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
        Text("Type in what your diabetes team told you. When your sugar's dropping fast, Lemy shows the fast-acting one; when it's drifting down, the slower one. He won't suggest amounts of his own.", color = Muted)
        TextFieldRow("Fast-acting (e.g. what and how much)", fast, { fast = it; saved = false })
        TextFieldRow("Slower-acting follow-up", slow, { slow = it; saved = false })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Warn me when sugar's falling", Modifier.weight(1f))
            Switch(alerts, { alerts = it; AppSetup.setFallingAlerts(ctx, it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { AppSetup.saveHypoPlan(ctx, fast, slow); saved = true }) { ButtonText("Save plan") }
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
        Text("Start from the times you actually sleep now. Each night Lemy moves bedtime and wake-up 15 minutes earlier until you reach your goal. If you go to bed 30+ minutes late, he holds the times for a night rather than pushing on.", color = Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { Text("Usual bedtime", style = MaterialTheme.typography.labelLarge); TimeChip(bed, "Bed") { bed = it } }
            Column(Modifier.weight(1f)) { Text("Usual wake-up", style = MaterialTheme.typography.labelLarge); TimeChip(wake, "Wake") { wake = it } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { Text("Goal bedtime", style = MaterialTheme.typography.labelLarge); TimeChip(goalBed, "Bed") { goalBed = it } }
            Column(Modifier.weight(1f)) { Text("Goal wake-up", style = MaterialTheme.typography.labelLarge); TimeChip(goalWake, "Wake") { goalWake = it } }
        }
        Row {
            TextButton(onClick = {
                val p = SleepCoach.start(bed, wake, goalBed, goalWake, Dates.today()); SleepCoachPrefs.save(ctx, p); plan = p
            }) { ButtonText(if (plan == null) "Start sleep coach" else "Restart from these times") }
            if (plan != null) TextButton(onClick = { SleepCoachPrefs.save(ctx, null); plan = null }) { ButtonText("Turn off") }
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
    AppCard(onClick = { nav.push(Route.Setup) }) {
        CardTitle("😴 Sleep coach")
        val p = plan
        if (p == null) Text("Set your usual and goal bed times and Lemy will bring them forward 15 minutes a night.", color = Muted)
        else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Bed tonight", color = Muted); Text(SleepCoach.hhmm(p.bed), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
                Column(Modifier.weight(1f)) { Text("Up tomorrow", color = Muted); Text(SleepCoach.hhmm(p.wake), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
            }
            Text(if (p.reachedGoal) "You're at your goal times. Keep them steady, weekends too." else "${p.nightsToGo} nights to your goal of ${SleepCoach.hhmm(p.goalBed)}–${SleepCoach.hhmm(p.goalWake)}", color = Muted)
            Spacer(Modifier.width(4.dp))
            TextButton(onClick = { runCatching { ctx.startActivity(SleepCoachPrefs.alarmIntent(p.wake)) } }) { ButtonText("Set alarm for ${SleepCoach.hhmm(p.wake)}") }
        }
    }
}
