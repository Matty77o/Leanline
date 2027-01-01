package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.FoodEntity
import uk.matty77o.leanline.data.PantryItemEntity
import uk.matty77o.leanline.engine.SnackAdvisor
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.ButtonText
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.TextFieldRow
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.toDoubleUk

private val PLACES = listOf("FRIDGE" to "🧊 Fridge", "FREEZER" to "❄️ Freezer", "CUPBOARD" to "🗄️ Cupboard")

/** What have I got: fridge, freezer and cupboard. Feeds Lemy's snack swaps and makes recipes quick to build. */
@Composable
fun PantryScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by vm.pantry.collectAsState()
    var place by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<PantryItemEntity?>(null) }
    var recipeFor by remember { mutableStateOf<PantryItemEntity?>(null) }
    var ateSome by remember { mutableStateOf<PantryItemEntity?>(null) }
    var typing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var snacksOnly by remember { mutableStateOf(false) }

    fun scan() = scanBarcode(ctx, onCode = { code ->
        status = "Looking up $code…"
        scope.launch {
            val (saved, found) = runCatching { vm.lookupBarcode(code) }.getOrDefault(null to null)
            val food: FoodEntity? = saved ?: found?.toFood()
            status = null
            if (food == null) { status = "Couldn't find $code. Type it in from the label instead."; typing = true }
            else editing = vm.pantryFrom(food, PLACES[place].first, null, SnackAdvisor.looksLikeSnack(food.name))
        }
    }, onError = { status = it })

    SubPage("What have I got", { nav.pop() }, "Fridge, freezer and cupboard, so ${uk.matty77o.leanline.lemy.LemyName.value} can suggest from what's in") {
        // Top: search, then where, then add and share. One block so the spacing is even, all at the same height.
        item {
            var shareOpen by remember { mutableStateOf(false) }
            val hasStock = items.any { uk.matty77o.leanline.engine.PantryStock.inStock(uk.matty77o.leanline.engine.PantryStock.Item(it.name, it.brand, it.barcode, it.portionG, it.packG, it.count, it.gramsLeft)) }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.material3.TextField(query, { query = it }, singleLine = true, shape = RoundedCornerShape(50),
                    placeholder = { Text("Search everything", maxLines = 1) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) androidx.compose.material3.IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear search") } },
                    modifier = Modifier.fillMaxWidth(), colors = uk.matty77o.leanline.ui.filledFieldColors())
                if (query.isBlank() && !snacksOnly) PillRow(PLACES.map { it.second }, place) { place = it }
                // Tick to see only snacks (everywhere), the ones Lemy can suggest.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).clickable { snacksOnly = !snacksOnly }) {
                    androidx.compose.material3.Checkbox(snacksOnly, { snacksOnly = it })
                    Text("Only show snacks", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    val n = items.count { it.isSnack && uk.matty77o.leanline.engine.PantryStock.inStock(uk.matty77o.leanline.engine.PantryStock.Item(it.name, it.brand, it.barcode, it.portionG, it.packG, it.count, it.gramsLeft)) }
                    Text("$n in", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(end = 12.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    uk.matty77o.leanline.ui.PillButton(onClick = { scan() }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.QrCodeScanner, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); ButtonText("Scan")
                    }
                    uk.matty77o.leanline.ui.TonalPillButton(onClick = { typing = true }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Add, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); ButtonText("Type it in")
                    }
                    if (hasStock) androidx.compose.foundation.layout.Box {
                        androidx.compose.material3.FilledTonalIconButton(onClick = { shareOpen = true }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Share, "Share or export what you've got", Modifier.size(20.dp))
                        }
                        PantryShareMenu(vm, shareOpen) { shareOpen = false }
                    }
                }
                // Back from the shops: photograph the receipt and fill What have I got in one go (needs the Worker's AI photos part).
                val rctx = androidx.compose.ui.platform.LocalContext.current
                var receipt by remember { mutableStateOf(false) }
                if (remember { receiptAvailable(rctx) }) uk.matty77o.leanline.ui.TonalPillButton(onClick = { receipt = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text("🧾  Scan a shopping receipt")
                }
                if (receipt) ReceiptScan(vm) { receipt = false }
            }
        }
        status?.let { s -> item { Text(s, color = Muted, modifier = Modifier.padding(horizontal = 24.dp)) } }
        val stock = { i: PantryItemEntity -> uk.matty77o.leanline.engine.PantryStock.Item(i.name, i.brand, i.barcode, i.portionG, i.packG, i.count, i.gramsLeft) }
        item {
            uk.matty77o.leanline.ui.OutlinePillButton(onClick = { nav.push(uk.matty77o.leanline.ui.Route.WorldRecipes) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("🌍  Recipe ideas from what you've got") }
        }
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        val searching = words.isNotEmpty()
        val everywhere = searching || snacksOnly
        val all = (if (searching) items.filter { i -> val t = (i.name + " " + i.brand).lowercase(); words.all { it in t } }
            else if (snacksOnly) items else items.filter { it.place == PLACES[place].first }).filter { !snacksOnly || it.isSnack }
        val here = all.filter { uk.matty77o.leanline.engine.PantryStock.inStock(stock(it)) }
        val usedUp = all.filterNot { uk.matty77o.leanline.engine.PantryStock.inStock(stock(it)) }
        if (here.isEmpty()) item {
            if (!snacksOnly && !searching) uk.matty77o.leanline.ui.EmptyState(PLACES[place].second.substringBefore(' '), "Nothing in the ${PLACES[place].second.substringAfter(' ').lowercase()} yet", "Scan a barcode or type something in, and Lemy can suggest meals from what's in.")
            else AppCard { Text(if (snacksOnly) "No snacks in stock${if (searching) " match \"${query.trim()}\"" else ""}. Tick \"It's a snack\" on an item to add it." else if (searching) "Nothing in stock matches \"${query.trim()}\"." else "Nothing in the ${PLACES[place].second.substringAfter(' ').lowercase()} yet. Scan a barcode or type something in.", color = Muted) }
        }
        here.forEach { i ->
            item(key = i.id) {
                // Swipe left to remove (with Undo), right to edit.
                uk.matty77o.leanline.ui.SwipeCard(onRemove = { vm.deletePantryWithUndo(i) }, onEdit = { editing = i }, onClick = { editing = i }) {
                    val g = i.portion(); val k = g / 100
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(listOf(i.brand, i.name).filter { it.isNotBlank() }.distinct().joinToString(" · "), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (everywhere) Text(PLACES.firstOrNull { it.first == i.place }?.second ?: i.place, style = MaterialTheme.typography.labelMedium, color = OneUi.Blue)
                            Text("${if (i.portionG != null) "Per ${f0(g)} g" else "Per 100 g"}: ${f0(i.kcal * k)} kcal · ${"%.1f".format(i.carbs * k)} g carbs · ${"%.1f".format(i.sugars * k)} g sugar",
                                color = Muted, style = MaterialTheme.typography.bodyMedium)
                            if (i.isSnack) androidx.compose.foundation.layout.Box(Modifier.padding(top = 6.dp)) { uk.matty77o.leanline.ui.Tag("Snack", OneUi.Green) }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("×${i.count}", style = MaterialTheme.typography.titleMedium, color = OneUi.Blue)
                            uk.matty77o.leanline.engine.PantryStock.left(stock(i))?.let { Text("${f0(it)} g left", style = MaterialTheme.typography.labelMedium, color = Muted) }
                        }
                    }
                    // How full it is, when the size is known.
                    val l = uk.matty77o.leanline.engine.PantryStock.left(stock(i)); val full = uk.matty77o.leanline.engine.PantryStock.unit(stock(i))?.times(maxOf(i.count, 1))
                    if (l != null && full != null && i.gramsLeft != null) androidx.compose.material3.LinearProgressIndicator(progress = { (l / full).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(6.dp).clip(RoundedCornerShape(50)), color = OneUi.Blue)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Logging takes the amount off automatically.
                        uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.logFood(vm.pantryFood(i), g, Meal.SNACKS, Dates.today()) }) { ButtonText("Eat one") }
                        uk.matty77o.leanline.ui.SoftPillButton(onClick = { ateSome = i }) { ButtonText("Ate some") }
                        uk.matty77o.leanline.ui.SoftPillButton(onClick = { recipeFor = i }) { ButtonText("Add to recipe") }
                    }
                }
            }
        }
        if (usedUp.isNotEmpty()) item {
            AppCard {
                CardTitle("Used up")
                Text("${uk.matty77o.leanline.lemy.LemyName.value} won't suggest these. Restock when you buy more, or remove them.", style = MaterialTheme.typography.bodySmall, color = Muted)
                usedUp.forEach { i -> androidx.compose.runtime.key(i.id) {
                    uk.matty77o.leanline.ui.SwipeRow(onRemove = { vm.deletePantryWithUndo(i) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(i.name, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.savePantry(i.copy(count = 1, gramsLeft = uk.matty77o.leanline.engine.PantryStock.unit(stock(i)))) }) { ButtonText("Restock") }
                    }
                    }
                } }
            }
        }
        val snacks = vm.snacksInStock()
        if (snacks.isNotEmpty()) item {
            AppCard {
                CardTitle("${uk.matty77o.leanline.lemy.LemyName.value}'s lightest snacks in")
                snacks.sortedBy { it.sugars }.take(4).forEach { s ->
                    Text("${s.name}: ${f0(s.kcal)} kcal, ${"%.1f".format(s.sugars)} g sugar", modifier = Modifier.padding(vertical = 3.dp))
                }
                Text("Ask ${uk.matty77o.leanline.lemy.LemyName.value} when a craving hits and ${uk.matty77o.leanline.lemy.LemyP.theyll} pick a swap from these.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (typing) PantryEditDialog(PantryItemEntity(place = PLACES[place].first, name = "", kcal = 0.0, protein = 0.0, fat = 0.0, carbs = 0.0, sugars = 0.0), isNew = true,
        onDismiss = { typing = false }, onSave = { vm.savePantry(it); typing = false })
    editing?.let { e -> PantryEditDialog(e, isNew = e.id == 0L, onDismiss = { editing = null }, onSave = { vm.savePantry(it); editing = null },
        onRemove = if (e.id == 0L) null else ({ vm.deletePantryWithUndo(e); editing = null })) }
    recipeFor?.let { r -> AddToRecipeDialog(vm, r) { recipeFor = null } }
    ateSome?.let { i -> AteSomeDialog(vm, i) { ateSome = null } }
}

@Composable
private fun PantryEditDialog(start: PantryItemEntity, isNew: Boolean, onDismiss: () -> Unit, onSave: (PantryItemEntity) -> Unit, onRemove: (() -> Unit)? = null) {
    var name by remember { mutableStateOf(start.name) }
    var brand by remember { mutableStateOf(start.brand) }
    var portion by remember { mutableStateOf(start.portionG?.let { f0(it) } ?: "") }
    var count by remember { mutableStateOf(start.count.toString()) }
    var pack by remember { mutableStateOf(start.packG?.let { f0(it) } ?: "") }
    var left by remember { mutableStateOf(start.gramsLeft?.let { f0(it) } ?: "") }
    var kcal by remember { mutableStateOf(if (isNew && start.kcal == 0.0) "" else "%.1f".format(start.kcal)) }
    var carbs by remember { mutableStateOf(if (isNew && start.carbs == 0.0) "" else "%.1f".format(start.carbs)) }
    var sugars by remember { mutableStateOf(if (isNew && start.sugars == 0.0) "" else "%.1f".format(start.sugars)) }
    var protein by remember { mutableStateOf(if (isNew && start.protein == 0.0) "" else "%.1f".format(start.protein)) }
    var fat by remember { mutableStateOf(if (isNew && start.fat == 0.0) "" else "%.1f".format(start.fat)) }
    var snack by remember { mutableStateOf(start.isSnack) }
    var place by remember { mutableIntStateOf(PLACES.indexOfFirst { it.first == start.place }.coerceAtLeast(0)) }
    // Nutrition comes from the label or a scanned product: nothing is filled in by guesswork.
    val ok = name.isNotBlank() && kcal.toDoubleUk() != null && carbs.toDoubleUk() != null && sugars.toDoubleUk() != null
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add to What have I got" else "Edit item") },
        text = {
            androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item { PillRow(PLACES.map { it.second }, place) { place = it } }
                item { TextFieldRow("Name", name, { name = it }) }
                item { TextFieldRow("Brand (optional)", brand, { brand = it }) }
                item { Text("Per 100 g, from the label", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp)) }
                item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumField("kcal", kcal, { kcal = it }, Modifier.weight(1f)); NumField("Carbs g", carbs, { carbs = it }, Modifier.weight(1f)) } }
                item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumField("Sugars g", sugars, { sugars = it }, Modifier.weight(1f)); NumField("Protein g", protein, { protein = it }, Modifier.weight(1f)) } }
                item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumField("Fat g", fat, { fat = it }, Modifier.weight(1f)); NumField("How many", count, { count = it }, Modifier.weight(1f)) } }
                item { NumField("One bar/bag/pot (g)", portion, { portion = it }, suffix = "g") }
                item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Pack size", pack, { pack = it }, Modifier.weight(1f), suffix = "g")
                    NumField("Amount left", left, { left = it }, Modifier.weight(1f), suffix = "g") } }
                item { Text("Leave Amount left empty to go by the count. Logging food, and recipes you eat, take it off automatically.",
                    style = MaterialTheme.typography.bodySmall, color = Muted) }
                item { Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(snack, { snack = it }); Text("It's a snack (${uk.matty77o.leanline.lemy.LemyName.value} can suggest it)") } }
            }
        },
        confirmButton = {
            uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = ok, onClick = {
                onSave(start.copy(place = PLACES[place].first, name = name.trim(), brand = brand.trim(), portionG = portion.toDoubleUk()?.takeIf { it > 0 },
                    count = count.toIntOrNull()?.coerceAtLeast(0) ?: 1, packG = pack.toDoubleUk()?.takeIf { it > 0 }, gramsLeft = left.toDoubleUk()?.coerceAtLeast(0.0)
                        ?: if (isNew) (pack.toDoubleUk() ?: portion.toDoubleUk())?.let { u -> u * (count.toIntOrNull() ?: 1) } else null,
                    kcal = kcal.toDoubleUk() ?: 0.0, carbs = carbs.toDoubleUk() ?: 0.0,
                    sugars = sugars.toDoubleUk() ?: 0.0, protein = protein.toDoubleUk() ?: 0.0, fat = fat.toDoubleUk() ?: 0.0, isSnack = snack))
            }) { Text("Save") }
        },
        dismissButton = { androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            if (onRemove != null) uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = onRemove) { Text("Remove") }
            uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDismiss) { Text("Cancel") } } })
}

@Composable
private fun AddToRecipeDialog(vm: AppViewModel, item: PantryItemEntity, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var recipes by remember { mutableStateOf<List<uk.matty77o.leanline.data.RecipeName>>(emptyList()) }
    var grams by remember { mutableStateOf(item.portionG?.let { f0(it) } ?: "100") }
    var newName by remember { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(Unit) { recipes = vm.recipeNames() }
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onDone, title = { Text("Add ${item.name} to a recipe") },
        text = {
            // Scrolls, so a long list of recipes never squashes the boxes at the bottom
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                uk.matty77o.leanline.ui.NumberDial("Amount", grams, { grams = it }, "grams", uk.matty77o.leanline.ui.OneUi.Green, step = 5.0, max = 5000.0,
                    hint = item.portionG?.let { "portion ${f0(it)} g" })
                if (recipes.isNotEmpty()) Text("Add it to", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 4.dp))
                recipes.forEach { r ->
                    uk.matty77o.leanline.ui.SoftPillButton(onClick = { grams.toDoubleUk()?.let { vm.addPantryToRecipe(item, r.id, it) }; onDone() }, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // The name wraps if it needs to; the person's tag always keeps its full width
                            Text(r.name, modifier = Modifier.weight(1f, fill = false))
                            uk.matty77o.leanline.ui.PersonTag(vm.ownerOf(r))
                        } }
                }
                Spacer(Modifier.height(4.dp))
                TextFieldRow("Or start a new recipe", newName, { newName = it })
            }
        },
        confirmButton = {
            uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = newName.isNotBlank() && grams.toDoubleUk() != null, onClick = {
                scope.launch { val id = vm.newRecipe(newName.trim(), 1); vm.addPantryToRecipe(item, id, grams.toDoubleUk()!!); onDone() }
            }) { Text("New recipe") }
        },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDone) { Text("Close") } })
}

/** Log any amount of something from What have I got (it comes off what's left, like Eat one). */
@Composable
private fun AteSomeDialog(vm: AppViewModel, item: PantryItemEntity, onDone: () -> Unit) {
    var grams by remember { mutableStateOf(item.portionG?.let { f0(it).replace(",", "") } ?: "") }
    val meals = Meal.entries
    var meal by remember { mutableStateOf(meals.indexOf(uk.matty77o.leanline.ui.mealForNow()).coerceAtLeast(0)) }
    val g = grams.toDoubleUk()?.takeIf { it > 0 }
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onDone, title = { Text("How much ${item.name} did you have?") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumField("Amount", grams, { grams = it }, suffix = "g")
                // Quick picks: half, one or two portions, when the portion size is known
                item.portionG?.let { p ->
                    PillRow(listOf("½", "1", "2").map { "$it portion" + if (it == "2") "s" else "" }, -1) { k ->
                        grams = f0(p * listOf(0.5, 1.0, 2.0)[k]).replace(",", "") }
                }
                uk.matty77o.leanline.ui.ResultPanel(g?.let { "${f0(item.kcal * it / 100)} kcal" } ?: "– kcal", "${f0(item.kcal)} kcal per 100 g", uk.matty77o.leanline.ui.OneUi.Orange)
                PillRow(meals.map { it.label }, meal) { meal = it }
            }
        },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = g != null, onClick = { g?.let { vm.logFood(vm.pantryFood(item), it, meals[meal], Dates.today()) }; onDone() }) { Text("Log it") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDone) { Text("Cancel") } })
}
