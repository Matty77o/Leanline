package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.RecipeItemEntity
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.engine.Recipes
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.RowDivider
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.TextFieldRow
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.ui.toDoubleUk

@Composable
fun RecipeEditorScreen(vm: AppViewModel, r: Route.RecipeEditor) {
    val nav = LocalNav.current
    val itemsFlow = remember(r.id) { vm.recipeItems(r.id) }
    val items by itemsFlow.collectAsState(initial = emptyList())
    var name by remember { mutableStateOf("") }
    var portions by remember { mutableStateOf("") }
    var cooked by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<RecipeItemEntity?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var lpUid by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(r.id, items.size, sharing) { if (!sharing) { kotlinx.coroutines.delay(300); lpUid = vm.recipeMeta(r.id)?.lpUid } }
    LaunchedEffect(r.id) {
        vm.food(r.id)?.let { name = it.name }
        vm.recipeMeta(r.id)?.let { portions = it.portions.toString(); cooked = it.cookedWeightG?.let { c -> f0(c).replace(",", "") } ?: "" }
        loaded = true
    }
    val total = Recipes.total(items.map { it.per100() to it.grams })
    val rawWeight = items.sumOf { it.grams }
    val weight = cooked.toDoubleUk()?.takeIf { it > 0 } ?: rawWeight
    val p = portions.toIntOrNull()?.coerceAtLeast(1) ?: 1

    SubPage(name.ifBlank { "Recipe" }, { if (loaded) vm.saveRecipeMeta(r.id, name.ifBlank { "My recipe" }, p, cooked.toDoubleUk()); nav.pop() }, "Changing any amount recalculates everything") {
        item {
            AppCard {
                val owners by vm.recipeOwners.collectAsState()
                owners[r.id]?.let { who ->
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                        Text("Made by  ", style = MaterialTheme.typography.bodyMedium, color = uk.matty77o.leanline.ui.Muted); uk.matty77o.leanline.ui.PersonTag(who)
                    }
                }
                TextFieldRow("Recipe name", name, { name = it })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField("Portions", portions, { portions = it.filter(Char::isDigit) }, Modifier.weight(1f), decimal = false)
                    NumField("Cooked weight (optional)", cooked, { cooked = it }, Modifier.weight(1f), suffix = "g")
                }
                Note("Cooked weight lets you weigh out portions after cooking, since water is lost or gained. Leave blank to use the raw ingredient weight (${f0(rawWeight)} g).")
            }
        }
        item {
            AppCard(padding = 8.dp) {
                Row(Modifier.padding(start = 14.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Ingredients", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.saveRecipeMeta(r.id, name.ifBlank { "My recipe" }, p, cooked.toDoubleUk()); nav.push(Route.AddFood(Meal.SNACKS, Dates.today(), recipeId = r.id)) }) {
                        Icon(Icons.Rounded.Add, null); Text("Add")
                    }
                }
                if (items.isEmpty()) Note("Add ingredients by searching, scanning their barcodes or entering them from the label.", Modifier.padding(14.dp))
                items.forEachIndexed { i, it -> androidx.compose.runtime.key(it.id) {
                    // Swipe left to remove (with Undo), right to change the amount.
                    uk.matty77o.leanline.ui.SwipeRow(onRemove = { vm.deleteIngredientWithUndo(it) }, onEdit = { editing = it }, editLabel = "Change") {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { editing = it }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(it.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("${f0(it.grams)} g · tap to change, swipe to remove", style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        val fxI = uk.matty77o.leanline.ui.focusNutrient()
                        val fvI = fxI?.let { f -> uk.matty77o.leanline.engine.TodayRings.foodValue(f, it.carbs, it.sugars, it.fat, it.satFat, it.salt, it.protein, it.fibre)?.times(it.grams / 100) }
                        Text(if (fxI != null && fvI != null) uk.matty77o.leanline.engine.TodayRings.foodText(fxI, fvI) else "${f0(it.kcal * it.grams / 100)} kcal", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                    }
                    }
                    if (i < items.size - 1) RowDivider(14.dp)
                } }
            }
        }
        if (items.isNotEmpty()) item {
            AppCard {
                CardTitle("Nutrition")
                uk.matty77o.leanline.ui.focusNutrient()?.let { f -> uk.matty77o.leanline.engine.TodayRings.foodValue(f, total.carbs, total.sugars, total.fat, total.satFat, total.salt, total.protein, total.fibre)?.let { v ->
                    KeyValue("${f.label} per portion", uk.matty77o.leanline.engine.TodayRings.foodText(f, v / p), "Whole recipe " + uk.matty77o.leanline.engine.TodayRings.foodText(f, v), OneUi.Blue) } }
                KeyValue("Whole recipe", "${f0(total.kcal)} kcal", "P ${f1(total.protein)} · F ${f1(total.fat)} · C ${f1(total.carbs)} · S ${f1(total.sugars)} g")
                KeyValue("Per portion (1 of $p)", "${f0(total.kcal / p)} kcal", "${f0(weight / p)} g · P ${f1(total.protein / p)} · F ${f1(total.fat / p)} · C ${f1(total.carbs / p)} g", OneUi.Blue)
                KeyValue("Per 100 g", "${f0(if (weight > 0) total.kcal * 100 / weight else 0.0)} kcal")
            }
        }
        item {
            uk.matty77o.leanline.ui.PillButton(onClick = { vm.saveRecipeMeta(r.id, name.ifBlank { "My recipe" }, p, cooked.toDoubleUk()); vm.message.value = "Recipe saved. Find it in your foods"; nav.pop() },
                shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(58.dp)) {
                Text("Save recipe", style = MaterialTheme.typography.titleMedium)
            }
        }
        item {
            val ctxShare = androidx.compose.ui.platform.LocalContext.current
            if (lpUid != null) Note("🟢 A LemyPoints recipe: logging it counts as a LemyPoints meal. Changing an ingredient makes it your own version.",
                Modifier.padding(horizontal = 24.dp))
            else if (items.isNotEmpty() && uk.matty77o.leanline.net.LemyPointsCloud.available(ctxShare))
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { sharing = true }, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Share to LemyPoints (optional)") }
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { confirmDelete = true }, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Delete recipe", color = uk.matty77o.leanline.ui.OneUi.Red) }
        }
    }
    if (sharing) ShareDialog(vm, r.id) { msg -> sharing = false; msg?.let { vm.message.value = it } }
    if (confirmDelete) uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete ${name.ifBlank { "this recipe" }}?") },
        text = { Text("The recipe and its ingredients are removed. Anything you've already logged from it stays in your diary.") },
        // Leaves without saving, so the recipe isn't put back
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { vm.deleteRecipe(r.id); confirmDelete = false; nav.pop() }) { Text("Delete") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { confirmDelete = false }) { Text("Cancel") } })
    editing?.let { item ->
        var g by remember(item.id) { mutableStateOf(f0(item.grams).replace(",", "")) }
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { editing = null }, title = { Text(item.name) },
            text = { NumField("Amount", g, { g = it }, suffix = "g") },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { g.toDoubleUk()?.takeIf { it > 0 }?.let { vm.updateIngredient(item.copy(grams = it)) }; editing = null }) { Text("Save") } },
            dismissButton = { androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { vm.deleteIngredientWithUndo(item); editing = null }) { Text("Remove") }
                uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { editing = null }) { Text("Cancel") } } })
    }
}
