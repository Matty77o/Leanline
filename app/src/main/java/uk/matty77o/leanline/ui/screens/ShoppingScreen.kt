package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.RecipeName
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.SubPage

@Composable
fun ShoppingScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val items by vm.shopping.collectAsState()
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var recipes by remember { mutableStateOf<List<RecipeName>>(emptyList()) }
    var batches by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { recipes = vm.recipeNames() }

    val skipped by vm.skipped.collectAsState()
    val pantry by vm.pantry.collectAsState()
    val stockOf = { p: uk.matty77o.leanline.data.PantryItemEntity -> uk.matty77o.leanline.engine.PantryStock.Item(p.name, p.brand, p.barcode, p.portionG, p.packG, p.count, p.gramsLeft) }
    val left = items.count { !it.done }
    SubPage("Shopping list", { nav.pop() }, if (items.isEmpty()) "Add items or a recipe's ingredients" else "$left to get · ${items.size - left} done", look = uk.matty77o.leanline.ui.Tools.Shopping) {
        item {
            AppCard {
                CardTitle("Add an item")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.TextField(name, { name = it }, label = { Text("Item") }, singleLine = true, modifier = Modifier.weight(1.6f), shape = RoundedCornerShape(16.dp), colors = uk.matty77o.leanline.ui.filledFieldColors())
                    androidx.compose.material3.TextField(amount, { amount = it }, label = { Text("Amount") }, singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), colors = uk.matty77o.leanline.ui.filledFieldColors())
                }
                uk.matty77o.leanline.ui.PillButton(onClick = { vm.addShopping(name, amount); name = ""; amount = "" }, enabled = name.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Add to list") }
            }
        }
        item(key = "runningout") { RunningOutCard(vm, pantry.size, items.size) }
        if (items.isEmpty()) item { uk.matty77o.leanline.ui.EmptyState("🛒", "Your list is empty", "Add things above, send a recipe's ingredients here, or plan the week's meals and Lemy fills it in.") }
        if (recipes.isNotEmpty()) item {
            AppCard {
                CardTitle("Add a recipe's ingredients")
                Text("How many batches?", style = MaterialTheme.typography.labelLarge, color = Muted)
                PillRow(listOf("1", "2", "3"), batches) { batches = it }
                recipes.forEach { r ->
                    Column(Modifier.fillMaxWidth().clickable { vm.addRecipeToShopping(r.id, r.name, batches + 1) }.padding(vertical = 10.dp)) {
                        Text(r.name, style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.padding(top = 4.dp)) { uk.matty77o.leanline.ui.PersonTag(vm.ownerOf(r)) }
                    }
                }
                Note("Ingredients with the same name are merged. Anything you've already got in What have I got is left off, or just the extra you need is added.")
            }
        }
        if (skipped.isNotEmpty()) item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Already got, so not added", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.clearSkipped() }) { Text("Clear") }
                }
                skipped.forEach { k ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(k.name, style = MaterialTheme.typography.bodyLarge)
                            Text(k.why, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.addSkippedAnyway(k) }) { Text("Add anyway") }
                    }
                }
            }
        }
        if (items.isNotEmpty()) item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your list", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (items.any { it.done }) uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.clearDoneShopping() }) { Text("Clear ticked") }
                }
                items.forEach { i -> androidx.compose.runtime.key(i.id) {
                    // Swipe left to take it off the list (with Undo).
                    uk.matty77o.leanline.ui.SwipeRow(onRemove = { vm.deleteShoppingWithUndo(i) }, removeLabel = "Remove ${i.name}") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { vm.toggleShopping(i) }) {
                        Checkbox(i.done, { vm.toggleShopping(i) })
                        Column(Modifier.weight(1f)) {
                            Text(i.name, style = MaterialTheme.typography.bodyLarge,
                                textDecoration = if (i.done) TextDecoration.LineThrough else null,
                                color = if (i.done) Muted else MaterialTheme.colorScheme.onSurface)
                            val sub = listOfNotNull(i.amount.takeIf { it.isNotBlank() }, i.fromRecipe?.let { "for $it" }).joinToString(" · ")
                            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Muted)
                            // Added by hand or before stock was known: flag it if What have I got already has some.
                            if (!i.done && i.fromRecipe != "added anyway") uk.matty77o.leanline.engine.PantryStock.have(pantry, stockOf, i.name)?.let { h ->
                                val l = uk.matty77o.leanline.engine.PantryStock.left(stockOf(h))
                                Text("You've got ${h.name} in the ${h.place.lowercase()}" + (l?.let { ", ${if (it >= 1000) String.format(java.util.Locale.UK, "%.1f kg", it / 1000) else "${it.toInt()} g"} left" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.OneUi.Green)
                            }
                        }
                    }
                    }
                } }
                if (items.isNotEmpty()) Note("Tap to tick, swipe left to remove.")
            }
        }
    }
}

/** Things in What have I got that will run out in the next few days at the rate you use them (learned). Tap to add. */
@Composable
private fun RunningOutCard(vm: AppViewModel, pantryCount: Int, listCount: Int) {
    var list by remember(pantryCount, listCount) { mutableStateOf<List<uk.matty77o.leanline.engine.Learned.RunOut>>(emptyList()) }
    LaunchedEffect(pantryCount, listCount) { list = runCatching { vm.runningOut() }.getOrDefault(emptyList()) }
    if (list.isEmpty()) return
    AppCard {
        CardTitle("Running low soon", "learned from your diary")
        list.take(5).forEach { r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.name, style = MaterialTheme.typography.bodyLarge)
                    Text(if (r.daysLeft < 1) "Less than a day left" else "About ${uk.matty77o.leanline.ui.f0(r.daysLeft)} day${if (r.daysLeft >= 1.5) "s" else ""} left",
                        style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
                }
                uk.matty77o.leanline.ui.TonalPillButton(onClick = { vm.addShopping(r.name) }) { Text("Add") }
            }
        }
    }
}
