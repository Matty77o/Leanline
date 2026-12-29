package uk.matty77o.leanline.ui.screens

import android.content.Context
import android.net.Uri
import java.io.File
import androidx.compose.foundation.background
import androidx.core.content.FileProvider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.FoodEntity
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.engine.Nutrients
import uk.matty77o.leanline.engine.Nutrition
import uk.matty77o.leanline.engine.NutritionLabelOcr
import uk.matty77o.leanline.net.FoundProduct
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.PersonTag
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.GroupCard
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Pill
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.RowDivider
import uk.matty77o.leanline.ui.SearchState
import uk.matty77o.leanline.ui.SectionLabel
import uk.matty77o.leanline.ui.SkeletonRows
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.Tab
import uk.matty77o.leanline.ui.Tag
import uk.matty77o.leanline.ui.TextFieldRow
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.f2
import uk.matty77o.leanline.ui.toDoubleUk

private val ALL_FIELDS = setOf("energy", "protein", "fat", "saturates", "carbohydrate", "sugars", "fibre", "salt")

fun scanBarcode(ctx: Context, onCode: (String) -> Unit, onError: (String) -> Unit) {
    val opts = GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
        .enableAutoZoom().build()
    GmsBarcodeScanning.getClient(ctx, opts).startScan()
        .addOnSuccessListener { b -> b.rawValue?.let(onCode) ?: onError("Couldn't read that barcode") }
        .addOnFailureListener { onError(it.message ?: "Scanner unavailable") }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, tint: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface)
        .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(50)).background(tint.copy(alpha = if (enabled) 0.15f else 0.06f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (enabled) tint else Muted)
        }
        Spacer(Modifier.height(8.dp))
        uk.matty77o.leanline.ui.FitText(label, MaterialTheme.typography.labelLarge, if (enabled) MaterialTheme.colorScheme.onSurface else Muted)
    }
}

@Composable
fun AddFoodScreen(vm: AppViewModel, r: Route.AddFood) {
    val owners by vm.recipeOwners.collectAsState()
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var local by remember { mutableStateOf<List<FoodEntity>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    val search by vm.search.collectAsState()

    fun handleFound(found: FoundProduct) {
        val f = found.toFood()
        if (found.usable) nav.push(Route.Portion(f, r.meal, r.day, r.recipeId))
        else nav.push(Route.ManualFood(r.meal, r.day, f, "Open Food Facts is missing ${found.missing.joinToString()}. Copy those from the pack.", found.missing.toSet(), r.recipeId))
    }
    fun startScan() {
        status = "Opening scanner…"
        scanBarcode(ctx, { code ->
            status = "Looking up $code…"
            scope.launch {
                try {
                    val (saved, found) = vm.lookupBarcode(code)
                    status = null
                    when {
                        saved != null -> nav.push(Route.Portion(saved, r.meal, r.day, r.recipeId))
                        found != null -> handleFound(found.copy(barcode = found.barcode ?: code))
                        else -> nav.push(Route.ManualFood(r.meal, r.day, FoodEntity(name = "", barcode = code, kcal = 0.0, protein = 0.0, fat = 0.0, satFat = 0.0,
                            carbs = 0.0, sugars = 0.0, fibre = 0.0, salt = 0.0, source = "MANUAL", reliability = "Entered by you"),
                            "Barcode $code isn't on Open Food Facts UK yet. Enter it from the label and it'll be remembered.", ALL_FIELDS, r.recipeId))
                    }
                } catch (e: Exception) { status = e.message ?: "Lookup failed. Check your connection." }
            }
        }, { status = it })
    }
    LaunchedEffect(q) { local = vm.searchLocal(q) }
    LaunchedEffect(Unit) { vm.search.value = SearchState.Idle; if (r.scan) startScan() }

    var newRecipe by remember { mutableStateOf(false) }
    val fx = uk.matty77o.leanline.ui.focusNutrient()
    SubPage(if (r.recipeId != null) "Add ingredient" else "Add to ${r.meal.label.lowercase()}", { nav.pop() }, if (r.recipeId != null) "To your recipe" else Dates.friendly(r.day)) {
        item {
            androidx.compose.material3.TextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text("Search foods and UK products") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true,
                shape = RoundedCornerShape(28.dp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.searchOnline(q) }),
                // A soft rounded search box with no underline (the line under it came from the old outlined style).
                colors = androidx.compose.material3.TextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface, focusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent))
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionButton(Icons.Rounded.QrCodeScanner, "Scan\nbarcode", OneUi.Blue, Modifier.weight(1f)) { startScan() }
                ActionButton(Icons.Rounded.TravelExplore, "Search\nUK shops", OneUi.Green, Modifier.weight(1f), enabled = q.isNotBlank()) { vm.searchOnline(q) }
                ActionButton(Icons.Rounded.EditNote, "Enter\nfrom label", OneUi.Purple, Modifier.weight(1f)) { nav.push(Route.ManualFood(r.meal, r.day, null, null, recipeId = r.recipeId)) }
            }
            // A full-width button (the old text link was easy to miss)
            if (r.recipeId == null) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { newRecipe = true }, modifier = Modifier.weight(1.4f)) {
                    Icon(Icons.Rounded.EditNote, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("New recipe", maxLines = 1)
                }
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { nav.push(Route.Recipes) }, modifier = Modifier.weight(1f)) { Text("Your recipes", maxLines = 1) }
            }
            status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = OneUi.Blue, modifier = Modifier.padding(horizontal = 28.dp)) }
        }
        when (val s = search) {
            SearchState.Loading -> item { AppCard { Text("Searching UK products…", style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(8.dp)); SkeletonRows() } }
            is SearchState.Error -> item { AppCard { Text(s.message, color = OneUi.Red) } }
            is SearchState.Results -> {
                item { SectionLabel(if (s.items.isEmpty()) "No UK products for “${s.query}”" else "UK products (${s.items.size})") }
                if (s.items.isNotEmpty()) item {
                    GroupCard {
                        s.items.forEachIndexed { i, p ->
                            FoodRow(listOf(p.brand, p.name).filter { it.isNotBlank() }.joinToString(" "),
                                (fx?.let { m -> uk.matty77o.leanline.engine.TodayRings.foodValue(m, p.carbs, p.sugars, p.fat, p.satFat, p.salt, p.protein, p.fibre)?.let { uk.matty77o.leanline.engine.TodayRings.foodText(m, it) + " · " } } ?: "") + (p.kcal?.let { "${f0(it)} kcal per 100${if (p.isLiquid) " ml" else " g"}" } ?: "energy not stated") + (p.quantity?.let { " · $it" } ?: ""),
                                p.ukConfirmed, false, p.manufacturerData, null, {}) { handleFound(p) }
                            if (i < s.items.size - 1) RowDivider(20.dp)
                        }
                    }
                }
            }
            SearchState.Idle -> {}
        }
        if (local.isNotEmpty()) {
            item { SectionLabel(if (q.isBlank()) "Favourites and recent" else "Your foods") }
            item {
                GroupCard {
                    local.forEachIndexed { i, f ->
                        FoodRow(AppViewModel.displayName(f), (if (f.source == "RECIPE") "Recipe · ${f.packageSize ?: ""} · " else "") +
                            (fx?.let { m -> uk.matty77o.leanline.engine.TodayRings.foodValue(m, f.carbs, f.sugars, f.fat, f.satFat, f.salt, f.protein, f.fibre)?.let { uk.matty77o.leanline.engine.TodayRings.foodText(m, it) + " · " } } ?: "") + "${f0(f.kcal)} kcal per 100${if (f.isLiquid) " ml" else " g"}" + (f.servingG?.let { " · serving ${f0(it)} g" } ?: ""),
                            f.ukConfirmed, f.source == "MANUAL" || f.source == "RECIPE", f.reliability.startsWith("Manufacturer"), f.favourite, { vm.toggleFavourite(f) }, owners[f.id]) {
                            nav.push(Route.Portion(f, r.meal, r.day, r.recipeId))
                        }
                        if (i < local.size - 1) RowDivider(20.dp)
                    }
                }
            }
        } else if (search == SearchState.Idle) item {
            Note("Scan a barcode or search to get started. Foods you add are saved here so they work offline next time.", Modifier.padding(horizontal = 28.dp))
        }
        item { Note("UK product data from Open Food Facts (ODbL). Community data can contain mistakes, so check against the pack.", Modifier.padding(horizontal = 28.dp, vertical = 12.dp)) }
    }
    // Outside the list: inside it, the pop-up was only drawn once scrolled into view, so the button often did nothing
    if (newRecipe) {
        var name by remember { mutableStateOf("") }
        var portions by remember { mutableStateOf("2") }
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { newRecipe = false }, title = { Text("New recipe or meal") },
            text = { Column { TextFieldRow("Name", name, { name = it }); NumField("Portions it makes", portions, { portions = it.filter(Char::isDigit) }, decimal = false) } },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = name.isNotBlank(), onClick = {
                scope.launch { val id = vm.newRecipe(name.trim(), portions.toIntOrNull()?.coerceAtLeast(1) ?: 1); newRecipe = false; nav.push(Route.RecipeEditor(id)) }
            }) { Text("Create") } },
            dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { newRecipe = false }) { Text("Cancel") } })
    }
}

@Composable
private fun FoodRow(title: String, sub: String, uk: Boolean, mine: Boolean, mfr: Boolean, fav: Boolean?, onFav: () -> Unit, owner: String? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(top = 2.dp))
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (sub.startsWith("Recipe")) { Tag("Recipe", OneUi.Green); owner?.let { PersonTag(it) } }
                else if (mine) Tag("Your entry", OneUi.Purple)
                else { if (uk) Tag("UK", OneUi.Blue); Tag(if (mfr) "Manufacturer" else "Community", if (mfr) OneUi.Green else OneUi.Orange) }
            }
        }
        if (fav != null) IconButton(onClick = onFav) {
            Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favourite", tint = if (fav) OneUi.Red else Muted)
        }
    }
}

@Composable
fun PortionScreen(vm: AppViewModel, r: Route.Portion) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val food = r.food
    var grams by remember { mutableStateOf(f0(food.servingG ?: 100.0).replace(",", "")) }
    var meal by remember { mutableStateOf(r.meal) }
    var minute by remember {
        mutableStateOf(if (r.day == Dates.today() && r.meal == uk.matty77o.leanline.ui.mealForNow()) Dates.nowMinute()
            else when (r.meal) { Meal.BREAKFAST -> 8 * 60; Meal.LUNCH -> 12 * 60 + 30; Meal.DINNER -> 18 * 60 + 30; Meal.SNACKS -> if (r.day == Dates.today()) Dates.nowMinute() else 15 * 60 })
    }
    val g = grams.toDoubleUk()
    val per100 = food.per100()
    val n = g?.let { Nutrition.forQuantity(per100, it) }
    val check = Nutrition.check(per100)
    val impossible = Nutrition.impossibilities(per100, food.isLiquid)
    val unit = if (food.isLiquid) "ml" else "g"
    val mfr = food.reliability.startsWith("Manufacturer")

    val fxP = uk.matty77o.leanline.ui.focusNutrient()
    val fvP = fxP?.let { m -> n?.let { uk.matty77o.leanline.engine.TodayRings.foodValue(m, it.carbs, it.sugars, it.fat, it.satFat, it.salt, it.protein, it.fibre) } }
    SubPage(AppViewModel.displayName(food), { nav.pop() }, food.packageSize) {
        item { FoodGlucoseCard(vm, food.id.takeIf { it != 0L }, AppViewModel.displayName(food)) }
        item { SwapsCard(food, r) }
        item {
            AppCard {
                if (fxP != null && fvP != null) {
                    // The big ring's nutrient comes first; calories underneath.
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(if (fxP == uk.matty77o.leanline.engine.TodayRings.Metric.SALT || fvP < 10) f1(fvP) else f0(fvP), style = MaterialTheme.typography.displaySmall, color = OneUi.Blue)
                        Text(" g ${fxP.label.lowercase()}", style = MaterialTheme.typography.titleMedium, color = Muted, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    Text("${n?.let { f0(it.kcal) } ?: "-"} kcal", style = MaterialTheme.typography.titleMedium, color = Muted)
                } else Row(verticalAlignment = Alignment.Bottom) {
                    Text(n?.let { f0(it.kcal) } ?: "-", style = MaterialTheme.typography.displaySmall, color = OneUi.Blue)
                    Text(" kcal", style = MaterialTheme.typography.titleMedium, color = Muted, modifier = Modifier.padding(bottom = 6.dp))
                }
                Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    listOf(Triple("Protein", n?.protein, OneUi.Blue), Triple("Carbs", n?.carbs, OneUi.Teal), Triple("Fat", n?.fat, OneUi.Amber), Triple("Sugars", n?.sugars, OneUi.Pink))
                        .forEach { (l, v, c) ->
                            Column(Modifier.weight(1f)) {
                                Text(v?.let { "${f1(it)} g" } ?: "-", style = MaterialTheme.typography.titleMedium, color = c)
                                Text(l, style = MaterialTheme.typography.bodySmall, color = Muted)
                            }
                        }
                }
            }
        }
        item {
            AppCard {
                CardTitle("Amount")
                NumField("Amount", grams, { grams = it }, suffix = unit, error = g == null || g <= 0)
                var spoons by remember { mutableStateOf(false) }
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { spoons = true }) { Text("🥄 Measured it in spoons?") }
                if (spoons) SpoonGuideDialog(onDismiss = { spoons = false }) { grams = f0(it).replace(",", ""); spoons = false }
                // Packs that count pieces ("2 pigs in blankets", "3 slices of ham"): how many did you have?
                PieceCounter(food, onGrams = { grams = String.format(java.util.Locale.UK, "%.1f", it).removeSuffix(".0") }) { g, noun ->
                    scope.launch { vm.saveFoodNow(food.copy(servingG = g, servingLabel = "1 $noun (${String.format(java.util.Locale.UK, "%.0f", g)} g)")) }
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    food.servingG?.let { s ->
                        Pill("½ serving", false) { grams = f0(s / 2).replace(",", "") }
                        Pill("1 serving", false) { grams = f0(s).replace(",", "") }
                    }
                    Pill("100 $unit", false) { grams = "100" }
                }
                food.servingLabel?.let { Note("Pack serving: $it") }
                Spacer(Modifier.height(18.dp))
                uk.matty77o.leanline.ui.TimeChip(minute, "Eaten at") { minute = it }
                Spacer(Modifier.height(18.dp))
                Text("Meal", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Meal.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        pair.forEach { m -> Pill(m.label, m == meal, Modifier.weight(1f)) { meal = m } }
                    }
                }
            }
        }
        item {
            AppCard {
                CardTitle("Nutrition", "per 100 $unit · this amount")
                listOf(
                    Triple("Energy", per100.kcal, n?.kcal) to "kcal", Triple("Energy", per100.kj, n?.kj) to "kJ",
                    Triple("Fat", per100.fat, n?.fat) to "g", Triple("  of which saturates", per100.satFat, n?.satFat) to "g",
                    Triple("Carbohydrate", per100.carbs, n?.carbs) to "g", Triple("  of which sugars", per100.sugars, n?.sugars) to "g",
                    Triple("Fibre", per100.fibre, n?.fibre) to "g", Triple("Protein", per100.protein, n?.protein) to "g", Triple("Salt", per100.salt, n?.salt) to "g"
                ).forEach { (t, u) ->
                    Row(Modifier.padding(vertical = 7.dp)) {
                        Text(t.first, Modifier.weight(1.5f), style = MaterialTheme.typography.bodyLarge)
                        Text("${f2(t.second)} $u", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.End)
                        Text(t.third?.let { "${f2(it)} $u" } ?: "-", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), textAlign = TextAlign.End)
                    }
                }
            }
        }
        item {
            AppCard {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (food.source == "MANUAL") Tag("Entered by you", OneUi.Purple)
                    else {
                        Tag(if (food.ukConfirmed) "Sold in the UK" else "Not confirmed as UK", if (food.ukConfirmed) OneUi.Blue else OneUi.Red)
                        Tag(if (mfr) "Manufacturer data" else "Community data", if (mfr) OneUi.Green else OneUi.Orange)
                    }
                }
                Note(food.reliability)
                food.lastVerifiedEpochSec?.let { Note("Source last updated ${Dates.uk(it / 86400)}") }
                if (!food.ukConfirmed && food.source != "MANUAL") Note("Not tagged as sold in the UK. This may be a non-UK version, so check the label.")
                if (!check.ok) Text("⚠ ${check.message}", style = MaterialTheme.typography.bodyMedium, color = OneUi.Orange, modifier = Modifier.padding(top = 8.dp))
                impossible.forEach { Text("⚠ $it", style = MaterialTheme.typography.bodyMedium, color = OneUi.Red, modifier = Modifier.padding(top = 4.dp)) }
                Text("Correct this food", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(50)).clickable {
                        nav.push(Route.ManualFood(meal, r.day, food, "Your correction is saved to your food library, and shared with your household if household sync is on."))
                    }.padding(vertical = 6.dp))
            }
        }
        item {
            uk.matty77o.leanline.ui.PillButton(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (r.recipeId != null) {
                    vm.addIngredient(r.recipeId, food, g!!)
                    while (nav.stack.lastOrNull() !is Route.RecipeEditor && nav.stack.isNotEmpty()) nav.pop()
                } else {
                    vm.logFood(food, g!!, meal, r.day, minute)
                    nav.home(Tab.DIARY); vm.selectedDay.value = r.day
                }
            }, enabled = g != null && g > 0, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(58.dp)) {
                Text(if (r.recipeId != null) "Add ${g?.let { f0(it) } ?: "-"} $unit to recipe" else n?.let { "Add " + (fvP?.let { v -> uk.matty77o.leanline.engine.TodayRings.foodText(fxP!!, v) } ?: "${f0(it.kcal)} kcal") + " to ${meal.label.lowercase()}" } ?: "Enter an amount", style = MaterialTheme.typography.titleMedium)
            }
            if (food.source == "RECIPE") uk.matty77o.leanline.ui.SoftPillButton(onClick = { nav.push(Route.RecipeEditor(food.id)) }, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Edit recipe") }
        }
    }
}

@Composable
fun ManualFoodScreen(vm: AppViewModel, r: Route.ManualFood) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val prefill = r.prefill
    fun s(v: Double?, key: String) = if (v == null || key in r.blanks) "" else v.toString()
    var name by remember { mutableStateOf(prefill?.name ?: "") }
    var brand by remember { mutableStateOf(prefill?.brand ?: "") }
    var serving by remember { mutableStateOf(prefill?.servingG?.toString() ?: "") }
    var liquid by remember { mutableStateOf(prefill?.isLiquid ?: false) }
    var kcal by remember { mutableStateOf(s(prefill?.kcal, "energy")) }
    var protein by remember { mutableStateOf(s(prefill?.protein, "protein")) }
    var fat by remember { mutableStateOf(s(prefill?.fat, "fat")) }
    var sat by remember { mutableStateOf(s(prefill?.satFat, "saturates")) }
    var carbs by remember { mutableStateOf(s(prefill?.carbs, "carbohydrate")) }
    var sugars by remember { mutableStateOf(s(prefill?.sugars, "sugars")) }
    var fibre by remember { mutableStateOf(s(prefill?.fibre, "fibre")) }
    var salt by remember { mutableStateOf(s(prefill?.salt, "salt")) }
    var polyols by remember { mutableStateOf(if ((prefill?.polyols ?: 0.0) > 0) prefill!!.polyols.toString() else "") }
    var confirmOdd by remember { mutableStateOf(false) }
    var scanStatus by remember { mutableStateOf<String?>(null) }
    var labelPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val context = LocalContext.current
    // The app declares the camera permission (for Lemy's exercise lock), so Android needs it granted before the
    // system camera can take a label photo for us.
    val labelCamPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scanStatus = if (granted) "Camera allowed. Tap \"Photograph nutrition label\" again." else "Camera permission is needed to photograph the label."
    }
    val labelCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val photoUri = labelPhotoUri
        if (!success || photoUri == null) {
            scanStatus = "No photo was taken."
        } else {
            scanStatus = "Reading the nutrition table…"
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val image = try { InputImage.fromFilePath(context, photoUri) } catch (e: Exception) {
                scanStatus = "Couldn't open that photo. Try again."
                recognizer.close()
                null
            }
            image?.let { input ->
                recognizer.process(input)
                .addOnSuccessListener { result ->
                    val lines = result.textBlocks.flatMap { it.lines }.mapNotNull { l ->
                        l.boundingBox?.let { b -> uk.matty77o.leanline.engine.OcrLine(l.text, b.left, b.top, b.right, b.bottom) }
                    }
                    val reading = NutritionLabelOcr.readLabel(lines, result.text)
                    val values = reading.values
                    val unit = if (liquid) "ml" else "g"
                    val labels = listOf("energy" to "kcal", "fat" to "fat", "saturates" to "saturates", "carbohydrate" to "carbs",
                        "sugars" to "sugars", "fibre" to "fibre", "protein" to "protein", "salt" to "salt")
                    val seen = labels.filter { it.first in values }.joinToString(", ") { (k, n) ->
                        if (k == "energy") "${f1(values[k]!!)} kcal" else "$n ${f2(values[k]!!)} g" }
                    if (values.isEmpty()) {
                        scanStatus = reading.note
                    } else if (!reading.safe) {
                        // Not sure these are per 100: show what was read, but don't put it in the boxes.
                        scanStatus = reading.note + "\nRead: " + seen
                    } else {
                        values["energy"]?.let { kcal = f1(it) }
                        values["protein"]?.let { protein = f2(it) }
                        values["fat"]?.let { fat = f2(it) }
                        values["saturates"]?.let { sat = f2(it) }
                        values["carbohydrate"]?.let { carbs = f2(it) }
                        values["sugars"]?.let { sugars = f2(it) }
                        values["fibre"]?.let { fibre = f2(it) }
                        values["salt"]?.let { salt = f2(it) }
                        confirmOdd = false
                        val missing = labels.filter { it.first !in values }.map { it.second }
                        scanStatus = "Filled ${values.size} of 8 per 100 $unit" +
                            (if (missing.isNotEmpty()) ", left blank: ${missing.joinToString()}" else "") + ". " + reading.note
                    }
                    recognizer.close()
                }
                .addOnFailureListener {
                    scanStatus = "Couldn't read that photo. Try again with better lighting."
                    recognizer.close()
                }
            }
        }
    }

    val per100 = Nutrients(kcal.toDoubleUk() ?: 0.0, protein.toDoubleUk() ?: 0.0, fat.toDoubleUk() ?: 0.0, sat.toDoubleUk() ?: 0.0,
        carbs.toDoubleUk() ?: 0.0, sugars.toDoubleUk() ?: 0.0, fibre.toDoubleUk() ?: 0.0, salt.toDoubleUk() ?: 0.0, polyols.toDoubleUk() ?: 0.0)
    val required = name.isNotBlank() && listOf(kcal, protein, fat, carbs).all { it.toDoubleUk() != null }
    val check = Nutrition.check(per100)
    val impossible = Nutrition.impossibilities(per100, liquid)
    val odd = !check.ok || impossible.isNotEmpty()
    val unit = if (liquid) "ml" else "g"

    SubPage(if ((prefill?.id ?: 0L) != 0L) "Correct food" else "Enter from the label", { nav.pop() }) {
        if (r.note != null) item { AppCard { Text(r.note, style = MaterialTheme.typography.bodyLarge, color = OneUi.Blue) } }
        item {
            AppCard {
                CardTitle("Product")
                TextFieldRow("Name *", name, { name = it })
                TextFieldRow("Brand or shop", brand, { brand = it })
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("It's a drink (per 100 ml)", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Switch(liquid, { liquid = it })
                }
                NumField("Serving size (optional)", serving, { serving = it }, suffix = unit)
                prefill?.barcode?.let { Note("Barcode $it") }
                uk.matty77o.leanline.ui.PillButton(onClick = {
                    if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED) { labelCamPerm.launch(android.Manifest.permission.CAMERA); return@PillButton }
                    val directory = File(context.cacheDir, "nutrition-labels").apply { mkdirs() }
                    val photo = File(directory, "label-" + System.currentTimeMillis() + ".jpg")
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", photo)
                    labelPhotoUri = uri
                    labelCamera.launch(uri)
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("Photograph nutrition label")
                }
                scanStatus?.let { Note(it) }
            }
        }
        item {
            AppCard {
                CardTitle("Per 100 $unit")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField("Energy kcal *", kcal, { kcal = it; confirmOdd = false }, Modifier.weight(1f))
                    NumField("Protein g *", protein, { protein = it; confirmOdd = false }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField("Fat g *", fat, { fat = it; confirmOdd = false }, Modifier.weight(1f))
                    NumField("Saturates g", sat, { sat = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField("Carbs g *", carbs, { carbs = it; confirmOdd = false }, Modifier.weight(1f))
                    NumField("Sugars g", sugars, { sugars = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField("Fibre g", fibre, { fibre = it; confirmOdd = false }, Modifier.weight(1f))
                    NumField("Salt g", salt, { salt = it }, Modifier.weight(1f))
                }
                NumField("Polyols g (if listed)", polyols, { polyols = it; confirmOdd = false })
                Note("UK labels list carbohydrate without fibre. On a US-style label, subtract the fibre from \"total carbohydrate\".")
                if (required) {
                    KeyValue("Energy from the nutrients", "${f1(check.computedKcal)} kcal", check.message, if (check.ok) OneUi.Green else OneUi.Orange)
                    impossible.forEach { Text("⚠ $it", color = OneUi.Red, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
        item {
            uk.matty77o.leanline.ui.PillButton(onClick = {
                if (odd && !confirmOdd) { confirmOdd = true; return@PillButton }
                val f = FoodEntity(id = prefill?.id ?: 0, name = name.trim(), brand = brand.trim(), barcode = prefill?.barcode,
                    servingG = serving.toDoubleUk()?.takeIf { it > 0 }, servingLabel = null, packageSize = prefill?.packageSize, isLiquid = liquid,
                    kcal = per100.kcal, protein = per100.protein, fat = per100.fat, satFat = per100.satFat, carbs = per100.carbs,
                    sugars = per100.sugars, fibre = per100.fibre, salt = per100.salt, polyols = per100.polyols, source = "MANUAL",
                    reliability = if (prefill != null && prefill.source == "OFF") "Entered by you (corrected from Open Food Facts)" else "Entered by you",
                    ukConfirmed = true, imageUrl = prefill?.imageUrl, lastVerifiedEpochSec = System.currentTimeMillis() / 1000, favourite = prefill?.favourite ?: false)
                scope.launch { val id = vm.saveFoodNow(f); nav.replace(Route.Portion(f.copy(id = id), r.meal, r.day, r.recipeId)) }
            }, enabled = required, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(58.dp)) {
                Text(if (odd && confirmOdd) "Save anyway: I've checked the label" else if (odd) "Check the values" else "Save food", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}


/** Your own CGM response to this food, the last few times you had it. Information only, never advice. */
@Composable
private fun FoodGlucoseCard(vm: AppViewModel, foodId: Long?, name: String) {
    var s by remember(foodId, name) { mutableStateOf<uk.matty77o.leanline.engine.FoodGlucose.Summary?>(null) }
    androidx.compose.runtime.LaunchedEffect(foodId, name) { s = runCatching { vm.foodGlucose(foodId, name) }.getOrNull() }
    val sum = s ?: return
    AppCard {
        CardTitle("Your glucose with this", "${sum.count}×")
        val rise = sum.avgRise
        uk.matty77o.leanline.ui.KeyValue("On average", "${String.format(java.util.Locale.UK, "%.1f", sum.avgBefore)} → ${String.format(java.util.Locale.UK, "%.1f", sum.avgPeak)} mmol/L",
            "Highest reading in the 2 hours after, the last ${sum.count} time${if (sum.count == 1) "" else "s"} you had it",
            if (rise >= 3) OneUi.Red else if (rise >= 1.5) OneUi.Orange else OneUi.Green)
        sum.times.forEach { t ->
            val d = java.time.Instant.ofEpochMilli(t.atMs).atZone(Dates.zone)
            Text("${Dates.uk(d.toLocalDate().toEpochDay())} ${Dates.time(d.hour * 60 + d.minute)}: ${String.format(java.util.Locale.UK, "%.1f", t.before)} → ${String.format(java.util.Locale.UK, "%.1f", t.peak)}" +
                if (t.withOther) " (with other food)" else "", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Note("From your CGM, for your information only. Other food, activity and insulin all play a part. Not treatment or insulin advice; talk to your diabetes team about patterns.")
    }
}


/** Spoons to grams: pick what it is, which spoon, level or heaped, and how many. "Use" puts the grams in. */
@Composable
fun SpoonGuideDialog(onDismiss: () -> Unit, onUse: ((Double) -> Unit)? = null) {
    var ing by remember { mutableStateOf(uk.matty77o.leanline.engine.SpoonGuide.ALL.first()) }
    var spoon by remember { mutableStateOf(uk.matty77o.leanline.engine.SpoonGuide.Spoon.TSP) }
    var heaped by remember { mutableStateOf(false) }
    var count by remember { mutableStateOf("1") }
    val n = count.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 50 }
    val g = n?.let { uk.matty77o.leanline.engine.SpoonGuide.grams(ing, spoon, it, heaped) }
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onDismiss, title = { Text("Spoons to grams") },
        text = {
            androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item { uk.matty77o.leanline.ui.PillRow(uk.matty77o.leanline.engine.SpoonGuide.Spoon.entries.map { it.label.replace("spoon", " sp.").replace("Tea sp.", "Tsp").replace("Table sp.", "Tbsp").replace("Dessert sp.", "Dsp") },
                    uk.matty77o.leanline.engine.SpoonGuide.Spoon.entries.indexOf(spoon)) { spoon = uk.matty77o.leanline.engine.SpoonGuide.Spoon.entries[it] } }
                item { uk.matty77o.leanline.ui.PillRow(listOf("Level", "Heaped"), if (heaped) 1 else 0) { heaped = it == 1 } }
                item { uk.matty77o.leanline.ui.NumberDial("How many", count, { count = it }, "spoons", OneUi.Blue, step = 0.5, decimals = 1, min = 0.5, max = 50.0, start = 1.0) }
                item {
                    if (n != null && g != null) uk.matty77o.leanline.ui.ResultPanel(
                        "≈ " + (if (g < 10) String.format(java.util.Locale.UK, "%.1f", g) else uk.matty77o.leanline.ui.f0(g)) + " g",
                        "${ing.name} · ${if (heaped) "heaped" else "level"}", OneUi.Green)
                    else Text(if (n == null) "Type how many spoons." else "There's no reliable figure for a heaped ${spoon.label.lowercase()} of ${ing.name.lowercase()}. Heaped can be nearly double level, so weigh it if it matters.",
                        style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(vertical = 6.dp))
                }
                uk.matty77o.leanline.engine.SpoonGuide.ALL.forEach { i -> item {
                    Row(Modifier.fillMaxWidth().clickable { ing = i }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.RadioButton(i == ing, { ing = i })
                        Text(i.name, Modifier.weight(1f))
                        Text("${String.format(java.util.Locale.UK, "%.1f", i.levelTsp)} g/tsp", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                } }
                item { uk.matty77o.leanline.ui.MoreText("UK spoons: teaspoon 5 ml, dessertspoon 10 ml, tablespoon 15 ml, level unless heaped. Spoonfuls vary, so scales are best when it matters.") }
            }
        },
        confirmButton = { if (onUse != null) uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = g != null, onClick = { g?.let(onUse) }) { Text("Use ${g?.let { uk.matty77o.leanline.ui.f0(it) } ?: ""} g") }
            else uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDismiss) { Text("Done") } },
        dismissButton = { if (onUse != null) uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDismiss) { Text("Cancel") } })
}


/**
 * Healthier swaps: similar UK products from Open Food Facts with less of your focus nutrient (or fewer calories),
 * at least 15% less and no more than 10% more calories. Only looked up when you tap; values are the products' own.
 */
@Composable
private fun SwapsCard(food: uk.matty77o.leanline.data.FoodEntity, r: Route.Portion) {
    val nav = LocalNav.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var state by remember { mutableStateOf<List<uk.matty77o.leanline.net.FoundProduct>?>(null) }
    var busy by remember { mutableStateOf(false) }
    val fx = uk.matty77o.leanline.ui.focusNutrient()
    fun value(kcal: Double?, sugars: Double?, fat: Double?, satFat: Double?, salt: Double?, carbs: Double?): Double? = when (fx) {
        uk.matty77o.leanline.engine.TodayRings.Metric.SUGARS -> sugars
        uk.matty77o.leanline.engine.TodayRings.Metric.FAT -> fat
        uk.matty77o.leanline.engine.TodayRings.Metric.SAT_FAT -> satFat
        uk.matty77o.leanline.engine.TodayRings.Metric.SALT -> salt
        uk.matty77o.leanline.engine.TodayRings.Metric.CARBS -> carbs
        else -> kcal
    }
    val what = if (fx != null && fx in setOf(uk.matty77o.leanline.engine.TodayRings.Metric.SUGARS, uk.matty77o.leanline.engine.TodayRings.Metric.FAT,
            uk.matty77o.leanline.engine.TodayRings.Metric.SAT_FAT, uk.matty77o.leanline.engine.TodayRings.Metric.SALT, uk.matty77o.leanline.engine.TodayRings.Metric.CARBS))
        fx.label.lowercase() else "calories"
    val mine = value(food.kcal, food.sugars, food.fat, food.satFat, food.salt, food.carbs) ?: food.kcal
    AppCard(padding = 16.dp) {
        if (state == null) uk.matty77o.leanline.ui.SoftPillButton(onClick = {
            busy = true
            scope.launch {
                val core = uk.matty77o.leanline.engine.PantryStock.core(food.name)
                state = runCatching { uk.matty77o.leanline.net.OpenFoodFacts.searchUk(uk.matty77o.leanline.lemy.LemyBrain.searchTerms(food.name)) }.getOrDefault(emptyList())
                    .filter { p -> p.kcal != null && p.barcode != food.barcode && (food.barcode != null || p.name != food.name) }
                    .filter { p -> val c = uk.matty77o.leanline.engine.PantryStock.core(p.name); (c intersect core).size >= minOf(2, core.size).coerceAtLeast(1) }
                    .mapNotNull { p -> value(p.kcal, p.sugars, p.fat, p.satFat, p.salt, p.carbs)?.let { v -> p to v } }
                    .filter { (p, v) -> v <= mine * 0.85 && (p.kcal ?: 0.0) <= food.kcal * 1.10 }
                    .sortedBy { it.second }.take(5).map { it.first }
                busy = false
            }
        }, enabled = !busy) { Text(if (busy) "Looking for healthier swaps…" else "🔄  Look for healthier swaps") }
        else {
            CardTitle("Healthier swaps")
            if (state!!.isEmpty()) Text("No similar UK product with noticeably less $what turned up.", color = Muted)
            state!!.forEach { p ->
                val v = value(p.kcal, p.sugars, p.fat, p.satFat, p.salt, p.carbs) ?: 0.0
                val pct = if (mine > 0) (1 - v / mine) * 100 else 0.0
                Row(Modifier.fillMaxWidth().clickable { nav.push(Route.Portion(p.toFood(), r.meal, r.day, r.recipeId)) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(listOf(p.brand, p.name).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
                        Text("${f0(p.kcal ?: 0.0)} kcal per 100 ${if (p.nutritionPer100ml) "ml" else "g"}", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Text("${f0(pct)}% less $what", color = OneUi.Green, style = MaterialTheme.typography.labelLarge)
                }
            }
            Note("From Open Food Facts, per 100 g or ml. Check the pack.")
        }
    }
}
