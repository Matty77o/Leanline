package uk.matty77o.leanline.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.data.FoodLogEntity
import uk.matty77o.leanline.engine.LemyPoints
import uk.matty77o.leanline.engine.LemyPointsPlaces
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.engine.Nutrients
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
import uk.matty77o.leanline.ui.toDoubleUk

/** The colour for how healthy the calories are (points per 100 kcal): green up to 2.7, amber up to 3.3, red above. */
fun lpColour(points: Double, kcal: Double = 100.0): androidx.compose.ui.graphics.Color {
    val d = if (kcal > 0) points / kcal * 100 else 0.0
    return when { d <= 2.7 -> OneUi.Green; d <= 3.3 -> OneUi.Amber; d <= 4.5 && kcal <= 200 -> OneUi.Amber; else -> OneUi.Red }
}

/** A round LemyPoints badge. */
@Composable
fun LpBadge(points: Double, kcal: Double = 100.0, big: Boolean = false) {
    Box(Modifier.size(if (big) 76.dp else 48.dp).clip(CircleShape).background(lpColour(points, kcal).copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${LemyPoints.shown(points, kcal)}", fontWeight = FontWeight.Bold, fontSize = if (big) 28.sp else 18.sp, color = lpColour(points, kcal))
            Text("LP", fontSize = if (big) 12.sp else 10.sp, color = lpColour(points, kcal), fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Stars, filled to [value] out of 5. */
@Composable
fun Stars(value: Double, size: Int = 16, onPick: ((Int) -> Unit)? = null) {
    Row {
        (1..5).forEach { i ->
            val on = value >= i - 0.25
            Text(if (on) "★" else "☆", fontSize = size.sp, color = if (on) OneUi.Amber else Muted,
                modifier = if (onPick != null) Modifier.clickable { onPick(i) }.padding(horizontal = 4.dp) else Modifier)
        }
    }
}

/** Today's LemyPoints meals: proven-healthy meals you've had. More is better; nothing else is counted or judged. */
@Composable
fun LemyPointsToday(vm: AppViewModel, logs: List<FoodLogEntity>, onOpen: (() -> Unit)? = null) {
    val lp = logs.filter { it.lemyPoints != null }
    val meals = lp.map { it.foodId ?: it.name.hashCode().toLong() }.toSet().size
    var week by remember { mutableStateOf<List<Pair<Long, Int>>>(emptyList()) }
    LaunchedEffect(logs.size) { week = runCatching { vm.lemyPointsWeek() }.getOrDefault(emptyList()) }
    AppCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("LemyPoints meals", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(if (meals == 0) "Proven healthy meals, ready to cook or pick up" else
                    "$meals today · ${f0(lp.sumOf { it.lemyPoints ?: 0.0 })} LP", style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            Box(Modifier.size(52.dp).clip(CircleShape).background(OneUi.Green.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Text("$meals", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = OneUi.Green)
            }
        }
        if (week.any { it.second > 0 }) uk.matty77o.leanline.ui.MiniBars(week.map { it.second.toDouble() }, uk.matty77o.leanline.ui.dayLetters(week.last().first, week.size),
            OneUi.Green, caption = "LemyPoints meals, last 7 days", modifier = Modifier.padding(top = 10.dp))
    }
}

private val MEALS = listOf("all" to "All", "breakfast" to "Breakfast", "lunch" to "Lunch", "dinner" to "Dinner", "snack" to "Snack")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LemyPointsScreen(vm: AppViewModel, @Suppress("UNUSED_PARAMETER") m: uk.matty77o.leanline.ui.DashboardModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val logs by vm.todayLogsState.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var meal by remember { mutableStateOf("all") }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(LemyPointsCloud.Sort.LOWEST) }
    var places by remember { mutableStateOf(false) }
    var community by remember { mutableStateOf<List<LemyPointsCloud.Recipe>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var builtIn by remember { mutableStateOf<List<LemyPointsCloud.Recipe>>(emptyList()) }
    var mine by remember { mutableStateOf<List<LemyPointsCloud.Recipe>?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val available = remember { LemyPointsCloud.available(ctx) }
    val myRecipes by vm.recipeList.collectAsState()
    var sharing by remember { mutableStateOf<Long?>(null) }
    var sharePlace by remember { mutableStateOf(false) }
    var askPin by remember { mutableStateOf(false) }
    var moderator by remember { mutableStateOf(LemyPointsCloud.moderator) }

    LaunchedEffect(Unit) { builtIn = runCatching { vm.lemyPointsBuiltIn() }.getOrDefault(emptyList()) }
    LaunchedEffect(tab, meal, query, sort, places, refresh, moderator) {
        if (!available) return@LaunchedEffect
        error = null
        when (tab) {
            1 -> { community = null
                kotlinx.coroutines.delay(if (query.isNotBlank()) 400 else 0)
                withContext(Dispatchers.IO) { runCatching { LemyPointsCloud.list(ctx, query, meal.takeIf { it != "all" && !places }, sort, places = places) } }
                    .onSuccess { community = it }.onFailure { error = LemyPointsCloud.friendly(it) } }
            2 -> withContext(Dispatchers.IO) { runCatching { LemyPointsCloud.list(ctx, mineOnly = true, sort = LemyPointsCloud.Sort.NEWEST) } }
                .onSuccess { mine = it }.onFailure { mine = emptyList(); error = LemyPointsCloud.friendly(it) }
            3 -> { community = null
                withContext(Dispatchers.IO) { runCatching { LemyPointsCloud.list(ctx, query, admin = true, sort = LemyPointsCloud.Sort.NEWEST, limit = 200) } }
                    .onSuccess { community = it }.onFailure { error = LemyPointsCloud.friendly(it) } }
        }
    }

    SubPage("LemyPoints", { nav.pop() }, "Proven healthy meals") {
        item { LemyPointsToday(vm, logs) }
        item {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                PillRow(listOf("Lemy's", "Everyone's", "Yours") + if (moderator) listOf("Moderate") else emptyList(), tab) { tab = it }
            }
        }
        if (tab <= 1) item {
            FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MEALS.forEach { (k, l) -> Pill(l, meal == k && !places) { meal = k; places = false } }
                Pill("🍽️ Eating out", places) { places = !places }
            }
        }
        when (tab) {
            0 -> {
                val shown = builtIn.filter { r -> if (places) r.place != null else r.place == null && (meal == "all" || r.meal == meal) }
                item { Note(if (places) "Healthy picks from places with real healthy choices, using each item's official nutrition." else
                    "${shown.size} of Lemy's own recipes that are LemyPoints meals, healthiest first. Nutrition from UK food data (CoFID).",
                    Modifier.padding(horizontal = 24.dp)) }
                shown.forEach { r -> item(key = r.uid) { RecipeRow(r) { nav.push(Route.LemyPointsRecipe(r, community = false)) } } }
            }
            1, 3 -> {
                if (!available) item { uk.matty77o.leanline.ui.EmptyState("🌍", "Everyone's recipes aren't in this copy",
                    "Sharing and browsing recipes needs the official Lemy app from the website or Google Play.") }
                else {
                    item {
                        TextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Search recipes, places or people") },
                            singleLine = true, shape = RoundedCornerShape(28.dp), colors = uk.matty77o.leanline.ui.filledFieldColors())
                    }
                    if (tab == 1) item {
                        FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LemyPointsCloud.Sort.entries.forEach { s -> Pill(s.label, sort == s) { sort = s } }
                        }
                    }
                    if (tab == 3) item { Note("Moderator view: everything, hidden ones too, most reported first.", Modifier.padding(horizontal = 24.dp)) }
                    val list = community
                    when {
                        error != null -> item { AppCard { Text(error!!, color = OneUi.Red); uk.matty77o.leanline.ui.TonalPillButton(onClick = { refresh++ }, modifier = Modifier.padding(top = 8.dp)) { Text("Try again") } } }
                        list == null -> item { AppCard { Text("Getting recipes…", style = MaterialTheme.typography.titleMedium) } }
                        list.isEmpty() -> item { uk.matty77o.leanline.ui.EmptyState("🥄", if (query.isBlank()) "Nothing here yet" else "Nothing for “$query”",
                            "Recipes people share appear here.") }
                        else -> list.forEach { r -> item(key = r.uid) { RecipeRow(r, moderation = tab == 3) { nav.push(Route.LemyPointsRecipe(r, community = true)) } } }
                    }
                }
            }
            else -> {
                item { CardTitleRow("Your recipes", "share one if you'd like others to have it") }
                if (myRecipes.isEmpty()) item { uk.matty77o.leanline.ui.EmptyState("📝", "No recipes yet", "Make one from Add food → New recipe.") }
                myRecipes.forEach { r -> item(key = "my_${r.id}") {
                    AppCard(onClick = { nav.push(Route.RecipeEditor(r.id)) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(r.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (available) uk.matty77o.leanline.ui.TonalPillButton(onClick = { sharing = r.id }) { Text("Share") }
                        }
                    }
                } }
                if (available) {
                    item {
                        uk.matty77o.leanline.ui.OutlinePillButton(onClick = { sharePlace = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            Text("🍽️ Share a healthy restaurant meal") }
                    }
                    item { CardTitleRow("Shared by you", null) }
                    val list = mine
                    if (list == null) item { Note("Checking…", Modifier.padding(horizontal = 24.dp)) }
                    else if (list.isEmpty()) item { Note("Nothing shared yet.", Modifier.padding(horizontal = 24.dp)) }
                    else list.forEach { r -> item(key = "up_" + r.uid) { RecipeRow(r) { nav.push(Route.LemyPointsRecipe(r, community = true)) } } }
                }
            }
        }
        item { HowPointsWork() }
        if (available) item {
            Text(if (moderator) "Moderator: on · tap to turn off" else "Moderator", style = MaterialTheme.typography.labelMedium, color = Muted,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).clickable {
                    if (moderator) { LemyPointsCloud.lock(); moderator = false; if (tab == 3) tab = 0 } else askPin = true })
        }
    }

    sharing?.let { id -> ShareDialog(vm, id, onDone = { msg -> sharing = null; msg?.let { vm.message.value = it }; refresh++ }) }
    if (sharePlace) SharePlaceDialog(onDone = { msg -> sharePlace = false; msg?.let { vm.message.value = it }; refresh++ })
    if (askPin) PinDialog(onDone = { ok -> askPin = false; moderator = ok; if (ok) tab = 3 else vm.message.value = "That PIN isn't right." }, onCancel = { askPin = false })
}

@Composable
private fun CardTitleRow(title: String, sub: String?) {
    Column(Modifier.padding(start = 24.dp, top = 14.dp, end = 24.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
    }
}

@Composable
private fun RecipeRow(r: LemyPointsCloud.Recipe, moderation: Boolean = false, onClick: () -> Unit) {
    val n = r.perPortion
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LpBadge(r.points, n.kcal)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(r.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Text(listOfNotNull(r.place ?: r.cuisine.takeIf { it.isNotBlank() }, if (r.minutes > 0) "${r.minutes} min" else null, "${f0(n.kcal)} kcal a portion")
                    .joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Muted)
                if (r.ratings > 0) Row(verticalAlignment = Alignment.CenterVertically) { Stars(r.stars, 13)
                    Text(" ${f1(r.stars)} (${r.ratings})", style = MaterialTheme.typography.bodySmall, color = Muted) }
                if ((r.author != "Lemy" && r.place == null) || r.mine) Text("by ${r.author}" + (if (r.uses > 0) " · cooked ${r.uses}×" else "") +
                    (if (r.mine) " · yours" else ""), style = MaterialTheme.typography.bodySmall, color = Muted)
                if (moderation && (r.reports > 0 || r.hidden)) Text((if (r.hidden) "Hidden · " else "") + "${r.reports} report${if (r.reports == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall, color = OneUi.Red)
            }
        }
    }
}

@Composable
private fun HowPointsWork() {
    AppCard {
        CardTitle("How LemyPoints work")
        Text("LemyPoints are only for meals that are proven healthy: Lemy's recipes, recipes people share, and healthy picks from restaurants, " +
            "that meet the rules: ${LemyPoints.RULES} Every 33 kcal is a point; saturated fat, sugar and salt add points, and " +
            "protein and fibre take some off. Anything else you eat is logged as normal and just doesn't have LemyPoints.",
            style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}

/** A QR code picture for [text]. */
fun qrBitmap(text: String, size: Int = 640): Bitmap {
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size,
        mapOf(com.google.zxing.EncodeHintType.MARGIN to 1))
    val px = IntArray(size * size) { i -> if (m[i % size, i / size]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}

/** A LemyPoints recipe: points, what makes them, ingredients, method, and log, save, rate or share it. */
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
    var myStars by remember { mutableIntStateOf(LemyPointsCloud.myStars(ctx, r.uid)) }
    var busy by remember { mutableStateOf(false) }
    var confirmReport by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val mod = LemyPointsCloud.moderator
    fun cloud(action: suspend () -> String) { busy = true; scope.launch {
        val msg = runCatching { withContext(Dispatchers.IO) { action() } }.getOrElse { LemyPointsCloud.friendly(it) }
        busy = false; vm.message.value = msg } }

    SubPage(r.name, { nav.pop() }, when { r.place != null -> "A healthy pick at ${r.place}"; r.author == "Lemy" -> "One of Lemy's recipes"; else -> "by ${r.author}" }) {
        item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LpBadge(r.points, n.kcal, big = true)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${LemyPoints.shown(r.points, n.kcal)} LemyPoints a portion", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("${f0(n.kcal)} kcal" + (if (r.place == null) " · makes ${r.portions}" else "") + (if (r.minutes > 0) " · ${r.minutes} min" else ""),
                            style = MaterialTheme.typography.bodyMedium, color = Muted)
                        if (r.ratings > 0) Row(verticalAlignment = Alignment.CenterVertically) { Stars(r.stars, 14)
                            Text(" ${f1(r.stars)} from ${r.ratings}", style = MaterialTheme.typography.bodySmall, color = Muted) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                KeyValue("From calories", "+${f1(b.energy)}")
                if (b.satFat >= 0.05) KeyValue("Saturated fat (${f1(n.satFat)} g)", "+${f1(b.satFat)}")
                if (b.sugars >= 0.05) KeyValue("Sugars (${f1(n.sugars)} g)", "+${f1(b.sugars)}")
                if (b.salt >= 0.05) KeyValue("Salt (${f1(n.salt)} g)", "+${f1(b.salt)}")
                if (b.protein >= 0.05) KeyValue("Protein (${f1(n.protein)} g)", "−${f1(b.protein)}", valueColor = OneUi.Green)
                if (b.fibre >= 0.05) KeyValue("Fibre (${f1(n.fibre)} g)", "−${f1(b.fibre)}", valueColor = OneUi.Green)
            }
        }
        item {
            AppCard {
                CardTitle("Log a portion")
                PillRow(Meal.entries.map { it.label }, mealIx) { mealIx = it }
                uk.matty77o.leanline.ui.PillButton(onClick = { vm.logLemyPointsPortion(r, Meal.entries[mealIx], route.community); nav.pop() },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Log 1 portion to ${Meal.entries[mealIx].label.lowercase()}") }
                if (r.place == null) uk.matty77o.leanline.ui.OutlinePillButton(onClick = { scope.launch { val id = vm.saveLemyPointsRecipe(r); vm.message.value = "Saved to your recipes"; nav.push(Route.RecipeEditor(id)) } },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Save to my recipes") }
                Note("Logged from here, it counts as a LemyPoints meal. Changing the ingredients in your copy makes it your own version, without LemyPoints.")
            }
        }
        if (r.place == null) item {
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
                CardTitle(if (r.place != null) "Where the numbers come from" else "Method")
                r.steps.forEachIndexed { i, s -> Text(if (r.place != null) s else "${i + 1}. $s", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 4.dp)) }
            }
        }
        if (route.community) item {
            AppCard {
                if (!r.mine) {
                    CardTitle("Your rating", if (myStars > 0) "tap to change" else null)
                    Stars(myStars.toDouble(), 30) { s -> myStars = s; cloud { LemyPointsCloud.rate(ctx, r.uid, s); "Thanks for rating it $s star${if (s == 1) "" else "s"}" } }
                }
                FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uk.matty77o.leanline.ui.TonalPillButton(onClick = { showQr = true }) { Text("Share link or QR") }
                    if (r.mine || mod) uk.matty77o.leanline.ui.OutlinePillButton(onClick = { confirmDelete = true }, enabled = !busy) { Text(if (r.mine) "Delete my upload" else "Delete", color = OneUi.Red) }
                    if (!r.mine) uk.matty77o.leanline.ui.OutlinePillButton(onClick = { confirmReport = true }, enabled = !busy) { Text("Report") }
                }
                if (mod) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = { cloud { LemyPointsCloud.setHidden(r.uid, !r.hidden); if (r.hidden) "Shown again, reports cleared" else "Hidden" } }) {
                        Text(if (r.hidden) "Unhide" else "Hide") }
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = { editing = true }) { Text("Edit wording") }
                }
                Note("Shared by someone using Lemy. Points and nutrition are worked out again on your phone from the ingredients.")
            }
        }
    }
    if (confirmReport) uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { confirmReport = false }, title = { Text("Report this recipe?") },
        text = { Text("For rude, unsafe or spam recipes. After a few reports it's hidden for everyone.") },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { confirmReport = false; cloud { LemyPointsCloud.vote(ctx, r.uid, "report"); "Thanks, it's been reported" } }) { Text("Report") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { confirmReport = false }) { Text("Cancel") } })
    if (confirmDelete) uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete it from LemyPoints?") },
        text = { Text("It's removed for everyone." + if (r.mine) " Your own copy in your recipes stays." else "") },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { confirmDelete = false
            cloud { if (r.mine) { if (LemyPointsCloud.delete(ctx, r.uid)) "Deleted" else "It was already gone" } else { LemyPointsCloud.modDelete(r.uid); "Deleted" } }; nav.pop() }) { Text("Delete") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { confirmDelete = false }) { Text("Cancel") } })
    if (showQr) {
        val link = LemyPointsCloud.link(r.uid)
        val bmp = remember(link) { qrBitmap(link) }
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { showQr = false }, title = { Text(r.name) },
            text = { Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Image(bmp.asImageBitmap(), "QR code for this recipe", Modifier.size(220.dp).clip(RoundedCornerShape(12.dp)))
                Text("Scan with Lemy's barcode scanner (Add food → Scan barcode), or send the link.", style = MaterialTheme.typography.bodySmall, color = Muted,
                    modifier = Modifier.padding(top = 10.dp))
            } },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = {
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "${r.name} (${LemyPoints.label(r.points, n.kcal)} a portion) on LemyPoints: $link"), "Share recipe")); showQr = false }) { Text("Send link") } },
            dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { showQr = false }) { Text("Close") } })
    }
    if (editing) {
        var name by remember { mutableStateOf(r.name) }
        var steps by remember { mutableStateOf(r.steps.joinToString("\n")) }
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { editing = false }, title = { Text("Edit wording") },
            text = { Column {
                TextField(name, { name = it.take(80) }, label = { Text("Name") }, singleLine = true, colors = uk.matty77o.leanline.ui.filledFieldColors(), modifier = Modifier.fillMaxWidth())
                TextField(steps, { steps = it.take(3000) }, label = { Text("Method, one step per line") }, minLines = 3, colors = uk.matty77o.leanline.ui.filledFieldColors(),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            } },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { editing = false
                cloud { LemyPointsCloud.modEdit(r.uid, name, steps.lines().map { it.trim() }.filter { it.isNotBlank() }); "Saved" }; nav.pop() }) { Text("Save") } },
            dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { editing = false }) { Text("Cancel") } })
    }
}

@Composable
private fun PinDialog(onDone: (Boolean) -> Unit, onCancel: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onCancel, title = { Text("Moderator") },
        text = { TextField(pin, { pin = it.filter(Char::isDigit).take(12) }, label = { Text("PIN") }, singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
            colors = uk.matty77o.leanline.ui.filledFieldColors(), modifier = Modifier.fillMaxWidth()) },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { onDone(LemyPointsCloud.unlock(pin)) }) { Text("Unlock") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onCancel) { Text("Cancel") } })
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
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { if (!busy) onDone(null) }, title = { Text("Share to LemyPoints") },
        text = {
            Column {
                Text("LemyPoints is for proven healthy meals. ${LemyPoints.RULES} Shared: the recipe's name, portions, " +
                    "ingredients with their nutrition, your method and a nickname. Nothing from your diary or health, and no account. You can delete it at any time.",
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
                    .onSuccess { vm.sharedToLemyPoints(recipeId, r.uid); busy = false; onDone("Shared ${r.name} (${LemyPoints.label(r.points, r.perPortion.kcal)} a portion)") }
                    .onFailure { busy = false; err = LemyPointsCloud.friendly(it) }
            }
        }) { Text(if (busy) "Sharing…" else "Share") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { if (!busy) onDone(null) }) { Text("Cancel") } })
}

/** Shares a healthy restaurant or takeaway meal, from the nutrition on the place's own website or menu. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SharePlaceDialog(onDone: (String?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var place by remember { mutableStateOf("") }
    var item by remember { mutableStateOf("") }
    var meal by remember { mutableStateOf("lunch") }
    val fields = listOf("kcal", "Protein g", "Fat g", "Saturates g", "Carbs g", "Sugars g", "Fibre g", "Salt g")
    val values = remember { androidx.compose.runtime.mutableStateListOf(*Array(8) { "" }) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { if (!busy) onDone(null) }, title = { Text("Share a restaurant meal") },
        text = { Column {
            Text("For places with real healthy choices. Use the full nutrition per serving from the place's own website or menu (calories alone aren't enough). " +
                "Burger, fried chicken, pizza and kebab places aren't included.", style = MaterialTheme.typography.bodySmall, color = Muted)
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LemyPointsPlaces.eligible.forEach { p -> Pill(p, place == p) { place = p } }
            }
            TextField(place, { place = it.take(30) }, label = { Text("Place") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                colors = uk.matty77o.leanline.ui.filledFieldColors())
            TextField(item, { item = it.take(60) }, label = { Text("What it is") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                colors = uk.matty77o.leanline.ui.filledFieldColors())
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MEALS.drop(1).forEach { (k, l) -> Pill(l, meal == k) { meal = k } }
            }
            fields.chunked(2).forEachIndexed { row, pair -> Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEachIndexed { j, label -> val ix = row * 2 + j
                    TextField(values[ix], { values[ix] = it.take(7) }, label = { Text(label) }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                        colors = uk.matty77o.leanline.ui.filledFieldColors())
                } } }
            err?.let { Text(it, color = OneUi.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
        } },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = {
            val v = values.map { it.toDoubleUk() }
            when {
                place.isBlank() || item.isBlank() -> err = "Add the place and what it is."
                v.any { it == null } -> err = "Fill in all eight numbers from the place's nutrition."
                !LemyPointsPlaces.allowed(place) -> err = "LemyPoints doesn't include $place. It's for places with healthy choices."
                else -> {
                    val n = Nutrients(v[0]!!, v[1]!!, v[2]!!, v[3]!!, v[4]!!, v[5]!!, v[6]!!, v[7]!!)
                    val r = LemyPointsCloud.Recipe(java.util.UUID.randomUUID().toString(), "${place.trim()} ${item.trim()}", "@" + place.trim(), meal, 1, 0,
                        listOf("Nutrition per serving from ${place.trim()}'s own information."), LemyPointsCloud.nickname(ctx).ifBlank { "A Lemy friend" },
                        0, 0, 0, true, listOf(LemyPointsCloud.Ingredient("${item.trim()} (1 serving)", 100.0, n)))
                    busy = true; err = null
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { LemyPointsCloud.upload(ctx, r) } }
                            .onSuccess { busy = false; onDone("Shared ${r.name}") }.onFailure { busy = false; err = LemyPointsCloud.friendly(it) }
                    }
                }
            }
        }) { Text(if (busy) "Sharing…" else "Share") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { if (!busy) onDone(null) }) { Text("Cancel") } })
}

/**
 * "Fancy a LemyPoints meal?": up to two LemyPoints recipes for this meal at about the same calories or fewer, shown when
 * you're adding something bigger that isn't one. Just an idea, never a telling-off.
 */
@Composable
fun LemyPointsIdeas(vm: AppViewModel, meal: Meal, kcal: Double) {
    val nav = LocalNav.current
    var ideas by remember { mutableStateOf<List<LemyPointsCloud.Recipe>>(emptyList()) }
    val key = when (meal) { Meal.BREAKFAST -> "breakfast"; Meal.LUNCH -> "lunch"; Meal.DINNER -> "dinner"; Meal.SNACKS -> "snack" }
    LaunchedEffect(key, (kcal / 50).toInt()) {
        ideas = runCatching { vm.lemyPointsBuiltIn() }.getOrDefault(emptyList())
            .filter { it.place == null && it.meal == key && it.perPortion.kcal <= kcal + 50 && it.perPortion.kcal >= kcal * 0.5 }.take(2)
    }
    if (ideas.isEmpty()) return
    AppCard {
        CardTitle("Fancy a LemyPoints meal?", "just an idea")
        ideas.forEach { r ->
            Row(Modifier.fillMaxWidth().clickable { nav.push(Route.LemyPointsRecipe(r, community = false)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                LpBadge(r.points, r.perPortion.kcal)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.name, style = MaterialTheme.typography.bodyLarge)
                    Text("${f0(r.perPortion.kcal)} kcal a portion", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        }
    }
}
