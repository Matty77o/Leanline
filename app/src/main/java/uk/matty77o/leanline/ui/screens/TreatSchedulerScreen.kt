package uk.matty77o.leanline.ui.screens

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.engine.TreatScheduler
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.f0
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val LIKE_OPTIONS = listOf(ExerciseType.WALKING, ExerciseType.CYCLING, ExerciseType.SWIMMING, ExerciseType.DANCING, ExerciseType.RUNNING,
    ExerciseType.HOME_WORKOUT, ExerciseType.WEIGHTS, ExerciseType.ELLIPTICAL, ExerciseType.ROWING)

private fun saveWants(ctx: Context, l: List<TreatScheduler.Want>) = ctx.getSharedPreferences("treats", Context.MODE_PRIVATE).edit()
    .putString("wants", JSONArray(l.map { JSONObject().put("name", it.name).put("kcal", it.kcal).put("day", it.day ?: -1).put("times", it.times) }).toString()).apply()
private fun loadWants(ctx: Context): List<TreatScheduler.Want> = runCatching {
    JSONArray(ctx.getSharedPreferences("treats", Context.MODE_PRIVATE).getString("wants", "[]")).let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { o ->
        TreatScheduler.Want(o.getString("name"), o.getDouble("kcal"), o.getInt("day").takeIf { it >= 0 }, o.optInt("times", 1)) } } }
}.getOrDefault(emptyList())

/**
 * Meal & exercise scheduler: put in the foods you want this week with their calories, and Lemy fits them in with
 * exercise you like (within safe limits), borrowing a little from other days only if needed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TreatSchedulerScreen(vm: AppViewModel, m: DashboardModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("treats", Context.MODE_PRIVATE) }
    val wants = remember { mutableStateListOf<TreatScheduler.Want>().apply { addAll(loadWants(ctx)) } }
    var likes by remember { mutableStateOf(prefs.getStringSet("likes", null)?.mapNotNull { runCatching { ExerciseType.valueOf(it) }.getOrNull() }?.toSet()
        ?: setOf(ExerciseType.WALKING)) }
    var adding by remember { mutableStateOf(false) }
    var pasting by remember { mutableStateOf(false) }
    var plan by remember { mutableStateOf<TreatScheduler.Plan?>(null) }
    val today = LocalDate.ofEpochDay(uk.matty77o.leanline.data.Dates.today())
    val dayNames = (0 until 7).map { today.plusDays(it.toLong()) }
    val quiet = remember { uk.matty77o.leanline.lemy.CalorieQuiet.on(ctx) }
    val gate = remember { uk.matty77o.leanline.data.ExerciseGate.blocked(ctx) }
    fun persist() = saveWants(ctx, wants.toList()).also { plan = null }

    SubPage("Meal & exercise scheduler", { nav.pop() }, "Have the foods you want and still lose weight", look = uk.matty77o.leanline.ui.Tools.MealExercise) {
        if (quiet) {
            item { AppCard { Text("This is paused for 48 hours after a seizure. Eat what you need; nothing has to be balanced out.", style = MaterialTheme.typography.bodyLarge) } }
            return@SubPage
        }
        item {
            AppCard {
                CardTitle("Foods you want in the next 7 days")
                if (wants.isEmpty()) Text("Add the takeaways, treats or meals you're looking forward to, with their calories.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                wants.forEachIndexed { i, w -> androidx.compose.runtime.key(w.name, i) {
                    uk.matty77o.leanline.ui.SwipeRow(onRemove = { wants.removeAt(i); persist() }) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(w.name, style = MaterialTheme.typography.bodyLarge)
                            Text((w.day?.let { dayNames[it].format(DateTimeFormatter.ofPattern("EEEE", Locale.UK)) } ?: "Any day") +
                                (if (w.times > 1) " · ${w.times} times" else ""), style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Text(if (w.kcal > 0) "${f0(w.kcal)} kcal" else "add kcal", color = if (w.kcal > 0) Muted else OneUi.Red, style = MaterialTheme.typography.bodyMedium)
                    }
                    }
                } }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    uk.matty77o.leanline.ui.PillButton(onClick = { adding = true }, modifier = Modifier.weight(1f)) { Text("Add a food") }
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = { pasting = true }, modifier = Modifier.weight(1f)) { Text("Type a list") }
                }
            }
        }
        item {
            AppCard {
                CardTitle("Exercise you like")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LIKE_OPTIONS.forEach { t -> FilterChip(t in likes, { likes = if (t in likes) likes - t else likes + t
                        prefs.edit().putStringSet("likes", likes.map { it.name }.toSet()).apply(); plan = null }, label = { Text(t.label) }) }
                }
                uk.matty77o.leanline.ui.MoreText("Up to ${TreatScheduler.MAX_MIN_DAY} minutes a day and ${TreatScheduler.MAX_MIN_WEEK / 60} hours a week, so it stays safe. If that isn't enough, other days give up a little (never below proper meals).", modifier = Modifier.padding(top = 6.dp))
                if (gate) Text("Exercise is paused ${uk.matty77o.leanline.data.ExerciseGate.reason(ctx)}, so the plan won't add any for now.",
                    style = MaterialTheme.typography.bodySmall, color = OneUi.Red, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            uk.matty77o.leanline.ui.PillButton(onClick = {
                plan = TreatScheduler.plan(wants.filter { it.kcal > 0 }, m.baseKcal, m.targets.maintenanceKcal, m.latestKg,
                    LIKE_OPTIONS.filter { it in likes }, exerciseAllowed = !gate, moveFirst = true)
            }, enabled = wants.any { it.kcal > 0 } && m.baseKcal > 0, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("Make my schedule") }
        }
        plan?.let { p ->
            item {
                AppCard {
                    CardTitle(if (p.fits) "It all fits ✓" else "Not quite all of it fits")
                    Text(when {
                        p.weeklyDeficit > 0 -> "You'd still be about ${String.format(Locale.UK, "%.1f", p.kgThisWeek)} kg down by the end of the 7 days" +
                            (if (p.exerciseMinutes > 0) ", with ${p.exerciseMinutes} minutes of exercise." else ".")
                        else -> "As it stands you'd likely be up about ${String.format(Locale.UK, "%.1f", -p.kgThisWeek)} kg this week."
                    }, style = MaterialTheme.typography.bodyLarge)
                    if (!p.fits) TreatScheduler.suggestions(p).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }
                }
            }
            p.days.forEach { d ->
                item {
                    AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(dayNames[d.index].format(DateTimeFormatter.ofPattern("EEEE d MMM", Locale.UK)), style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text("${f0(d.eaten)} kcal", style = MaterialTheme.typography.labelLarge, color = Muted)
                        }
                        d.treats.forEach { t -> Text("🍕  ${t.name} · ${f0(t.kcal)} kcal", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }
                        Text("🍽️  Meals and snacks: ${f0(d.mealsKcal)} kcal" + if (d.mealsKcal < m.baseKcal - 20 && d.treats.isEmpty()) " (a little less today to make room)" else "",
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                        d.exercise?.let { e -> Text("🏃  ${e.minutes} min ${e.type.label.lowercase()} (about ${f0(e.kcal)} kcal)", style = MaterialTheme.typography.bodyMedium,
                            color = OneUi.Blue, modifier = Modifier.padding(top = 4.dp)) }
                        if (d.over > 1) Text("About ${f0(d.over)} kcal over that couldn't be balanced safely.", style = MaterialTheme.typography.bodySmall, color = OneUi.Red, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            item {
                Note("Exercise calories are estimates for your weight (moderate effort, above what you'd burn resting). Food calories are what you entered." +
                    (if (m.profile.glucoseRelevant()) " Check your glucose before and after exercise and carry hypo treatment." else ""),
                    Modifier.padding(horizontal = 24.dp))
            }
        }
    }

    if (adding) AddWantDialog(ctx, dayNames, { adding = false }) { wants += it; persist() }
    if (pasting) {
        var text by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var err by remember { mutableStateOf<String?>(null) }
        val hasWorker = remember { uk.matty77o.leanline.net.FoodPhoto.configured(ctx) }
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { pasting = false }, title = { Text("Type your list") },
            text = { Column {
                uk.matty77o.leanline.ui.MoreText("For example: \"Big Mac on Saturday, Chinese takeaway Friday, doughnut 3 times, pizza 1,600 kcal\". Your AI reads it into a list; calories come from what you write or official menus, otherwise you add them.")
                androidx.compose.material3.TextField(text, { text = it }, minLines = 3, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                if (!hasWorker) Text("Turn on AI in Me → AI photos and ideas to use this.", color = OneUi.Red, style = MaterialTheme.typography.bodySmall)
                err?.let { Text(it, color = OneUi.Red, style = MaterialTheme.typography.bodySmall) }
            } },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = hasWorker && text.isNotBlank() && !busy, onClick = { busy = true; scope.launch {
                runCatching { uk.matty77o.leanline.net.FoodPhoto.parseFoods(ctx, text) }.onSuccess { list ->
                    val menu = uk.matty77o.leanline.lemy.LemyChains.all(ctx).flatMap { it.items }
                    list.forEach { f ->
                        val k = f.kcal?.toDouble() ?: menu.firstOrNull { it.name.equals(f.name, true) }?.kcal?.toDouble() ?: 0.0
                        val day = f.day?.let { wd -> (0 until 7).first { dayNames[it].dayOfWeek.value - 1 == wd } }
                        wants += TreatScheduler.Want(f.name, k, day, f.times)
                    }
                    persist(); pasting = false
                }.onFailure { err = it.message ?: "Couldn't read that" }
                busy = false
            } }) { Text(if (busy) "Reading…" else "Add them") } },
            dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { pasting = false }) { Text("Cancel") } })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddWantDialog(ctx: Context, dayNames: List<LocalDate>, onClose: () -> Unit, onAdd: (TreatScheduler.Want) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var day by remember { mutableStateOf<Int?>(null) }
    var times by remember { mutableStateOf(1) }
    val menu = remember { uk.matty77o.leanline.lemy.LemyChains.all(ctx).flatMap { c -> c.items.map { c.name to it } } }
    val hits = if (name.length >= 3) menu.filter { it.second.name.contains(name, true) || "${it.first} ${it.second.name}".contains(name, true) }.take(5) else emptyList()
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onClose, title = { Text("Add a food") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            androidx.compose.material3.TextField(name, { name = it }, label = { Text("What is it?") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            hits.forEach { (chain, it) -> Text("$chain · ${it.name} · ${it.kcal} kcal", style = MaterialTheme.typography.bodySmall, color = OneUi.Blue,
                modifier = Modifier.fillMaxWidth().clickable { name = it.name; kcal = it.kcal.toString() }.padding(vertical = 6.dp)) }
            androidx.compose.material3.TextField(kcal, { v -> kcal = v.filter { it.isDigit() }.take(5) }, label = { Text("Calories") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth().padding(top = 6.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            Text("When?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(day == null, { day = null }, label = { Text("Any day") })
                dayNames.forEachIndexed { i, d -> FilterChip(day == i, { day = i }, label = { Text(d.format(DateTimeFormatter.ofPattern("EEE", Locale.UK))) }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Text("How many times", modifier = Modifier.weight(1f))
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { times = (times - 1).coerceAtLeast(1) }) { Text("−") }
                Text("$times"); uk.matty77o.leanline.ui.SoftPillButton(onClick = { times = (times + 1).coerceAtMost(7) }) { Text("+") }
            }
            Spacer(Modifier.width(1.dp))
        } },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = name.isNotBlank() && (kcal.toIntOrNull() ?: 0) > 0, onClick = {
            onAdd(TreatScheduler.Want(name.trim(), kcal.toDouble(), if (times > 1) null else day, times)); onClose() }) { Text("Add") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onClose) { Text("Cancel") } })
}

