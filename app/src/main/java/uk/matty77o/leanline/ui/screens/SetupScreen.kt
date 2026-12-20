package uk.matty77o.leanline.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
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

/** First-run setup (and from Me): what you want Leanline to focus on and where your glucose comes from. */
@Composable
fun SetupScreen() {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    var focus by remember { mutableStateOf(AppSetup.focus(ctx).takeIf { AppSetup.done(ctx) }) }
    var source by remember { mutableStateOf(AppSetup.source(ctx).takeIf { AppSetup.done(ctx) }) }
    var askLemy by remember { mutableStateOf(AskLemy.enabled(ctx)) }

    SubPage("Set up Leanline", { nav.pop() }, "A few choices so the app fits you. Change them any time from Me.") {
        item { Text("1  What's your main focus?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 24.dp)) }
        AppSetup.Focus.entries.forEach { f -> item { Choice(f.title, f.detail, focus == f) { focus = f } } }
        item { Text("2  Where does your glucose come from?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp)) }
        AppSetup.GlucoseSource.entries.forEach { s -> item { Choice(s.title, s.detail, source == s) { source = s } } }
        if (source == AppSetup.GlucoseSource.CAMAPS) item { CamApsAccessCard() }
        if (source == AppSetup.GlucoseSource.CAMAPS || source == AppSetup.GlucoseSource.NIGHTSCOUT) item { HypoPlanCard() }
        if (source == AppSetup.GlucoseSource.NIGHTSCOUT) item {
            AppCard(onClick = { nav.push(Route.Connections) }) { CardTitle("Connect Nightscout"); Text("Add your Nightscout address and token in Connections.", color = Muted) }
        }
        if (focus != null && focus != AppSetup.Focus.WEIGHT) item { SleepCoachSetupCard() }
        item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        CardTitle("🐆 Ask Lemy in the notification tray")
                        Text("A quiet notification that stays there. Tap it when a craving hits and Lemy pops out over any app.", color = Muted)
                    }
                    Switch(askLemy, { askLemy = it; AskLemy.setEnabled(ctx, it) })
                }
            }
        }
        item {
            Button(enabled = focus != null && source != null, onClick = { AppSetup.save(ctx, focus!!, source!!); nav.pop() },
                shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) { ButtonText("Done") }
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
