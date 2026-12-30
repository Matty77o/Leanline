package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.toDoubleUk

/**
 * You logged something that isn't in What have I got. Where's it from, and how much is left? Then it goes in, so next
 * time it comes off automatically. Eaten out or a takeaway: it won't ask about that food again.
 */
@Composable
fun StockAskDialog(vm: AppViewModel, a: AppViewModel.StockAsk) {
    val places = listOf("FRIDGE" to "🧊 Fridge", "FREEZER" to "❄️ Freezer", "CUPBOARD" to "🗄️ Cupboard")
    var place by remember(a) { mutableIntStateOf(-1) }
    val packGuess = remember(a) { a.food.packageSize?.let { uk.matty77o.leanline.engine.PlanParse.packGrams(it) } }
    var pack by remember(a) { mutableStateOf(packGuess?.let { f0(it).replace(",", "") } ?: "") }
    var packs by remember(a) { mutableStateOf("1") }
    var left by remember(a) { mutableStateOf(packGuess?.let { f0((it - a.gramsEaten).coerceAtLeast(0.0)).replace(",", "") } ?: "") }
    var leftEdited by remember(a) { mutableStateOf(false) }
    val unit = if (uk.matty77o.leanline.engine.Liquids.isLiquid(a.food.name, a.food.isLiquid)) "ml" else "g"

    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { vm.askStock.value = null },
        title = { Text("Where's the ${a.food.name} from?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("It isn't in What have I got. Add it, and what's left comes off automatically next time you have some.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
                PillRow(places.map { it.second }, place) { place = it }
                if (place >= 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Pack size", pack, {
                            pack = it
                            // Until you type the amount left yourself, it follows the pack size minus what you just had.
                            if (!leftEdited) it.toDoubleUk()?.let { p -> left = f0(((packs.toIntOrNull() ?: 1) * p - a.gramsEaten).coerceAtLeast(0.0)).replace(",", "") }
                        }, Modifier.weight(1f), suffix = unit)
                        NumField("Packs", packs, {
                            packs = it
                            if (!leftEdited) pack.toDoubleUk()?.let { p -> left = f0(((it.toIntOrNull() ?: 1) * p - a.gramsEaten).coerceAtLeast(0.0)).replace(",", "") }
                        }, Modifier.weight(1f), decimal = false)
                    }
                    NumField("Left now (after you had ${f0(a.gramsEaten)} $unit)", left, { left = it; leftEdited = true }, Modifier.fillMaxWidth(), suffix = unit)
                    Text("Leave a box empty if you don't know. 0 left puts it under Used up, ready to restock.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.neverAskStock(a.food.id) }, modifier = Modifier.padding(top = 2.dp)) {
                    Text("Eaten out or takeaway, don't ask for this")
                }
            }
        },
        confirmButton = {
            uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = place >= 0, onClick = {
                vm.addAskedToPantry(a, places[place].first, pack.toDoubleUk(), packs.toIntOrNull() ?: 1, left.toDoubleUk())
            }) { Text("Add") }
        },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { vm.askStock.value = null }) { Text("Not now") } })
}
