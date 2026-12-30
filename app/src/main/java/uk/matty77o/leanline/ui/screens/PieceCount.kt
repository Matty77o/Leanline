package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.FoodEntity
import uk.matty77o.leanline.engine.PieceMath
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.Pill
import uk.matty77o.leanline.ui.toDoubleUk

private fun g1(v: Double) = if (v >= 10) String.format(java.util.Locale.UK, "%.0f", v) else String.format(java.util.Locale.UK, "%.1f", v)

/**
 * "How many?" for foods that come in pieces. Uses the pack's own serving (like "2 pigs in blankets, 46 g") when it can,
 * otherwise "Work it out" from the pack weight, or the weight or calories for a few pieces.
 * [onGrams] puts the total into the amount box. [onRemember] saves one piece as this food's serving (only if asked).
 */
@Composable
fun PieceCounter(food: FoodEntity, onGrams: (Double) -> Unit, onRemember: (Double, String) -> Unit) {
    val auto = remember(food.id, food.servingLabel, food.servingG) {
        PieceMath.count(food.servingLabel)?.let { c -> food.servingG?.let { g -> PieceMath.fromServing(g, c.n)?.let { it to c } } }
    }
    var perPiece by remember(auto) { mutableStateOf(auto?.first) }
    var noun by remember(auto) { mutableStateOf(auto?.second?.let { PieceMath.singular(it.noun) } ?: "piece") }
    var how by remember(auto) { mutableStateOf(auto?.let { "From the pack: ${g1(auto.second.n).removeSuffix(".0")} ${auto.second.noun} = ${g1(food.servingG ?: 0.0)} g" }) }
    var count by remember { mutableStateOf(1) }
    var open by remember { mutableStateOf(false) }
    val unit = if (uk.matty77o.leanline.engine.Liquids.isLiquid(food.name, food.isLiquid)) "ml" else "g"

    val pp = perPiece
    if (pp != null) {
        Text("How many? (1 = one $noun)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
            FilledTonalIconButton(onClick = { if (count > 1) { count--; onGrams(count * pp) } }) { Text("−", style = MaterialTheme.typography.titleLarge) }
            Text("$count", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            FilledTonalIconButton(onClick = { count++; onGrams(count * pp) }) { Text("+", style = MaterialTheme.typography.titleLarge) }
            Text("= ${g1(count * pp)} $unit", style = MaterialTheme.typography.titleMedium, color = Muted)
        }
        Text("1 $noun is about ${g1(pp)} $unit. ${how.orEmpty()}", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
    }
    uk.matty77o.leanline.ui.SoftPillButton(onClick = { open = true }) { Text(if (pp == null) "🔢 Comes in pieces? Work out one piece" else "🔢 Work it out differently") }

    if (open) WorkItOutDialog(food, noun, onDismiss = { open = false }) { g, n, why, remember ->
        perPiece = g; noun = n; how = why; count = 1; onGrams(g); open = false
        if (remember) onRemember(g, n)
    }
}

@Composable
private fun WorkItOutDialog(food: FoodEntity, noun0: String, onDismiss: () -> Unit, onDone: (Double, String, String, Boolean) -> Unit) {
    var way by remember { mutableStateOf(if (PieceMath.grams(food.packageSize) != null) 0 else 1) }
    var noun by remember { mutableStateOf(noun0) }
    var packG by remember { mutableStateOf(PieceMath.grams(food.packageSize)?.let { g1(it) } ?: "") }
    var pieces by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var keep by remember { mutableStateOf(false) }
    val n = pieces.toDoubleUk()
    val a = amount.toDoubleUk()
    val result: Double? = when (way) {
        0 -> packG.toDoubleUk()?.let { p -> n?.let { PieceMath.fromPack(p, it) } }
        1 -> a?.let { kc -> n?.let { PieceMath.fromKcal(kc, it, food.kcal) } }
        else -> a?.let { w -> n?.let { PieceMath.fromServing(w, it) } }
    }
    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onDismiss,
        title = { Text("Work out one piece") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Use whatever the pack tells you. Lemy just does the dividing.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp)) {
                    Pill("Pack weight", way == 0, Modifier.weight(1f)) { way = 0 }
                    Pill("Calories", way == 1, Modifier.weight(1f)) { way = 1 }
                    Pill("Weight", way == 2, Modifier.weight(1f)) { way = 2 }
                }
                androidx.compose.material3.TextField(noun, { noun = it.take(30) }, label = { Text("What's one called?") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                    val acc = uk.matty77o.leanline.ui.OneUi.Blue; val acc2 = uk.matty77o.leanline.ui.OneUi.Purple
                    when (way) {
                        0 -> {
                            uk.matty77o.leanline.ui.NumberTile("Whole pack", packG, { packG = it }, "g", acc, Modifier.weight(1f))
                            uk.matty77o.leanline.ui.NumberTile("How many in it", pieces, { pieces = it }, null, acc2, Modifier.weight(1f), decimal = false)
                        }
                        1 -> {
                            uk.matty77o.leanline.ui.NumberTile("Label says", amount, { amount = it }, "kcal", acc, Modifier.weight(1f))
                            uk.matty77o.leanline.ui.NumberTile("…for how many", pieces, { pieces = it }, null, acc2, Modifier.weight(1f))
                        }
                        else -> {
                            uk.matty77o.leanline.ui.NumberTile("Label says", amount, { amount = it }, "g", acc, Modifier.weight(1f))
                            uk.matty77o.leanline.ui.NumberTile("…for how many", pieces, { pieces = it }, null, acc2, Modifier.weight(1f))
                        }
                    }
                }
                if (way == 1) Text("Uses this food's ${g1(food.kcal)} kcal per 100 g.", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(10.dp))
                uk.matty77o.leanline.ui.ResultPanel(result?.let { "1 ${noun.ifBlank { "piece" }} ≈ ${g1(it)} g" } ?: "Fill in both numbers",
                    result?.let { "≈ ${g1(it * food.kcal / 100)} kcal each" }, uk.matty77o.leanline.ui.OneUi.Green)
                if (food.id != 0L) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Checkbox(keep, { keep = it })
                    Text("Remember this for next time", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            uk.matty77o.leanline.ui.DialogPill(danger = false, enabled = result != null, onClick = {
                val r = result ?: return@DialogPill
                val nm = noun.trim().ifBlank { "piece" }
                val why = when (way) {
                    0 -> "Worked out: ${packG} g pack ÷ $pieces."
                    1 -> "Worked out from $amount kcal for $pieces."
                    else -> "Worked out: $amount g ÷ $pieces."
                }
                onDone(r, nm, why, keep)
            }) { Text("Use it") }
        },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onDismiss) { Text("Cancel") } })
}
