package uk.matty77o.leanline.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.MealPlanEntity
import uk.matty77o.leanline.engine.Achievements
import uk.matty77o.leanline.engine.PlanParse
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.Bar
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.toDoubleUk
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

// ---------------------------------------------------------------- achievements

/** Small summary for the Progress page. */
@Composable
fun AchievementsCard(vm: AppViewModel) {
    val nav = LocalNav.current
    var data by remember { mutableStateOf<Pair<List<Achievements.Badge>, Map<String, Achievements.Streak>>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { vm.achievements() }.onSuccess { data = it }.onFailure { failed = true } }
    val (badges, streaks) = data ?: return
    AppCard(onClick = { nav.push(Route.Achievements) }) {
        CardTitle("Achievements", "${badges.count { it.earned }} of ${badges.size}")
        val log = streaks["Logging"]
        Text("📒 ${log?.current ?: 0}-day logging streak" + (log?.let { if (it.best > it.current) " · best ${it.best}" else "" } ?: ""),
            style = MaterialTheme.typography.titleMedium)
        val recent = badges.filter { it.earned }.takeLast(5)
        if (recent.isNotEmpty()) Text(recent.joinToString("  ") { it.emoji }, fontSize = 28.sp, modifier = Modifier.padding(top = 8.dp))
        badges.filter { !it.earned }.maxByOrNull { it.progress }?.let { b ->
            Text("Next up: ${b.title}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            Bar(b.progress, OneUi.Blue)
        }
    }
}

@Composable
fun AchievementsScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    var data by remember { mutableStateOf<Pair<List<Achievements.Badge>, Map<String, Achievements.Streak>>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { vm.achievements() }.onSuccess { data = it }.onFailure { failed = true } }
    SubPage("Achievements", { nav.pop() }, "Worked out from your diary") {
        // Badges and streaks are worked out from your whole diary when the page opens, which takes a moment.
        val d = data ?: run {
            item {
                if (failed) uk.matty77o.leanline.ui.EmptyState("🏅", "Couldn't work these out", "Something went wrong reading your diary. Go back and open Achievements again.")
                else AppCard { uk.matty77o.leanline.ui.SkeletonRows(4) }
            }
            return@SubPage
        }
        item {
            AppCard {
                CardTitle("Streaks")
                d.second.forEach { (name, s) -> KeyValue(name, "${s.current} days", "Best: ${s.best} days", if (s.current > 0) OneUi.Green else Muted) }
            }
        }
        item {
            AppCard {
                CardTitle("Badges", "${d.first.count { it.earned }} earned")
                d.first.sortedWith(compareBy({ !it.earned }, { -it.progress })).forEach { b ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (b.earned) b.emoji else "🔒", fontSize = 26.sp, modifier = Modifier.padding(end = 12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(b.title, style = MaterialTheme.typography.bodyLarge, fontWeight = if (b.earned) FontWeight.SemiBold else FontWeight.Normal)
                            Text(b.detail, style = MaterialTheme.typography.bodySmall, color = Muted)
                            if (!b.earned) Bar(b.progress, OneUi.Blue, height = 6.dp)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- meal plan

private fun slotLabel(meal: String) = PlanParse.MealSlot.entries.firstOrNull { it.name == meal }?.label ?: meal

@Composable
fun MealPlanScreen(vm: AppViewModel, m: DashboardModel) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val start by vm.planWeekStart.collectAsState()
    val plan by vm.planWeek.collectAsState()
    var busy by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<AppViewModel.PlanImportResult?>(null) }
    var editing by remember { mutableStateOf<MealPlanEntity?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = "Reading your plan…"
            scope.launch {
                result = runCatching { vm.importPlan(uri, start) }.onFailure { vm.message.value = "Couldn't read that file: ${it.message}" }.getOrNull()
                busy = null
            }
        }
    }
    val target = m.baseKcal
    val weekLabel = LocalDate.ofEpochDay(start).let { "${it.dayOfMonth} ${it.month.getDisplayName(TextStyle.SHORT, Locale.UK)}" }

    SubPage("Meal plan", { nav.pop() }, "Week of $weekLabel", look = uk.matty77o.leanline.ui.Tools.MealPlan) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { vm.planWeekStart.value = start - 7 }, modifier = Modifier.weight(1f)) { uk.matty77o.leanline.ui.ButtonText("‹ Last") }
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { vm.planWeekStart.value = LocalDate.ofEpochDay(Dates.today()).with(java.time.DayOfWeek.MONDAY).toEpochDay() },
                    modifier = Modifier.weight(1f)) { uk.matty77o.leanline.ui.ButtonText("This week") }
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { vm.planWeekStart.value = start + 7 }, modifier = Modifier.weight(1f)) { uk.matty77o.leanline.ui.ButtonText("Next ›") }
            }
        }
        item {
            AppCard {
                CardTitle("Import your plan")
                Text("Upload your meal plan and/or shopping list as a PDF, web page (HTML) or CSV. Planned meals go on their days with a calorie estimate, and shopping items go on your shopping list. Recipe-style plans (a day heading, then Ingredients and Method) add just the meal name, estimated from its ingredients.",
                    style = MaterialTheme.typography.bodyMedium)
                uk.matty77o.leanline.ui.PillButton(onClick = { picker.launch(arrayOf("application/pdf", "text/html", "text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel")) },
                    enabled = busy == null, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text(busy ?: "Choose a file") }
                Text("Making the plan somewhere else? Share what you've got first, so it only lists what you need to buy.",
                    style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                PantryShareButtons(vm)
                Note("Read on the phone: PDFs are read with on-device text recognition. Estimates use your own past portions first, then your saved foods, then UK food data (CoFID). Nothing is made up: anything it can't estimate is left for you to fill in.")
                if (plan.any { it.source == "Imported" }) uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.clearImported(start) }) { uk.matty77o.leanline.ui.ButtonText("Remove imported meals from this week") }
                result?.let { r ->
                    Text("Found ${r.dishes} planned dishes (${r.estimated} estimated) and ${r.shopping} shopping items" +
                        (if (r.alreadyGot > 0) ". ${r.alreadyGot} left off the list because you've already got them." else "."), style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp))
                    if (r.dishes == 0 && r.shopping == 0) Note("Nothing recognised. Day names (Monday…) and meal names (Breakfast, Lunch, Dinner, Snacks) help me find the plan; a \"Shopping list\" heading helps with the list.")
                }
            }
        }
        // The week: each day's planned meals against your target, and what's left.
        val plannedWeek = plan.sumOf { it.kcal ?: 0.0 }
        vm.basketFor(start)?.let { (basket, matched, items) ->
            item {
                AppCard {
                    CardTitle("Your shopping, in calories")
                    KeyValue("Basket (estimated)", "${f0(basket)} kcal", "$matched of $items items with a pack size I could match")
                    KeyValue("Used by planned meals", "${f0(plannedWeek)} kcal")
                    val rest = basket - plannedWeek
                    KeyValue(if (rest >= 0) "Remainder" else "Short by", "${f0(kotlin.math.abs(rest))} kcal",
                        if (rest >= 0) "Food bought but not in a planned meal: snacks, drinks, extras, or stock for next week (about ${f0(rest / target)} days of your target)."
                        else "Your planned meals need more than the basket holds; you've probably got some in already.",
                        if (rest > target * 3) OneUi.Orange else OneUi.Green)
                    Note("Rough guide: whole packs, from UK food data. Items without a pack size (or not food) aren't counted.")
                }
            }
        }
        (0..6).forEach { i ->
            val day = start + i
            val items = plan.filter { it.epochDay == day }
            item {
                AppCard {
                    val planned = items.sumOf { it.kcal ?: 0.0 }
                    // Plans carry carbs, fat and protein, so those can lead when they're the big ring.
                    val fxPl = uk.matty77o.leanline.ui.focusNutrient()?.takeIf { it == uk.matty77o.leanline.engine.TodayRings.Metric.CARBS || it == uk.matty77o.leanline.engine.TodayRings.Metric.FAT || it == uk.matty77o.leanline.engine.TodayRings.Metric.PROTEIN }
                    fun fOf(p: MealPlanEntity) = when (fxPl) { uk.matty77o.leanline.engine.TodayRings.Metric.CARBS -> p.carbs; uk.matty77o.leanline.engine.TodayRings.Metric.FAT -> p.fat; uk.matty77o.leanline.engine.TodayRings.Metric.PROTEIN -> p.protein; else -> null }
                    val left = target - planned
                    CardTitle(Dates.friendly(day) + if (day == Dates.today()) " (today)" else "", if (items.isEmpty()) null else (fxPl?.let { f -> uk.matty77o.leanline.engine.TodayRings.foodText(f, items.sumOf { fOf(it) ?: 0.0 }) + " · " } ?: "") + "${f0(planned)} kcal")
                    PlanParse.MealSlot.entries.forEach { slot ->
                        items.filter { it.meal == slot.name }.forEach { p ->
                            Row(Modifier.fillMaxWidth().clickable { editing = p }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${slot.label}: ${p.name}", style = MaterialTheme.typography.bodyLarge)
                                    Text(p.note, style = MaterialTheme.typography.bodySmall, color = Muted)
                                }
                                Text(fOf(p)?.let { uk.matty77o.leanline.engine.TodayRings.foodText(fxPl!!, it) } ?: p.kcal?.let { f0(it) } ?: "?", style = MaterialTheme.typography.titleMedium, color = if (p.kcal == null) OneUi.Orange else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    if (items.isNotEmpty()) Text(
                        if (left >= 0) "About ${f0(left)} kcal left for snacks and drinks" else "About ${f0(-left)} kcal over your target: maybe swap something lighter",
                        style = MaterialTheme.typography.bodyMedium, color = if (left >= 0) OneUi.Green else OneUi.Orange, modifier = Modifier.padding(top = 6.dp))
                    uk.matty77o.leanline.ui.SoftPillButton(onClick = { editing = MealPlanEntity(epochDay = day, meal = "DINNER", name = "") }) { Text("+ Add a meal") }
                }
            }
        }
        item {
            uk.matty77o.leanline.ui.OutlinePillButton(onClick = { nav.push(Route.Shopping) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("Open shopping list") }
        }
    }

    editing?.let { p ->
        var name by remember(p.id, p.epochDay) { mutableStateOf(p.name) }
        var slot by remember(p.id, p.epochDay) { mutableStateOf(PlanParse.MealSlot.entries.indexOfFirst { it.name == p.meal }.coerceAtLeast(0)) }
        var kcal by remember(p.id, p.epochDay) { mutableStateOf(p.kcal?.let { f0(it).replace(",", "") } ?: "") }
        var note by remember(p.id, p.epochDay) { mutableStateOf(p.note) }
        var est by remember(p.id, p.epochDay) { mutableStateOf<AppViewModel.Estimate?>(null) }
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { editing = null }, title = { Text(if (p.id == 0L) "Add a planned meal" else "Planned meal") },
            text = {
                Column {
                    PillRow(listOf("Brekkie", "Lunch", "Dinner", "Snacks"), slot) { slot = it }
                    androidx.compose.material3.TextField(name, { name = it }, label = { Text("What (e.g. chicken stir fry, 2 slices toast)") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                    NumField("Calories", kcal, { kcal = it }, suffix = "kcal", decimal = false)
                    uk.matty77o.leanline.ui.SoftPillButton(onClick = {
                        scope.launch {
                            est = vm.estimateDish(name, PlanParse.MealSlot.entries[slot])
                            est?.let { kcal = f0(it.n.kcal).replace(",", ""); note = it.note } ?: run { vm.message.value = "Couldn't estimate that one: type the calories in" }
                        }
                    }, enabled = name.length >= 3) { Text("Estimate it for me") }
                    if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            },
            confirmButton = {
                uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = {
                    if (name.isBlank()) return@DialogPill
                    val k = kcal.toDoubleUk()
                    val manual = est == null && k != p.kcal
                    vm.savePlan(p.copy(name = name.trim(), meal = PlanParse.MealSlot.entries[slot].name, kcal = k,
                        grams = est?.grams ?: p.grams, protein = est?.n?.protein ?: if (manual) null else p.protein,
                        carbs = est?.n?.carbs ?: if (manual) null else p.carbs, fat = est?.n?.fat ?: if (manual) null else p.fat,
                        note = if (manual && k != null) "Your figure" else note))
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    if (p.id != 0L && p.kcal != null && p.epochDay <= Dates.today()) uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { vm.logPlanned(p); editing = null }, modifier = Modifier.weight(1f)) { Text("Log as eaten") }
                    if (p.id != 0L) uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { vm.deletePlan(p); editing = null }, modifier = Modifier.weight(1f)) { Text("Delete") }
                }
            })
    }
}
