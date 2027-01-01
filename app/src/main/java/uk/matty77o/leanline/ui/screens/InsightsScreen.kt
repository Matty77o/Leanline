package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.StrengthEntity
import uk.matty77o.leanline.engine.ExercisePlanner
import uk.matty77o.leanline.engine.Recommender
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.ButtonText
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SectionLabel
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.TextFieldRow
import uk.matty77o.leanline.ui.toDoubleUk

/** All of Lemy's personal recommendations, each with the reason behind it. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun InsightsScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    var recs by remember { mutableStateOf<List<Recommender.Rec>?>(null) }
    val dash by vm.dashboard.collectAsState()
    LaunchedEffect(dash?.targets) { recs = runCatching { vm.insights() }.getOrDefault(emptyList()) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var patterns by remember { mutableStateOf<List<uk.matty77o.leanline.engine.Patterns.Pattern>?>(null) }
    LaunchedEffect(Unit) { patterns = runCatching { uk.matty77o.leanline.insights.LemyInsights.snapshot(ctx, force = true).patterns }.getOrDefault(emptyList()) }
    var learnedNotes by remember { mutableStateOf<List<AppViewModel.LearnedNote>?>(null) }
    LaunchedEffect(dash != null) { if (dash != null) learnedNotes = runCatching { vm.learned() }.getOrDefault(emptyList()) }
    var auto by remember { mutableStateOf(uk.matty77o.leanline.insights.LemyInsights.autoShow(ctx)) }
    var notify by remember { mutableStateOf(uk.matty77o.leanline.insights.LemyInsights.notify(ctx)) }
    SubPage("${uk.matty77o.leanline.lemy.LemyName.value}'s insights", { nav.pop() }, "Patterns and tips from your own food, movement, sleep, weight and mood") {
        val ln = learnedNotes
        if (!ln.isNullOrEmpty()) {
            item { Text("Learned on your phone", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp, top = 12.dp)) }
            ln.forEach { n -> item(key = "learn_" + n.id) { AppCard {
                Text("${n.emoji} ${n.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(n.body, style = MaterialTheme.typography.bodyMedium, color = Muted)
            } } }
            item { Note("Worked out on your phone from your own diary, weigh-ins, steps and sleep. No AI, and nothing is sent anywhere.", Modifier.padding(horizontal = 24.dp)) }
        }
        item { Text("Patterns in your data", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp, top = 12.dp)) }
        val ps = patterns
        if (ps == null) item { Note("Looking through the last 4 weeks…", Modifier.padding(horizontal = 24.dp)) }
        else if (ps.isEmpty()) item { AppCard { Text("No clear patterns yet. I need a couple of weeks of logging (food, plus sleep, steps or mood) to compare days fairly.", color = Muted) } }
        else ps.forEach { p -> item(key = "pat_" + p.id) { AppCard {
            Text("🔍 " + p.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(p.detail, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.padding(top = 6.dp)) { Text("→ ", color = OneUi.Blue, fontWeight = FontWeight.Bold); Text(p.tip, style = MaterialTheme.typography.bodyMedium) }
        } } }
        item { Text("Suggestions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp, top = 12.dp)) }
        val r = recs
        if (r == null) item { Note("Working it out…", Modifier.padding(horizontal = 24.dp)) }
        else if (r.isEmpty()) item { AppCard { Text("Nothing to flag right now. Keep logging and I'll spot patterns as they appear.", color = Muted) } }
        else r.forEach { rec -> item(key = rec.id) { InsightCard(rec) } }
        item {
            AppCard {
                Text("🎬 ${uk.matty77o.leanline.lemy.LemyName.value}'s stories", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Short tours of your data: one in the morning, one in the evening, and a detailed one every Sunday that you can save as a PDF.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    listOf(uk.matty77o.leanline.engine.LemyStory.Kind.MORNING to "🌅 Morning", uk.matty77o.leanline.engine.LemyStory.Kind.EVENING to "🌙 Evening", uk.matty77o.leanline.engine.LemyStory.Kind.WEEK to "📅 Your week") .plus(listOfNotNull(uk.matty77o.leanline.insights.LemyInsights.wrappedYear()?.let { uk.matty77o.leanline.engine.LemyStory.Kind.YEAR to "🎁 $it Wrapped" })).forEach { (k, l) ->
                        uk.matty77o.leanline.ui.TonalPillButton(onClick = { ctx.startActivity(uk.matty77o.leanline.insights.StoryActivity.intent(ctx, k)) }) { Text(l) }
                    }
                }
                ToggleCardRow("Play automatically once each morning and evening", auto) { auto = it; uk.matty77o.leanline.insights.LemyInsights.setAutoShow(ctx, it) }
                ToggleCardRow("Notify me when a story is ready", notify) { notify = it; uk.matty77o.leanline.insights.LemyInsights.setNotify(ctx, it) }
            }
        }
        item { AppCard(onClick = { nav.push(Route.Health) }) { Text("Update your goals and health", style = MaterialTheme.typography.titleMedium); Text("Insights change with your answers.", color = Muted) } }
        item { Note("Patterns compare your own days and show what tends to go together, not what causes what. General nutrition and fitness guidance, not medical advice. Lemy never suggests insulin or medication changes.", Modifier.padding(horizontal = 24.dp)) }
    }
}

@Composable
fun InsightCard(rec: Recommender.Rec, compact: Boolean = false) {
    AppCard {
        Text(rec.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Why: ${rec.why}", style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(top = 4.dp))
        (if (compact) rec.actions.take(1) else rec.actions).forEach { a ->
            Row(Modifier.padding(top = 6.dp)) { Text("→ ", color = OneUi.Blue, fontWeight = FontWeight.Bold); Text(a, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** Today: the top insight, with a link to the rest. */
@Composable
fun InsightsPreview(vm: AppViewModel) {
    val nav = LocalNav.current
    var recs by remember { mutableStateOf<List<Recommender.Rec>>(emptyList()) }
    val dash by vm.dashboard.collectAsState()
    LaunchedEffect(dash?.day) { recs = runCatching { vm.insights() }.getOrDefault(emptyList()) }
    // Don't repeat the same "no deficit" reminder every day; show it only when there's nothing more useful.
    val top = recs.filter { it.id != "maint_no_deficit" || recs.size == 1 }.firstOrNull() ?: return
    Column {
        InsightCard(top, compact = true)
        if (recs.size > 1) uk.matty77o.leanline.ui.SoftPillButton(onClick = { nav.push(Route.Insights) }, modifier = Modifier.padding(start = 16.dp)) { ButtonText("All ${recs.size} insights") }
    }
}

/** Exercise plan from your goals, equipment and health, plus a quick strength log with weekly sets per muscle group. */
@Composable
fun StrengthScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val profile by vm.profile.collectAsState()
    val p = profile ?: return
    val h = p.healthProfile()
    val plan = remember(p.health, p.typicalSteps) { ExercisePlanner.plan(h, p.usesInsulin, p.typicalSteps) }
    val logFlow = remember { vm.strengthLog() }
    val log by logFlow.collectAsState(emptyList())
    var adding by remember { mutableStateOf<ExercisePlanner.Item?>(null) }
    val weekFrom = Dates.today() - 6
    val sets = ExercisePlanner.weeklySets(log.filter { it.epochDay >= weekFrom }.map { it.muscleGroup to it.sets })

    SubPage(plan.headline, { nav.pop() }, plan.why) {
        item { SectionLabel("Your week") }
        plan.days.forEachIndexed { i, d ->
            item(key = "day$i") {
                AppCard(padding = 18.dp) {
                    Text("Day ${i + 1} · ${d.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (d.rest) Muted else MaterialTheme.colorScheme.onSurface)
                    d.items.forEach { it ->
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(it.name, style = MaterialTheme.typography.bodyLarge); Text(it.prescription, style = MaterialTheme.typography.bodySmall, color = Muted) }
                            if (it.group != null) uk.matty77o.leanline.ui.SoftPillButton(onClick = { adding = it }) { ButtonText("Log") }
                        }
                    }
                }
            }
        }
        if (log.isNotEmpty() || plan.days.any { d -> d.items.any { it.group != null } }) {
            item { SectionLabel("Sets this week") }
            item {
                AppCard {
                    ExercisePlanner.Group.entries.forEach { g ->
                        val n = sets[g] ?: 0
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(g.label, Modifier.weight(1f))
                            androidx.compose.foundation.layout.Box(Modifier.width(110.dp)) { uk.matty77o.leanline.ui.Bar((n / 20.0).coerceIn(0.0, 1.0), if (n >= 10) OneUi.Green else OneUi.Blue, height = 8.dp) }
                            Spacer(Modifier.width(10.dp)); Text("$n", fontWeight = FontWeight.SemiBold, modifier = Modifier.width(28.dp))
                        }
                    }
                    Note("Aim for about 10–20 hard sets per muscle group each week.")
                }
            }
            // Strength progress: best estimated one-rep max per exercise, now vs 4+ weeks ago.
            val byEx = log.filter { it.weightKg > 0 }.groupBy { it.exercise }
            if (byEx.isNotEmpty()) item {
                AppCard {
                    CardTitle("Strength progress")
                    byEx.forEach { (ex, l) ->
                        val best = l.maxOf { ExercisePlanner.e1rm(it.weightKg, it.reps) }
                        val old = l.filter { it.epochDay <= Dates.today() - 28 }.maxOfOrNull { ExercisePlanner.e1rm(it.weightKg, it.reps) }
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Text(ex, Modifier.weight(1f)); Text("${uk.matty77o.leanline.ui.f1(best)} kg" + (old?.let { " (${if (best >= it) "+" else ""}${uk.matty77o.leanline.ui.f1(best - it)})" } ?: ""), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Note("Estimated one-rep max (Epley formula) from your logged sets: an estimate, not a test.")
                }
            }
            if (log.isNotEmpty()) item {
                AppCard {
                    CardTitle("Recent sets")
                    log.take(12).forEach { s -> androidx.compose.runtime.key(s.id) {
                        uk.matty77o.leanline.ui.SwipeRow(onRemove = { vm.deleteStrengthWithUndo(s) }) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${Dates.uk(s.epochDay).substring(0, 5)}  ${s.exercise}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text("${s.sets}×${s.reps}" + if (s.weightKg > 0) " @ ${uk.matty77o.leanline.ui.f1(s.weightKg)} kg" else "", style = MaterialTheme.typography.bodyMedium)
                        }
                        }
                    } }
                }
            }
        }
        item { SectionLabel("Weekly targets") }
        item { AppCard { plan.weeklyTargets.forEach { Text("• $it", modifier = Modifier.padding(vertical = 3.dp)) } } }
        item { SectionLabel("How to progress") }
        item { AppCard { plan.progression.forEach { Text("• $it", modifier = Modifier.padding(vertical = 3.dp)) } } }
        if (plan.modifications.isNotEmpty()) { item { SectionLabel("Adapted for you") }; item { AppCard { plan.modifications.forEach { Text("• $it", modifier = Modifier.padding(vertical = 3.dp)) } } } }
        item { SectionLabel("Staying safe") }
        item { AppCard { plan.safety.forEach { Text("• $it", modifier = Modifier.padding(vertical = 3.dp)) } } }
        item { AppCard(onClick = { nav.push(Route.Health) }) { Text("Change goals, equipment or days", style = MaterialTheme.typography.titleMedium); Text("The plan rebuilds from your answers.", color = Muted) } }
    }
    adding?.let { item -> LogSetsDialog(item, onDismiss = { adding = null }) { s -> vm.addStrength(s); adding = null } }
}

@Composable
private fun LogSetsDialog(item: ExercisePlanner.Item, onDismiss: () -> Unit, onSave: (StrengthEntity) -> Unit) {
    var sets by remember { mutableStateOf("3") }
    var reps by remember { mutableStateOf("10") }
    var kg by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(item.name) }
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onDismiss, title = { Text("Log ${item.group?.label?.lowercase() ?: "sets"}") },
        text = {
            Column {
                TextFieldRow("Exercise", name, { name = it })
                Row { NumField("Sets", sets, { sets = it }, Modifier.weight(1f), decimal = false); Spacer(Modifier.width(8.dp)); NumField("Reps", reps, { reps = it }, Modifier.weight(1f), decimal = false) }
                NumField("Weight (blank for bodyweight)", kg, { kg = it }, suffix = "kg")
            }
        },
        confirmButton = {
            uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = sets.toIntOrNull()?.let { it in 1..20 } == true && reps.toIntOrNull()?.let { it in 1..100 } == true && name.isNotBlank(), onClick = {
                onSave(StrengthEntity(epochDay = Dates.today(), exercise = name.trim(), muscleGroup = item.group?.name ?: "CORE", sets = sets.toInt(), reps = reps.toInt(),
                    weightKg = kg.toDoubleUk() ?: 0.0, minuteOfDay = Dates.nowMinute()))
            }) { Text("Save") }
        }, dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDismiss) { Text("Cancel") } })
}
