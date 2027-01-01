package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.FoodLogEntity
import uk.matty77o.leanline.engine.LemyPoints
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.net.LemyPointsCloud
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Pill
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.mealForNow

/** The colour for a recipe's points per portion: green under 6, amber to 12, red above. */
fun lpColour(p: Double) = when { p < 6 -> OneUi.Green; p < 12 -> OneUi.Amber; else -> OneUi.Red }

/** A round LemyPoints badge. */
@Composable
fun LpBadge(points: Double, kcal: Double = 100.0, big: Boolean = false) {
    Box(Modifier.size(if (big) 76.dp else 48.dp).clip(CircleShape).background(lpColour(points).copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${LemyPoints.shown(points, kcal)}", fontWeight = FontWeight.Bold, fontSize = if (big) 28.sp else 18.sp, color = lpColour(points))
            Text("LP", fontSize = if (big) 12.sp else 10.sp, color = lpColour(points), fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Today's LemyPoints, for the Today screen and the top of LemyPoints. */
@Composable
fun LemyPointsToday(vm: AppViewModel, logs: List<FoodLogEntity>, targetKcal: Double, onOpen: (() -> Unit)? = null) {
    val profile by vm.profile.collectAsState()
    val pts = logs.sumOf { LemyPoints.of(it.nutrients()) }
    val kcal = logs.sumOf { it.kcal }
    val safe = if (profile?.sex == "MALE") 1500.0 else 1200.0
    val guide = LemyPoints.dayGuide(targetKcal)
    val verdict = LemyPoints.dayVerdict(pts, kcal, safe)
    AppCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("LemyPoints today", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("${f0(pts)} LP · aim to stay under about ${f0(guide)}", style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            val c = when (verdict) { LemyPoints.Verdict.GREAT -> OneUi.Green; LemyPoints.Verdict.GOOD -> OneUi.Amber
                LemyPoints.Verdict.HIGH -> OneUi.Red; else -> OneUi.Blue }
            Box(Modifier.size(56.dp).clip(CircleShape).background(c.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Text(f0(pts), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = c)
            }
        }
        val line = when {
            logs.isEmpty() -> "Lower points for the same calories means more filling food. Log something to start."
            verdict == LemyPoints.Verdict.EAT_ENOUGH && Dates.nowMinute() > 17 * 60 -> "You're under ${f0(safe)} kcal so far. Eat enough first: a day under your safe minimum isn't a win."
            verdict == LemyPoints.Verdict.EAT_ENOUGH -> "The day's still going. Fewer points for your calories is the goal, not fewer calories than is safe."
            verdict == LemyPoints.Verdict.GREAT -> "Great choices: ${f1(pts / kcal * 100)} LP per 100 kcal. Very filling for the calories."
            verdict == LemyPoints.Verdict.GOOD -> "Good: ${f1(pts / kcal * 100)} LP per 100 kcal. Swapping one snack for a lower-points one helps most."
            else -> "${f1(pts / kcal * 100)} LP per 100 kcal today. Lower-points recipes are in LemyPoints."
        }
        Text(line, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
    }
}

private val MEALS = listOf("all" to "All", "breakfast" to "Breakfast", "lunch" to "Lunch", "dinner" to "Dinner", "snack" to "Snack")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LemyPointsScreen(vm: AppViewModel, m: uk.matty77o.leanline.ui.DashboardModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val logs by vm.todayLogsState.collectAsState()
    var tab by remember { mutableIntStateOf(1) }
    var meal by remember { mutableStateOf("all") }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(LemyPointsCloud.Sort.LOWEST) }
    var community by remember { mutableStateOf<List<LemyPointsCloud.Recipe>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var builtIn by remember { mutableStateOf<List<LemyPointsCloud.Recipe>>(emptyList()) }
    var mine by remember { mutableStateOf<List<LemyPointsCloud.Recipe>?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val available = remember { LemyPointsCloud.available(ctx) }
    val myRecipes by vm.recipeList.collectAsState()
    var sharing by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) { builtIn = runCatching { vm.lemyPointsBuiltIn() }.getOrDefault(emptyList()) }
    LaunchedEffect(tab, meal, query, sort, refresh) {
        if (!available) return@LaunchedEffect
        if (tab == 1) {
            community = null; error = null
            kotlinx.coroutines.delay(if (query.isNotBlank()) 400 else 0)
            withContext(Dispatchers.IO) { runCatching { LemyPointsCloud.list(ctx, query, meal.takeIf { it != "all" }, sort) } }
                .onSuccess { community = it }.onFailure { error = LemyPointsCloud.friendly(it) }
        }
        if (tab == 2) withContext(Dispatchers.IO) { runCatching { LemyPointsCloud.list(ctx, mineOnly = true, sort = LemyPointsCloud.Sort.NEWEST) } }
            .onSuccess { mine = it }.onFailure { mine = emptyList(); error = LemyPointsCloud.friendly(it) }
    }

    SubPage("LemyPoints", { nav.pop() }, "Fewer points, more filling") {
        item { LemyPointsToday(vm, logs, m.targets.kcal) }
        item {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                PillRow(listOf("Lemy's", "Everyone's", "Yours"), tab) { tab = it }
            }
        }
        if (tab != 2) item {
            FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MEALS.forEach { (k, l) -> Pill(l, meal == k) { meal = k } }
            }
        }
        when (tab) {
            0 -> {
                val shown = builtIn.filter { meal == "all" || it.meal == meal }
                item { Note("${shown.size} of Lemy's own recipes, fewest points first. Nutrition from UK food data (CoFID).", Modifier.padding(horizontal = 24.dp)) }
                shown.forEach { r -> item(key = r.uid) { RecipeRow(r) { nav.push(Route.LemyPointsRecipe(r, community = false)) } } }
            }
            1 -> {
                if (!available) item { uk.matty77o.leanline.ui.EmptyState("🌍", "Everyone's recipes aren't in this copy",
                    "Sharing and browsing recipes needs the official Lemy app from the website or Google Play.") }
                else {
                    item {
                        TextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Search recipes or people") },
                            singleLine = true, shape = RoundedCornerShape(28.dp), colors = uk.matty77o.leanline.ui.filledFieldColors())
                    }
                    item {
                        FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LemyPointsCloud.Sort.entries.forEach { s -> Pill(s.label, sort == s) { sort = s } }
                        }
                    }
                    val list = community
                    when {
                        error != null -> item { AppCard { Text(error!!, color = OneUi.Red); uk.matty77o.leanline.ui.TonalPillButton(onClick = { refresh++ }, modifier = Modifier.padding(top = 8.dp)) { Text("Try again") } } }
                        list == null -> item { AppCard { Text("Getting recipes…", style = MaterialTheme.typography.titleMedium) } }
                        list.isEmpty() -> item { uk.matty77o.leanline.ui.EmptyState("🥄", if (query.isBlank()) "No recipes here yet" else "Nothing for “$query”",
                            "Be the first: share one of your recipes from the Yours tab.") }
                        else -> list.forEach { r -> item(key = r.uid) { RecipeRow(r) { nav.push(Route.LemyPointsRecipe(r, community = true)) } } }
                    }
                }
            }
            else -> {
                item { CardTitleRow("Your recipes", "share one for everyone") }
                if (myRecipes.isEmpty()) item { uk.matty77o.leanline.ui.EmptyState("📝", "No recipes yet", "Make one from Add food → New recipe, then share it here.") }
                myRecipes.forEach { r -> item(key = "my_${r.id}") {
                    AppCard(onClick = { nav.push(Route.RecipeEditor(r.id)) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.name, style = MaterialTheme.typography.titleMedium)
                                Text("Tap to edit", style = MaterialTheme.typography.bodySmall, color = Muted)
                            }
                            if (available) uk.matty77o.leanline.ui.TonalPillButton(onClick = { sharing = r.id }) { Text("Share") }
                        }
                    }
                } }
                if (available) {
                    item { CardTitleRow("Shared by you", null) }
                    val list = mine
                    if (list == null) item { Note("Checking…", Modifier.padding(horizontal = 24.dp)) }
                    else if (list.isEmpty()) item { Note("Nothing shared yet.", Modifier.padding(horizontal = 24.dp)) }
                    else list.forEach { r -> item(key = "up_" + r.uid) { RecipeRow(r) { nav.push(Route.LemyPointsRecipe(r, community = true)) } } }
                }
            }
        }
        item { HowPointsWork() }
    }

    sharing?.let { id -> ShareDialog(vm, id, onDone = { msg -> sharing = null; msg?.let { vm.message.value = it }; refresh++ }) }
}

@Composable
private fun CardTitleRow(title: String, sub: String?) {
    Column(Modifier.padding(start = 24.dp, top = 14.dp, end = 24.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
    }
}

@Composable
private fun RecipeRow(r: LemyPointsCloud.Recipe, onClick: () -> Unit) {
    val n = r.perPortion
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LpBadge(r.points, n.kcal)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(r.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Text(listOfNotNull(r.cuisine.takeIf { it.isNotBlank() }, if (r.minutes > 0) "${r.minutes} min" else null, "${f0(n.kcal)} kcal a portion")
                    .joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Muted)
                if (r.author != "Lemy") Text("by ${r.author}" + (if (r.likes > 0) " · ♥ ${r.likes}" else "") + (if (r.uses > 0) " · cooked ${r.uses}×" else "") +
                    (if (r.mine) " · yours" else ""), style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
    }
}

@Composable
private fun HowPointsWork() {
    AppCard {
        CardTitle("How LemyPoints work")
        Text("Every 33 kcal is a point. Saturated fat, sugar and salt add points; protein and fibre, which keep you fuller, take some off " +
            "(never all of them). So two meals with the same calories can score very differently. Fewer points means more filling food for the calories.",
            style = MaterialTheme.typography.bodyMedium, color = Muted)
        Note("The goal is fewer points within your calories, never fewer calories than is safe. Points come from the nutrition of each ingredient; nothing is guessed.")
    }
}

/** A LemyPoints recipe: points, what makes them, ingredients, method, and log or save it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LemyPointsRecipeScreen(vm: AppViewModel, route: Route.LemyPointsRecipe) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val r = route.recipe
    val n = r.perPortion
    val b = LemyPoints.breakdown(n)
    var mealIx by remember { mutableIntStateOf(Meal.entries.indexOf(mealForNow())) }
    var liked by remember { mutableStateOf(LemyPointsCloud.likedHere(ctx, r.uid)) }
    var busy by remember { mutableStateOf(false) }
    var confirmReport by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    fun cloud(action: suspend () -> String) { busy = true; scope.launch {
        val msg = runCatching { withContext(Dispatchers.IO) { action() } }.getOrElse { LemyPointsCloud.friendly(it) }
        busy = false; vm.message.value = msg } }

    SubPage(r.name, { nav.pop() }, if (r.author == "Lemy") "One of Lemy's recipes" else "by ${r.author}") {
        item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LpBadge(r.points, n.kcal, big = true)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${LemyPoints.shown(r.points, n.kcal)} LemyPoints a portion", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("${f0(n.kcal)} kcal · makes ${r.portions}" + (if (r.minutes > 0) " · ${r.minutes} min" else ""), style = MaterialTheme.typography.bodyMedium, color = Muted)
                    }
                }
                Spacer(Modifier.height(12.dp))
                KeyValue("From calories", "+${f1(b.energy)}")
                if (b.satFat >= 0.05) KeyValue("Saturated fat (${f1(n.satFat)} g)", "+${f1(b.satFat)}")
                if (b.sugars >= 0.05) KeyValue("Sugars (${f1(n.sugars)} g)", "+${f1(b.sugars)}")
                if (b.salt >= 0.05) KeyValue("Salt (${f1(n.salt)} g)", "+${f1(b.salt)}")
                if (b.protein >= 0.05) KeyValue("Protein (${f1(n.protein)} g)", "−${f1(b.protein)}", valueColor = OneUi.Green)
                if (b.fibre >= 0.05) KeyValue("Fibre (${f1(n.fibre)} g)", "−${f1(b.fibre)}", valueColor = OneUi.Green)
                LemyPoints.biggestExtra(b)?.let { Note("Most of the extra points come from the $it.") }
            }
        }
        item {
            AppCard {
                CardTitle("Log a portion")
                PillRow(Meal.entries.map { it.label }, mealIx) { mealIx = it }
                uk.matty77o.leanline.ui.PillButton(onClick = { vm.logLemyPointsPortion(r, Meal.entries[mealIx], route.community); nav.pop() },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Log 1 portion to ${Meal.entries[mealIx].label.lowercase()}") }
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { scope.launch { val id = vm.saveLemyPointsRecipe(r); vm.message.value = "Saved to your recipes"; nav.push(Route.RecipeEditor(id)) } },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Save to my recipes") }
            }
        }
        item {
            AppCard {
                CardTitle("Ingredients", "for ${r.portions} portion${if (r.portions == 1) "" else "s"}")
                r.ingredients.forEach { i ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(i.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text("${f0(i.grams)} g", style = MaterialTheme.typography.bodyLarge, color = Muted)
                    }
                }
            }
        }
        if (r.steps.isNotEmpty()) item {
            AppCard {
                CardTitle("Method")
                r.steps.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 4.dp)) }
            }
        }
        if (route.community) item {
            AppCard {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uk.matty77o.leanline.ui.TonalPillButton(onClick = { cloud { if (LemyPointsCloud.vote(ctx, r.uid, "like")) { LemyPointsCloud.markLiked(ctx, r.uid); liked = true; "Liked" } else { liked = true; "You've already liked this one" } } },
                        enabled = !liked && !busy) { Text(if (liked) "♥ Liked" else "♡ Like") }
                    if (r.mine) uk.matty77o.leanline.ui.OutlinePillButton(onClick = { confirmDelete = true }, enabled = !busy) { Text("Delete my upload", color = OneUi.Red) }
                    else uk.matty77o.leanline.ui.OutlinePillButton(onClick = { confirmReport = true }, enabled = !busy) { Text("Report") }
                }
                Note("Shared by someone using Lemy. Points and nutrition are worked out again on your phone from the ingredients.")
            }
        }
    }
    if (confirmReport) uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { confirmReport = false }, title = { Text("Report this recipe?") },
        text = { Text("For rude, unsafe or spam recipes. After a few reports it's hidden for everyone.") },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { confirmReport = false; cloud { LemyPointsCloud.vote(ctx, r.uid, "report"); "Thanks, it's been reported" } }) { Text("Report") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { confirmReport = false }) { Text("Cancel") } })
    if (confirmDelete) uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete your upload?") },
        text = { Text("It's removed for everyone. Your own copy in your recipes stays.") },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { confirmDelete = false; cloud { if (LemyPointsCloud.delete(ctx, r.uid)) "Deleted" else "It was already gone" }; nav.pop() }) { Text("Delete") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { confirmDelete = false }) { Text("Cancel") } })
}

/** Shares one of your recipes: says exactly what's sent, and asks before sending. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareDialog(vm: AppViewModel, recipeId: Long, onDone: (String?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var nick by remember { mutableStateOf(LemyPointsCloud.nickname(ctx)) }
    var cuisine by remember { mutableStateOf("English") }
    var meal by remember { mutableStateOf("dinner") }
    var minutes by remember { mutableStateOf("30") }
    var method by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val cuisines = uk.matty77o.leanline.data.WorldRecipes.CUISINES + listOf("Other")
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { if (!busy) onDone(null) }, title = { Text("Share with everyone") },
        text = {
            Column {
                Text("Shared: the recipe's name, portions, ingredients with their nutrition, your method and a nickname. Nothing from your diary or health, and no account. You can delete it at any time.",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
                TextField(nick, { nick = it.take(30) }, label = { Text("Nickname shown") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    colors = uk.matty77o.leanline.ui.filledFieldColors())
                Text("Cuisine", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cuisines.forEach { c -> Pill(c, cuisine == c) { cuisine = c } }
                }
                Text("Best for", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MEALS.drop(1).forEach { (k, l) -> Pill(l, meal == k) { meal = k } }
                }
                TextField(minutes, { minutes = it.filter(Char::isDigit).take(3) }, label = { Text("Minutes to make") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp), colors = uk.matty77o.leanline.ui.filledFieldColors())
                TextField(method, { method = it.take(3000) }, label = { Text("Method (one step per line, optional)") }, minLines = 3,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp), colors = uk.matty77o.leanline.ui.filledFieldColors())
                err?.let { Text(it, color = OneUi.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = {
            busy = true; err = null
            scope.launch {
                LemyPointsCloud.setNickname(ctx, nick)
                val r = vm.lemyPointsFromMine(recipeId, cuisine, meal, minutes.toIntOrNull() ?: 0, method.lines().map { it.trim() }.filter { it.isNotBlank() }, nick)
                if (r == null) { busy = false; err = "Couldn't find that recipe."; return@launch }
                runCatching { withContext(Dispatchers.IO) { LemyPointsCloud.upload(ctx, r) } }
                    .onSuccess { busy = false; onDone("Shared ${r.name} (${LemyPoints.label(r.points, r.perPortion.kcal)} a portion)") }
                    .onFailure { busy = false; err = LemyPointsCloud.friendly(it) }
            }
        }) { Text(if (busy) "Sharing…" else "Share") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { if (!busy) onDone(null) }) { Text("Cancel") } })
}
