package uk.matty77o.leanline.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.FoodEntity
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.lemy.LemyChains
import uk.matty77o.leanline.net.FoodPhoto
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.ButtonText
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LeanTheme
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.TextFieldRow
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.mealForNow
import uk.matty77o.leanline.ui.toDoubleUk

/** Snap a meal (or a menu) from Ask Lemy: take the photo, Lemy reads it, you check everything, then it's saved. */
class PhotoMealActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val menu = intent.getBooleanExtra(EXTRA_MENU, false)
        val mode = intent.getStringExtra(EXTRA_MODE)
        val dish = intent.getStringExtra(EXTRA_DISH); val desc = intent.getStringExtra(EXTRA_DESC)
        setContent { LeanTheme {
            when (mode) {
                MODE_RECEIPT -> TakeawayFlow(vm, null, null) { finish() }
                MODE_DISH -> TakeawayFlow(vm, dish, desc) { finish() }
                else -> PhotoFlow(vm, menu) { finish() }
            }
        } }
    }
    companion object {
        const val EXTRA_MENU = "menu"
        const val EXTRA_MODE = "mode"; const val EXTRA_DISH = "dish"; const val EXTRA_DESC = "desc"
        const val MODE_RECEIPT = "receipt"; const val MODE_DISH = "dish"
        /** A takeaway with no calories shown: from a screenshot of the order, or one dish Lemy saw on the menu. */
        fun takeaway(ctx: Context, dish: String? = null, description: String? = null) = ctx.startActivity(Intent(ctx, PhotoMealActivity::class.java)
            .putExtra(EXTRA_MODE, if (dish != null) MODE_DISH else MODE_RECEIPT).putExtra(EXTRA_DISH, dish).putExtra(EXTRA_DESC, description)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        /** The meal and day to log a snapped meal into, when started from a meal's Add food (else: the meal for now, today). */
        @Volatile var presetMeal: Meal? = null
        @Volatile var presetDay: Long? = null
        fun start(ctx: Context, menu: Boolean, meal: Meal? = null, day: Long? = null) {
            presetMeal = meal; presetDay = day
            ctx.startActivity(Intent(ctx, PhotoMealActivity::class.java).putExtra(EXTRA_MENU, menu).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/** One food from the photo, as you're checking it. */
private class PhotoRow(val aiName: String, val aiGrams: Double?, val confidence: String, val label: String? = null, val note: String? = null) {
    var options by mutableStateOf<List<FoodEntity>>(emptyList())
    var chosen by mutableStateOf<FoodEntity?>(null)
    var grams by mutableStateOf(aiGrams?.let { f0(it).replace(",", "") } ?: "")
    var typed by mutableStateOf("")
    var loading by mutableStateOf(true)
}

@Composable
private fun PhotoFlow(vm: AppViewModel, menu: Boolean, close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val photo = remember { java.io.File(FoodPhoto.photoDir(ctx), "meal-${System.currentTimeMillis()}.jpg") }
    val uri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", photo) }
    var stage by remember { mutableStateOf("camera") }      // camera → reading → check | menu | error
    var error by remember { mutableStateOf<String?>(null) }
    val rows = remember { mutableStateListOf<PhotoRow>() }
    var menuResult by remember { mutableStateOf<FoodPhoto.Menu?>(null) }

    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (!ok || !photo.exists() || photo.length() == 0L) { photo.delete(); close(); return@rememberLauncherForActivityResult }
        stage = "reading"
        scope.launch {
            runCatching {
                if (menu) { menuResult = FoodPhoto.menu(ctx, photo); stage = "menu" }
                else {
                    val (items, _) = FoodPhoto.analyse(ctx, photo)
                    rows.clear(); rows.addAll(items.map { PhotoRow(it.name, it.grams, it.confidence) })
                    stage = "check"
                    rows.forEach { r -> launch {
                        r.options = runCatching { vm.photoCandidates(r.aiName) }.getOrDefault(emptyList())
                        // Confident and a clear match: pick it for you. Otherwise you choose from the options or type it.
                        if (r.confidence == "high" || r.options.size == 1) r.chosen = r.options.firstOrNull()
                        r.loading = false
                    } }
                }
            }.onFailure { error = it.message ?: "Something went wrong"; stage = "error" }
        }
    }
    // The system camera needs Lemy's camera permission (Lemy declares it for counting reps).
    val askCam = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) take.launch(uri) else { error = "Lemy needs camera permission to take the photo."; stage = "error" }
    }
    LaunchedEffect(Unit) {
        if (!FoodPhoto.configured(ctx)) { error = "Photo logging isn't set up yet. Turn it on in Me → AI photos and ideas (there is a step-by-step guide)."; stage = "error" }
        else if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) take.launch(uri)
        else askCam.launch(android.Manifest.permission.CAMERA)
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        when (stage) {
            "camera" -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            "reading" -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                PhotoThumb(photo, 220)
                Spacer(Modifier.height(16.dp)); CircularProgressIndicator()
                Text(if (menu) "${uk.matty77o.leanline.lemy.LemyName.value}'s reading the menu…" else "${uk.matty77o.leanline.lemy.LemyName.value}'s having a look…", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
            }
            "error" -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                Text("Couldn't do that", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(error.orEmpty(), color = Muted, modifier = Modifier.padding(vertical = 8.dp))
                uk.matty77o.leanline.ui.PillButton(onClick = { photo.delete(); close() }, shape = RoundedCornerShape(50)) { ButtonText("Close") }
            }
            "check" -> CheckMeal(vm, photo, rows, close)
            "menu" -> MenuPicks(vm, photo, menuResult ?: FoodPhoto.Menu(null, emptyList()), close)
        }
    }
}

@Composable
private fun PhotoThumb(photo: java.io.File, heightDp: Int) {
    val bmp = remember(photo) { runCatching {
        BitmapFactory.decodeFile(photo.absolutePath, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }.getOrNull() }
    if (bmp != null) Image(bmp, null, contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(heightDp.dp).clip(RoundedCornerShape(24.dp)))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckMeal(vm: AppViewModel, photo: java.io.File, rows: MutableList<PhotoRow>, close: () -> Unit, takeaway: String? = null) {
    val scope = rememberCoroutineScope()
    val profile by vm.profile.collectAsState()
    val diabetic = profile?.healthProfile()?.diabetes.let { it == uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE1 || it == uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE2 }
    var mealIx by remember { mutableStateOf(Meal.entries.indexOf(PhotoMealActivity.presetMeal ?: mealForNow())) }
    var name by remember { mutableStateOf(takeaway ?: ("Photo meal " + Dates.uk(Dates.today()).substring(0, 5) + " " + Dates.time(Dates.nowMinute()))) }
    var saving by remember { mutableStateOf(false) }
    val ready = rows.isNotEmpty() && rows.all { it.chosen != null && (it.grams.toDoubleUk() ?: 0.0) > 0 }
    val total = rows.sumOf { r -> r.chosen?.let { f -> (r.grams.toDoubleUk() ?: 0.0) / 100 * f.kcal } ?: 0.0 }
    val carbs = rows.sumOf { r -> r.chosen?.let { f -> (r.grams.toDoubleUk() ?: 0.0) / 100 * f.carbs } ?: 0.0 }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item { Spacer(Modifier.height(8.dp)); PhotoThumb(photo, 180) }
        item {
            Text(if (takeaway != null) (if (rows.isEmpty()) "I couldn't find any items in that" else "Your takeaway") else if (rows.isEmpty()) "I couldn't spot any food in that one" else "Here's what I think I can see",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp))
            Note(if (takeaway != null) "No calories on the menu, so each item is matched to UK food data with a typical portion weight. The weights are assumptions: change them to what you actually ate."
                else "Weights are ${uk.matty77o.leanline.lemy.LemyName.value}'s guesses from the photo: please check them. Calories come from UK food data, not the photo.", Modifier.padding(horizontal = 20.dp))
        }
        rows.forEachIndexed { i, r ->
            item(key = "row$i") {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text((r.label ?: r.aiName).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (r.label == null) Text(when (r.confidence) { "high" -> "Sure"; "medium" -> "Fairly sure"; else -> "Not sure" }, style = MaterialTheme.typography.labelMedium,
                            color = when (r.confidence) { "high" -> OneUi.Green; "medium" -> OneUi.Orange; else -> OneUi.Red })
                        uk.matty77o.leanline.ui.SoftPillButton(onClick = { rows.removeAt(i) }) { Text("✕", color = Muted) }
                    }
                    r.note?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
                    if (r.loading) Text("Finding it in UK food data…", color = Muted, style = MaterialTheme.typography.bodySmall)
                    else {
                        if (r.options.isEmpty()) Text("No match found. Type what it is below.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        else Text(if (r.chosen == null) "Which is it?" else "Matched to", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            r.options.forEach { f ->
                                FilterChip(r.chosen == f, { r.chosen = f }, label = { Text(AppViewModel.displayName(f), maxLines = 2) }, shape = RoundedCornerShape(50))
                            }
                        }
                        // Or type it yourself
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextFieldRow("Or type what it is", r.typed, { r.typed = it }, Modifier.weight(1f))
                            uk.matty77o.leanline.ui.SoftPillButton(enabled = r.typed.isNotBlank(), onClick = { scope.launch {
                                r.loading = true; r.options = vm.photoCandidates(r.typed); r.chosen = r.options.firstOrNull(); r.loading = false } }) { ButtonText("Find") }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NumField("Amount", r.grams, { r.grams = it }, Modifier.width(150.dp), suffix = "g")
                            Spacer(Modifier.width(12.dp))
                            r.chosen?.let { f -> r.grams.toDoubleUk()?.let { g ->
                                Column {
                                    val fxM = uk.matty77o.leanline.ui.focusNutrient()
                                    fxM?.let { m -> uk.matty77o.leanline.engine.TodayRings.foodValue(m, f.carbs, f.sugars, f.fat, f.satFat, f.salt, f.protein, f.fibre) }?.let { v ->
                                        Text(uk.matty77o.leanline.engine.TodayRings.foodText(fxM, g / 100 * v), fontWeight = FontWeight.Bold) }
                                    Text("${f0(g / 100 * f.kcal)} kcal", fontWeight = if (fxM == null) FontWeight.Bold else FontWeight.Normal)
                                    if (diabetic) Text("${"%.1f".format(g / 100 * f.carbs)} g carbs", color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                            } }
                        }
                    }
                }
            }
        }
        item {
            AppCard {
                CardTitle("Save as a recipe and log it")
                TextFieldRow("Recipe name", name, { name = it })
                PillRow(listOf("Breakfast", "Lunch", "Dinner", "Snacks"), mealIx) { mealIx = it }
                Text("Total: ${f0(total)} kcal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                if (diabetic) {
                    Text("Carbohydrate: ${"%.0f".format(carbs)} g", style = MaterialTheme.typography.titleMedium, color = OneUi.Blue)
                    Note("For information only. Use your own diabetes plan for anything to do with insulin; Lemy never suggests doses.")
                }
                uk.matty77o.leanline.ui.PillButton(enabled = ready && !saving && name.isNotBlank(), onClick = {
                    saving = true
                    scope.launch {
                        vm.savePhotoMeal(name.trim(), rows.map { it.chosen!! to it.grams.toDoubleUk()!! }, Meal.entries[mealIx], photo.takeIf { it.exists() && it.length() > 0 },
                            PhotoMealActivity.presetDay ?: Dates.today())
                        close()
                    }
                }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { ButtonText(if (saving) "Saving…" else "Save and log") }
                if (!ready && rows.isNotEmpty()) Note("Pick a match and an amount for every item (or remove ones that are wrong).")
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { photo.delete(); close() }) { ButtonText("Cancel") }
            }
        }
    }
}

/** A menu photo: match dishes to the chain's official calories (or calories printed on the menu) and show the lightest. */
@Composable
private fun MenuPicks(vm: AppViewModel, photo: java.io.File, menu: FoodPhoto.Menu, close: () -> Unit) {
    val ctx = LocalContext.current
    data class Pick(val name: String, val kcal: Int?, val source: String)
    val picks = remember(menu) {
        val chains = LemyChains.all(ctx)
        val chain = menu.restaurant?.let { r -> chains.firstOrNull { c -> c.match.any { LemyChains.norm(r).contains(LemyChains.norm(it)) } || LemyChains.norm(r).contains(LemyChains.norm(c.name)) } }
            ?: chains.maxByOrNull { c -> menu.dishes.count { d -> c.items.any { LemyChains.norm(it.name) == LemyChains.norm(d.name) } } }
                ?.takeIf { c -> menu.dishes.count { d -> c.items.any { LemyChains.norm(it.name) == LemyChains.norm(d.name) } } >= 2 }
        menu.dishes.map { d ->
            val official = chain?.items?.firstOrNull { LemyChains.norm(it.name) == LemyChains.norm(d.name) }
            when {
                official != null -> Pick(d.name, official.kcal, "${chain.name} official calories")
                d.printedKcal != null -> Pick(d.name, d.printedKcal, "as printed on the menu (read from the photo, please check)")
                else -> Pick(d.name, null, "no calories shown")
            }
        } to chain?.name
    }
    val (list, chainName) = picks
    val withKcal = list.filter { it.kcal != null }.sortedBy { it.kcal }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item { Spacer(Modifier.height(8.dp)); PhotoThumb(photo, 160) }
        item {
            Text("" + (chainName ?: menu.restaurant ?: "The menu"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp))
            Note(if (withKcal.isEmpty()) "I couldn't find calories for these dishes. I only use a chain's official numbers or what's printed on the menu, never guesses."
                else "Lightest first. Tap one to log it (calories only).", Modifier.padding(horizontal = 20.dp))
        }
        withKcal.forEachIndexed { i, p ->
            item(key = "k$i") {
                AppCard(onClick = { vm.logMenuDish(listOfNotNull(chainName, p.name).joinToString(" "), p.kcal!!); close() }, padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text((if (i < 3) "⭐ " else "") + p.name, style = MaterialTheme.typography.titleMedium)
                            Text(p.source, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Text("${p.kcal} kcal", fontWeight = FontWeight.Bold, color = if (i < 3) OneUi.Green else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        val unknown = list.filter { it.kcal == null }
        if (unknown.isNotEmpty()) item {
            AppCard {
                CardTitle("No calories available")
                Text(unknown.joinToString(", ") { it.name }, color = Muted)
            }
        }
        item { uk.matty77o.leanline.ui.SoftPillButton(onClick = close, modifier = Modifier.padding(16.dp)) { ButtonText("Close") } }
    }
}


/** A takeaway with no calories: read the order from a screenshot (or take one dish from the menu), then check and log. */
@Composable
private fun TakeawayFlow(vm: AppViewModel, dish: String?, description: String?, close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val photo = remember { java.io.File(FoodPhoto.photoDir(ctx), "order-${System.currentTimeMillis()}.jpg") }
    var stage by remember { mutableStateOf(if (dish != null) "check" else "pick") }
    val rows = remember { mutableStateListOf<PhotoRow>() }
    fun fill(lines: List<uk.matty77o.leanline.engine.TakeawayOrder.Line>, desc: String?) {
        rows.clear()
        lines.forEach { l ->
            val g = uk.matty77o.leanline.engine.TakeawayOrder.guess(l.name, desc)
            rows += PhotoRow(g.search, g.gramsEach?.let { it * l.qty }, "medium", label = (if (l.qty > 1) "${l.qty} × " else "") + l.name, note = g.note +
                if (l.qty > 1 && g.gramsEach != null) " ${l.qty} portions." else "")
        }
        rows.forEach { r -> scope.launch {
            r.options = runCatching { vm.photoCandidates(r.aiName) }.getOrDefault(emptyList())
            r.chosen = r.options.firstOrNull(); r.loading = false
        } }
        stage = "check"
    }
    LaunchedEffect(Unit) { if (dish != null) fill(listOf(uk.matty77o.leanline.engine.TakeawayOrder.Line(1, dish)), description) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) { close(); return@rememberLauncherForActivityResult }
        stage = "reading"
        scope.launch {
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)?.use { i -> photo.outputStream().use { i.copyTo(it) } } }
                runCatching { uk.matty77o.leanline.plan.PlanImport.imageText(ctx, uri) }.getOrDefault("")
            }
            fill(uk.matty77o.leanline.engine.TakeawayOrder.parse(text), null)
        }
    }
    LaunchedEffect(Unit) { if (dish == null) pick.launch("image/*") }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        when (stage) {
            "pick" -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            "reading" -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                CircularProgressIndicator(); Text("Reading your order…", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
            }
            else -> CheckMeal(vm, photo, rows, { photo.delete(); close() }, takeaway = "Takeaway " + (dish ?: Dates.uk(Dates.today()).substring(0, 5)))
        }
    }
}
