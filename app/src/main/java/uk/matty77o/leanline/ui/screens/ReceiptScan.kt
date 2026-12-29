package uk.matty77o.leanline.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import uk.matty77o.leanline.net.FoodPhoto
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi

/** Whether "Scan a receipt" can be offered: it needs the Worker's AI photos part. */
fun receiptAvailable(ctx: android.content.Context) = FoodPhoto.configured(ctx) && FoodPhoto.feature(ctx, "photos") != false

private val PLACE_NAMES = mapOf("FRIDGE" to "🧊 Fridge", "FREEZER" to "❄️ Freezer", "CUPBOARD" to "🗄️ Cupboard")
private val PLACE_ORDER = listOf("FRIDGE", "FREEZER", "CUPBOARD")

/**
 * Photograph a shopping receipt: the AI reads the product names and how many, each is matched to a food you've saved
 * or UK food data, and you tick what to put in What have I got. Things on your shopping list are ticked off too.
 */
@Composable
fun ReceiptScan(vm: AppViewModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val photo = remember { java.io.File(FoodPhoto.photoDir(ctx), "receipt-${System.currentTimeMillis()}.jpg") }
    val uri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", photo) }
    var stage by remember { mutableStateOf("camera") }   // camera → reading → check | error
    var error by remember { mutableStateOf<String?>(null) }
    var shop by remember { mutableStateOf<String?>(null) }
    val lines = remember { mutableStateListOf<AppViewModel.ReceiptLine>() }
    val picked = remember { mutableStateListOf<Boolean>() }
    var names by remember { mutableStateOf<List<String>>(emptyList()) }

    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (!ok || !photo.exists() || photo.length() == 0L) { photo.delete(); onClose(); return@rememberLauncherForActivityResult }
        stage = "reading"
        scope.launch {
            runCatching {
                val (s, items) = FoodPhoto.receipt(ctx, photo)
                shop = s; names = items.map { it.first }
                val matched = vm.receiptLines(items)
                lines.clear(); lines.addAll(matched)
                picked.clear(); picked.addAll(matched.map { it.food != null })
                stage = if (matched.isEmpty()) { error = "No food or drink found on that receipt. Try again with the whole receipt flat and in good light."; "error" } else "check"
            }.onFailure { error = it.message ?: "Couldn't read the receipt"; stage = "error" }
            photo.delete()   // the receipt photo isn't kept
        }
    }
    LaunchedEffect(Unit) { take.launch(uri) }

    when (stage) {
        "reading" -> uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = {}, title = { Text("Reading your receipt…") },
            text = { Column { uk.matty77o.leanline.ui.SkeletonRows(4); Note("Only product names and how many are read. Prices aren't.") } },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onClose) { Text("Cancel") } })
        "error" -> uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onClose, title = { Text("Couldn't read it") },
            text = { Text(error ?: "") },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onClose) { Text("OK") } })
        "check" -> {
            val n = picked.count { it }
            uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onClose,
                title = { Text(shop?.let { "Your $it shop" } ?: "Your shopping") },
                text = {
                    Column {
                        Text("Tick what to put in What have I got, and tap where it goes to change it.", style = MaterialTheme.typography.bodySmall, color = Muted)
                        LazyColumn(Modifier.heightIn(max = 420.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            itemsIndexed(lines) { i, l ->
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable(enabled = l.food != null) { picked[i] = !picked[i] }.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(picked[i], { picked[i] = it }, enabled = l.food != null)
                                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                        Text((if (l.qty > 1) "${l.qty} × " else "") + l.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(l.food?.let { f -> "as " + f.name + (if (f.source == "COFID_2021") " (UK food data)" else "") } ?: "No match: add this one with Scan or Type it in",
                                            style = MaterialTheme.typography.bodySmall, color = if (l.food != null) Muted else OneUi.Orange, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (l.food != null) Text(PLACE_NAMES[l.place] ?: l.place, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                            .clickable { lines[i] = l.copy(place = PLACE_ORDER[(PLACE_ORDER.indexOf(l.place) + 1) % PLACE_ORDER.size]) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }
                        Note("Nutrition comes from your saved foods or UK food data (CoFID), never from the receipt. Check a match if it looks wrong. Things on your shopping list that you bought are ticked off.")
                    }
                },
                confirmButton = {
                    uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = {
                        scope.launch {
                            val (added, ticked) = vm.applyReceipt(lines.filterIndexed { i, _ -> picked[i] }, names)
                            vm.message.value = listOfNotNull(
                                "Added $added to What have I got".takeIf { added > 0 },
                                "ticked $ticked off your shopping list".takeIf { ticked > 0 }).joinToString(", ").ifBlank { "Nothing added" }
                            onClose()
                        }
                    }) { Text(if (n > 0) "Add $n" else "Just tick off the shopping list") }
                },
                dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onClose) { Text("Cancel") } })
        }
    }
}
