package uk.matty77o.leanline.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.data.ProfileEntity
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.Expandable
import uk.matty77o.leanline.ui.OCard
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.ScreenHeader
import uk.matty77o.leanline.update.Updater

private val CARD_NAMES = mapOf("journey" to "Journey to target", "energy" to "Today's energy", "macros" to "Nutrients",
    "meals" to "Meals", "prediction" to "Target date prediction", "activity" to "Activity, sleep and water")

@Composable
fun SettingsScreen(vm: AppViewModel, profile: ProfileEntity) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    val order by vm.cardOrder.collectAsState()
    val hidden by vm.hiddenCards.collectAsState()

    fun write(uri: android.net.Uri?, text: suspend () -> String) {
        if (uri == null) return
        scope.launch {
            try {
                val t = text()
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(t.toByteArray()) } }
                vm.message.value = "Saved"
            } catch (e: Exception) { vm.message.value = "Couldn't save: ${e.message}" }
        }
    }
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { write(it) { vm.exportJson() } }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { write(it) { vm.exportCsv() } }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            pendingRestore = try { withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } } }
            catch (e: Exception) { vm.message.value = "Couldn't read file"; null }
        }
    }

    if (editing) {
        BackHandler { editing = false }
        ProfileScreen(profile) { p, _ -> vm.saveProfile(p, false); editing = false; vm.message.value = "Saved. Targets recalculated" }
        return
    }

    LazyColumn {
        item { ScreenHeader("Settings") }
        item {
            OCard(onClick = { editing = true }) {
                Text("Your details and targets", style = MaterialTheme.typography.titleMedium)
                Text("Height, target weight, activity, pace, overrides, meal split", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            OCard {
                CardTitle("Dashboard cards")
                order.forEachIndexed { i, key ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(CARD_NAMES[key] ?: key, Modifier.weight(1f))
                        IconButton(onClick = { vm.moveCard(key, -1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                        IconButton(onClick = { vm.moveCard(key, 1) }, enabled = i < order.size - 1) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                        Switch(key !in hidden, { vm.toggleCard(key) })
                    }
                }
            }
        }
        item {
            OCard {
                CardTitle("Your data")
                Text("Everything is stored only on this phone. Nothing is uploaded. Food searches send just the search words or barcode to Open Food Facts.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { exportJson.launch("leanline-backup-${uk.matty77o.leanline.data.Dates.today()}.json") }, Modifier.fillMaxWidth()) { Text("Back up everything (JSON)") }
                OutlinedButton(onClick = { importJson.launch(arrayOf("application/json", "*/*")) }, Modifier.fillMaxWidth()) { Text("Restore from backup") }
                OutlinedButton(onClick = { exportCsv.launch("leanline-export.csv") }, Modifier.fillMaxWidth()) { Text("Export food log and weights (CSV)") }
                TextButton(onClick = { confirmDelete = true }, Modifier.fillMaxWidth()) { Text("Delete all data", color = OneUi.Red) }
            }
        }
        item {
            OCard {
                CardTitle("App updates", "build ${Updater.installedBuild}")
                Text("Leanline checks GitHub for new versions every few hours. Updates install over the top and keep all your data.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { vm.checkUpdate(true) }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Check for updates now") }
            }
        }
        item {
            OCard {
                CardTitle("How the numbers work")
                Expandable("Energy in and out") {
                    Column {
                        listOf(
                            "Resting metabolism: Mifflin-St Jeor equation. Breathing, heart, brain, organs and temperature are all inside this one figure, so they're never added separately.",
                            "Sleep: energy used asleep is shown, but it's part of resting metabolism, never added on top.",
                            "Steps: distance from your height-based stride, × ~0.5 kcal per kg per km above resting.",
                            "Other everyday movement: a share of resting metabolism based on your day (standing, chores).",
                            "Exercise: MET values from the Compendium of Physical Activities, or heart rate (Keytel equation) when given, minus what you'd have burned resting anyway. Walks and runs your step counter already caught aren't added again.",
                            "Digesting food: ~25 % of protein energy, ~7.5 % of carbohydrate, ~2 % of fat, from what you actually logged.",
                            "Food energy: UK/EU label factors: 4 kcal/g protein and carbohydrate, 9 fat, 2 fibre, 2.4 polyols, 7 alcohol."
                        ).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
                    }
                }
                Expandable("Fat loss vs weight loss") {
                    listOf(
                        "Trend weight smooths the daily noise from water, glycogen and what's in your gut.",
                        "The fat share of trend loss is estimated with the Forbes body-composition curve (Hall, 2008). It isn't measured: no phone or home scale can measure it directly.",
                        "Each kg of tissue lost holds less energy the leaner you are, so predictions slow down over time instead of using a fixed 7,700 kcal/kg.",
                        "Fat that's burned leaves mostly as carbon dioxide you breathe out (roughly 84 %) and the rest as water. Measuring that directly needs lab equipment (indirect calorimetry).",
                        "Toilet visits and sweat change the scales but burn no meaningful calories and aren't fat loss."
                    ).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
                }
                Expandable("Targets") {
                    listOf(
                        "Protein 1.6 g per kg body weight (capped at 35 % of calories). Fat at least 30 % of calories and 0.6 g/kg. Carbohydrate fills the rest after fibre.",
                        "Saturates up to 10 % of energy (UK SACN). Sugars scaled from the UK reference intake of 90 g. Fibre 30 g and salt 6 g are UK government guidance.",
                        "After 2 weeks of logging, maintenance adapts to what your own intake and weight trend show."
                    ).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
                }
                Text("Leanline is an estimation tool, not medical advice.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete all data?") },
        text = { Text("Every food entry, weigh-in, exercise session and your profile will be removed from this phone. Back up first if you might want it back.") },
        confirmButton = { TextButton(onClick = { vm.deleteEverything(); confirmDelete = false }) { Text("Delete everything", color = OneUi.Red) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
    )
    pendingRestore?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Restore this backup?") },
            text = { Text("This replaces everything currently in Leanline with the backup's contents.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    scope.launch { vm.message.value = try { vm.restore(json) } catch (e: Exception) { "Restore failed: ${e.message}" } }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } }
        )
    }
}
