package uk.matty77o.leanline.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.FoodEntity
import uk.matty77o.leanline.data.FoodLogEntity
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.engine.Nutrients
import uk.matty77o.leanline.engine.Nutrition
import uk.matty77o.leanline.net.FoundProduct
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OCard
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Pill
import uk.matty77o.leanline.ui.ScreenHeader
import uk.matty77o.leanline.ui.SearchState
import uk.matty77o.leanline.ui.SkeletonRows
import uk.matty77o.leanline.ui.Tag
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.f2
import uk.matty77o.leanline.ui.toDoubleUk

private val ALL_FIELDS = setOf("energy", "protein", "fat", "saturates", "carbohydrate", "sugars", "fibre", "salt")

private sealed interface FoodMode {
    data object Diary : FoodMode
    data class Add(val meal: Meal) : FoodMode
    data class Portion(val food: FoodEntity, val meal: Meal) : FoodMode
    data class Manual(val meal: Meal, val prefill: FoodEntity?, val note: String?, val blanks: Set<String> = emptySet()) : FoodMode
}

@Composable
fun FoodScreen(vm: AppViewModel) {
    var mode by remember { mutableStateOf<FoodMode>(FoodMode.Diary) }
    BackHandler(mode != FoodMode.Diary) {
        mode = when (val m = mode) { is FoodMode.Portion -> FoodMode.Add(m.meal); is FoodMode.Manual -> FoodMode.Add(m.meal); else -> FoodMode.Diary }
    }
    when (val m = mode) {
        FoodMode.Diary -> Diary(vm) { mode = FoodMode.Add(it) }
        is FoodMode.Add -> AddFood(vm, m.meal, onClose = { mode = FoodMode.Diary },
            onPick = { mode = FoodMode.Portion(it, m.meal) },
            onManual = { pre, note, blanks -> mode = FoodMode.Manual(m.meal, pre, note, blanks) })
        is FoodMode.Portion -> Portion(vm, m.food, m.meal, onBack = { mode = FoodMode.Add(m.meal) },
            onEdit = { mode = FoodMode.Manual(m.meal, m.food, "Correcting a saved food. Your change is saved to your library.") },
            onDone = { mode = FoodMode.Diary })
        is FoodMode.Manual -> ManualFood(vm, m.prefill, m.note, m.blanks, onBack = { mode = FoodMode.Add(m.meal) },
            onSaved = { mode = FoodMode.Portion(it, m.meal) })
    }
}

@Composable
fun DaySwitcher(day: Long, onShift: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onShift(-1) }) { Icon(Icons.Filled.KeyboardArrowLeft, "Previous day") }
        Text("${Dates.friendly(day)} · ${Dates.uk(day)}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        IconButton(onClick = { onShift(1) }, enabled = day < Dates.today()) { Icon(Icons.Filled.KeyboardArrowRight, "Next day") }
    }
}

@Composable
private fun Diary(vm: AppViewModel, onAdd: (Meal) -> Unit) {
    val day by vm.selectedDay.collectAsState()
    val logs by vm.dayLogs.collectAsState()
    val total = Nutrients.sum(logs.map { it.nutrients() })
    LazyColumn {
        item { ScreenHeader("Food", "${f0(total.kcal)} kcal · P ${f0(total.protein)} g · F ${f0(total.fat)} g · C ${f0(total.carbs)} g") }
        item { DaySwitcher(day) { vm.shiftDay(it) } }
        Meal.entries.forEach { meal ->
            val items = logs.filter { it.meal == meal.name }
            item(key = meal.name) {
                OCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(meal.label, style = MaterialTheme.typography.titleLarge)
                            Text("${f0(items.sumOf { it.kcal })} kcal · P ${f0(items.sumOf { it.protein })} · F ${f0(items.sumOf { it.fat })} · C ${f0(items.sumOf { it.carbs })} · S ${f0(items.sumOf { it.sugars })}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(onClick = { onAdd(meal) }) { Icon(Icons.Filled.Add, null); Text("Add") }
                    }
                    items.forEach { LogRow(it) { vm.deleteLog(it) } }
                    if (items.isEmpty()) TextButton(onClick = { vm.copyMeal(day - 1, meal, day) }) { Text("Copy yesterday's ${meal.label.lowercase()}") }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun LogRow(l: FoodLogEntity, onDelete: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(l.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${f0(l.grams)} g · ${Dates.time(l.minuteOfDay)} · P ${f1(l.protein)} F ${f1(l.fat)} C ${f1(l.carbs)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("${f0(l.kcal)} kcal", style = MaterialTheme.typography.labelLarge)
        if (confirm) TextButton(onClick = onDelete) { Text("Delete", color = OneUi.Red) }
        else IconButton(onClick = { confirm = true }) { Icon(Icons.Filled.Delete, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

fun scanBarcode(ctx: Context, onCode: (String) -> Unit, onError: (String) -> Unit) {
    val opts = GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
        .enableAutoZoom().build()
    GmsBarcodeScanning.getClient(ctx, opts).startScan()
        .addOnSuccessListener { b -> b.rawValue?.let(onCode) ?: onError("Couldn't read that barcode") }
        .addOnFailureListener { onError(it.message ?: "Scanner unavailable") }
}

@Composable
private fun AddFood(vm: AppViewModel, meal: Meal, onClose: () -> Unit, onPick: (FoodEntity) -> Unit, onManual: (FoodEntity?, String?, Set<String>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var local by remember { mutableStateOf<List<FoodEntity>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    val search by vm.search.collectAsState()
    LaunchedEffect(q) { local = vm.searchLocal(q) }
    LaunchedEffect(Unit) { vm.search.value = SearchState.Idle }

    fun handleFound(found: FoundProduct) {
        val f = found.toFood()
        if (found.usable) onPick(f) else onManual(f, "Open Food Facts is missing ${found.missing.joinToString()}. Please copy those from the pack.", found.missing.toSet())
    }

    LazyColumn {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 40.dp, start = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Close") }
                Text("Add to ${meal.label.lowercase()}", style = MaterialTheme.typography.headlineSmall)
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search your foods or UK products") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true, shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { vm.searchOnline(q) }))
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        status = "Opening scanner…"
                        scanBarcode(ctx, { code ->
                            status = "Looking up $code…"
                            scope.launch {
                                try {
                                    val (saved, found) = vm.lookupBarcode(code)
                                    status = null
                                    when {
                                        saved != null -> onPick(saved)
                                        found != null -> handleFound(found.copy(barcode = found.barcode ?: code))
                                        else -> onManual(FoodEntity(name = "", barcode = code, kcal = 0.0, protein = 0.0, fat = 0.0, satFat = 0.0, carbs = 0.0,
                                            sugars = 0.0, fibre = 0.0, salt = 0.0, source = "MANUAL", reliability = "Entered by you"),
                                            "Barcode $code isn't on Open Food Facts UK yet. Enter it from the label and it'll be saved for next time.", ALL_FIELDS)
                                    }
                                } catch (e: Exception) { status = e.message ?: "Lookup failed. Check your connection." }
                            }
                        }, { status = it })
                    }, Modifier.weight(1f)) { Text("Scan barcode") }
                    OutlinedButton(onClick = { vm.searchOnline(q) }, Modifier.weight(1f), enabled = q.isNotBlank()) { Text("Search UK") }
                    OutlinedButton(onClick = { onManual(null, null, emptySet()) }, Modifier.weight(1f)) { Text("Manual") }
                }
                status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = OneUi.Blue) }
            }
        }
        if (local.isNotEmpty()) {
            item { Text(if (q.isBlank()) "Favourites and recent" else "Your foods", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 24.dp, top = 8.dp)) }
            items(local, key = { "l" + it.id }) { f ->
                FoodRow(AppViewModel.displayName(f), "${f0(f.kcal)} kcal/100${if (f.isLiquid) "ml" else "g"}" + (f.servingG?.let { " · serving ${f0(it)} g" } ?: ""),
                    f.ukConfirmed, f.source == "MANUAL", f.reliability.startsWith("Manufacturer"), f.favourite,
                    onFav = { vm.toggleFavourite(f) }) { onPick(f) }
            }
        }
        item {
            when (val s = search) {
                SearchState.Loading -> OCard { Text("Searching UK products…", style = MaterialTheme.typography.titleMedium); SkeletonRows() }
                is SearchState.Error -> OCard { Text(s.message, color = OneUi.Red) }
                is SearchState.Results -> Text(
                    if (s.items.isEmpty()) "No UK products found for “${s.query}”. Try fewer words, or add it manually."
                    else "UK products from Open Food Facts (${s.items.size})",
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 24.dp, top = 12.dp, end = 24.dp))
                SearchState.Idle -> {}
            }
        }
        val results = (search as? SearchState.Results)?.items.orEmpty()
        items(results, key = { "o" + (it.barcode ?: it.name) }) { p ->
            FoodRow(listOf(p.brand, p.name).filter { it.isNotBlank() }.joinToString(" · "),
                (p.kcal?.let { "${f0(it)} kcal/100${if (p.isLiquid) "ml" else "g"}" } ?: "energy not stated") + (p.quantity?.let { " · $it" } ?: ""),
                p.ukConfirmed, false, p.manufacturerData, null, onFav = {}) { handleFound(p) }
        }
        item {
            Text("Product data: Open Food Facts (ODbL), filtered to products sold in the UK. Community data can contain mistakes, so check against the pack.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
        }
    }
}

@Composable
private fun FoodRow(title: String, sub: String, uk: Boolean, mine: Boolean, mfr: Boolean, fav: Boolean?, onFav: () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (mine) Tag("Your entry", OneUi.Purple)
                else { if (uk) Tag("UK", OneUi.Blue); Tag(if (mfr) "Manufacturer" else "Community", if (mfr) OneUi.Green else OneUi.Orange) }
            }
        }
        if (fav != null) IconButton(onClick = onFav) {
            Icon(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favourite", tint = if (fav) OneUi.Red else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Portion(vm: AppViewModel, food: FoodEntity, initialMeal: Meal, onBack: () -> Unit, onEdit: () -> Unit, onDone: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var grams by remember { mutableStateOf(f0(food.servingG ?: 100.0).replace(",", "")) }
    var meal by remember { mutableStateOf(initialMeal) }
    val g = grams.toDoubleUk()
    val per100 = food.per100()
    val n = g?.let { Nutrition.forQuantity(per100, it) }
    val check = Nutrition.check(per100)
    val impossible = Nutrition.impossibilities(per100, food.isLiquid)
    val unit = if (food.isLiquid) "ml" else "g"
    LazyColumn {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 40.dp, start = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.Close, "Back") }
                Text(AppViewModel.displayName(food), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f), maxLines = 2)
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Correct this food") }
            }
        }
        item {
            OCard {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (food.source == "MANUAL") Tag("Entered by you", OneUi.Purple)
                    else {
                        Tag(if (food.ukConfirmed) "Sold in the UK" else "Not confirmed as UK", if (food.ukConfirmed) OneUi.Blue else OneUi.Red)
                        Tag(if (food.reliability.startsWith("Manufacturer")) "Manufacturer data" else "Community data",
                            if (food.reliability.startsWith("Manufacturer")) OneUi.Green else OneUi.Orange)
                    }
                }
                Text(food.reliability, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                food.lastVerifiedEpochSec?.let { Text("Source last updated ${Dates.uk(it / 86400)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                food.packageSize?.let { Text("Pack: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (!food.ukConfirmed && food.source != "MANUAL")
                    Text("This product isn't tagged as sold in the UK, so it may be a non-UK version. Check the label.", style = MaterialTheme.typography.bodySmall, color = OneUi.Red)
                if (!check.ok || impossible.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    if (!check.ok) Text("⚠ ${check.message}", style = MaterialTheme.typography.bodySmall, color = OneUi.Orange)
                    impossible.forEach { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = OneUi.Red) }
                }
            }
        }
        item {
            OCard {
                CardTitle("How much?")
                NumField("Amount", grams, { grams = it }, suffix = unit, error = g == null || g <= 0)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    food.servingG?.let { s ->
                        Pill("½ serving", false) { grams = f0(s / 2).replace(",", "") }
                        Pill("1 serving" + (food.servingLabel?.let { " ($it)" } ?: ""), false) { grams = f0(s).replace(",", "") }
                    }
                    Pill("100 $unit", false) { grams = "100" }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Meal.entries.forEach { m -> Pill(m.label, m == meal, Modifier.weight(1f)) { meal = m } } }
            }
        }
        item {
            OCard {
                Row { Text("", Modifier.weight(1.4f)); Text("per 100 $unit", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium); Text("this amount", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(vertical = 6.dp))
                listOf(
                    Triple("Energy (kcal)", per100.kcal, n?.kcal), Triple("Energy (kJ)", per100.kj, n?.kj),
                    Triple("Fat (g)", per100.fat, n?.fat), Triple("  saturates (g)", per100.satFat, n?.satFat),
                    Triple("Carbohydrate (g)", per100.carbs, n?.carbs), Triple("  of which sugars (g)", per100.sugars, n?.sugars),
                    Triple("Fibre (g)", per100.fibre, n?.fibre), Triple("Protein (g)", per100.protein, n?.protein),
                    Triple("Salt (g)", per100.salt, n?.salt)
                ).forEach { (label, a, b) ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text(label, Modifier.weight(1.4f), style = MaterialTheme.typography.bodyMedium)
                        Text(f2(a), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(b?.let { f2(it) } ?: "-", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }
        item {
            Button(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                vm.logFood(food, g!!, meal); onDone()
            }, enabled = g != null && g > 0, modifier = Modifier.fillMaxWidth().padding(16.dp).height(54.dp)) {
                Text(n?.let { "Add ${f0(it.kcal)} kcal to ${meal.label.lowercase()}" } ?: "Enter an amount")
            }
        }
    }
}

@Composable
private fun ManualFood(vm: AppViewModel, prefill: FoodEntity?, note: String?, blanks: Set<String>, onBack: () -> Unit, onSaved: (FoodEntity) -> Unit) {
    val scope = rememberCoroutineScope()
    fun s(v: Double?, key: String) = if (v == null || key in blanks) "" else v.toString()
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

    val per100 = Nutrients(kcal.toDoubleUk() ?: 0.0, protein.toDoubleUk() ?: 0.0, fat.toDoubleUk() ?: 0.0, sat.toDoubleUk() ?: 0.0,
        carbs.toDoubleUk() ?: 0.0, sugars.toDoubleUk() ?: 0.0, fibre.toDoubleUk() ?: 0.0, salt.toDoubleUk() ?: 0.0, polyols.toDoubleUk() ?: 0.0)
    val required = name.isNotBlank() && listOf(kcal, protein, fat, carbs).all { it.toDoubleUk() != null }
    val check = Nutrition.check(per100)
    val impossible = Nutrition.impossibilities(per100, liquid)
    val unit = if (liquid) "ml" else "g"

    LazyColumn {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 40.dp, start = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.Close, "Back") }
                Text(if (prefill?.id ?: 0L != 0L) "Correct food" else "Enter from the label", style = MaterialTheme.typography.headlineSmall)
            }
        }
        if (note != null) item { OCard { Text(note, style = MaterialTheme.typography.bodyMedium, color = OneUi.Blue) } }
        item {
            OCard {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Product name *") }, singleLine = true, shape = RoundedCornerShape(16.dp))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(brand, { brand = it }, Modifier.fillMaxWidth(), label = { Text("Brand / shop") }, singleLine = true, shape = RoundedCornerShape(16.dp))
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("It's a drink (values per 100 ml)", Modifier.weight(1f)); Switch(liquid, { liquid = it })
                }
                NumField("Serving size (optional)", serving, { serving = it }, suffix = unit)
                prefill?.barcode?.let { Text("Barcode $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
        item {
            OCard {
                CardTitle("Per 100 $unit (UK label)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Energy kcal *", kcal, { kcal = it; confirmOdd = false }, Modifier.weight(1f))
                    NumField("Protein g *", protein, { protein = it; confirmOdd = false }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Fat g *", fat, { fat = it; confirmOdd = false }, Modifier.weight(1f))
                    NumField("Saturates g", sat, { sat = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Carbohydrate g *", carbs, { carbs = it; confirmOdd = false }, Modifier.weight(1f))
                    NumField("of which sugars g", sugars, { sugars = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Fibre g", fibre, { fibre = it; confirmOdd = false }, Modifier.weight(1f))
                    NumField("Salt g", salt, { salt = it }, Modifier.weight(1f))
                }
                NumField("Polyols g (if listed)", polyols, { polyols = it; confirmOdd = false })
                Text("UK labels list carbohydrate without fibre. On US-style labels \"total carbohydrate\" includes fibre, so subtract the fibre first.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                if (required) {
                    Spacer(Modifier.height(8.dp))
                    KeyValue("Energy from nutrients", "${f1(check.computedKcal)} kcal", check.message, if (check.ok) OneUi.Green else OneUi.Orange)
                    impossible.forEach { Text("⚠ $it", color = OneUi.Red, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        item {
            val odd = !check.ok || impossible.isNotEmpty()
            Button(onClick = {
                if (odd && !confirmOdd) { confirmOdd = true; return@Button }
                val f = FoodEntity(id = prefill?.id ?: 0, name = name.trim(), brand = brand.trim(), barcode = prefill?.barcode,
                    servingG = serving.toDoubleUk()?.takeIf { it > 0 }, servingLabel = null, packageSize = prefill?.packageSize, isLiquid = liquid,
                    kcal = per100.kcal, protein = per100.protein, fat = per100.fat, satFat = per100.satFat, carbs = per100.carbs,
                    sugars = per100.sugars, fibre = per100.fibre, salt = per100.salt, polyols = per100.polyols, source = "MANUAL",
                    reliability = if (prefill != null && prefill.source == "OFF") "Entered by you (corrected from Open Food Facts)" else "Entered by you",
                    ukConfirmed = true, imageUrl = prefill?.imageUrl, lastVerifiedEpochSec = System.currentTimeMillis() / 1000,
                    favourite = prefill?.favourite ?: false)
                scope.launch { val id = vm.saveFoodNow(f); onSaved(f.copy(id = id)) }
            }, enabled = required, modifier = Modifier.fillMaxWidth().padding(16.dp).height(54.dp)) {
                Text(if (odd && confirmOdd) "Save anyway: I've checked the label" else if (odd) "Check values" else "Save food")
            }
        }
    }
}
