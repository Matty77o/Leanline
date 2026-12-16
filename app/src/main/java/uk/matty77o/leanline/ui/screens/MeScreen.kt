package uk.matty77o.leanline.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bloodtype
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.net.Nightscout
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.Expandable
import uk.matty77o.leanline.ui.GroupCard
import uk.matty77o.leanline.ui.ListRow
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.RowDivider
import uk.matty77o.leanline.ui.SectionLabel
import uk.matty77o.leanline.ui.Stat
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.TabPage
import uk.matty77o.leanline.ui.activityEnum
import uk.matty77o.leanline.ui.f0
import uk.matty77o.leanline.ui.f1
import uk.matty77o.leanline.update.Updater

@Composable
fun MeScreen(vm: AppViewModel, m: DashboardModel) {
    val nav = LocalNav.current
    val hc by vm.hcStatus.collectAsState()
    val ns by vm.nsConfig.collectAsState()
    LaunchedEffect(Unit) { vm.refreshHcStatus() }
    val p = m.profile
    TabPage("Me") {
        item {
            AppCard(onClick = { nav.push(Route.Goals) }) {
                CardTitle("Your plan", "Edit", Icons.Rounded.Flag, OneUi.Green)
                Row {
                    Stat("goal", "${f1(p.targetWeightKg)} kg", Modifier.weight(1f))
                    Stat("pace", "${p.goalKgPerWeek} kg/wk", Modifier.weight(1f))
                    Stat("budget", "${f0(m.baseKcal)} kcal", Modifier.weight(1f))
                }
                Note("${p.heightCm.toInt()} cm · ${p.activityEnum().label.lowercase()} · ${f0(p.typicalSteps.toDouble())} typical steps")
            }
        }
        item { SectionLabel("Connections") }
        item {
            GroupCard {
                ListRow("Health Connect", when {
                    hc == null -> "Checking…"
                    hc?.available != true -> if (hc?.needsUpdate == true) "Needs an update" else "Not available"
                    hc?.granted.isNullOrEmpty() -> "Not connected: tap to connect Samsung Health"
                    else -> "Connected · synced ${Dates.ago(hc!!.lastSyncMs)}"
                }, Icons.Rounded.HealthAndSafety, OneUi.Blue, onClick = { nav.push(Route.Connections) })
                RowDivider()
                ListRow("Nightscout", ns?.let { "Connected · ${it.url.removePrefix("https://")}" } ?: "Optional: show CGM glucose next to meals",
                    Icons.Rounded.Bloodtype, OneUi.Red, onClick = { nav.push(Route.Connections) })
            }
        }
        item { SectionLabel("App") }
        item {
            GroupCard {
                ListRow("Today screen layout", "Reorder or hide cards", Icons.Rounded.SpaceDashboard, OneUi.Purple, onClick = { nav.push(Route.Layout) })
                RowDivider()
                ListRow("Backup and data", "Back up, restore, export or delete", Icons.Rounded.Backup, OneUi.Teal, onClick = { nav.push(Route.Data) })
                RowDivider()
                ListRow("Check for updates", "Installed build ${Updater.installedBuild}", Icons.Rounded.SystemUpdate, OneUi.Orange, onClick = { vm.checkUpdate(true) })
                RowDivider()
                ListRow("How the numbers work", "The science and what's estimated", Icons.Rounded.Info, OneUi.Blue, onClick = { nav.push(Route.About) })
            }
        }
        item { Note("Leanline is an estimation tool, not medical advice. It never gives insulin or medication advice.", Modifier.padding(horizontal = 28.dp, vertical = 12.dp)) }
    }
}

private val CARD_NAMES = mapOf("hero" to "Calories and macros", "tiles" to "Weight, goal, steps, sleep, water", "meals" to "Meals",
    "glucose" to "Glucose (Nightscout)", "journey" to "Journey to goal", "nutrients" to "Nutrients and energy", "prediction" to "Goal date prediction")

@Composable
fun LayoutScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val order by vm.cardOrder.collectAsState()
    val hidden by vm.hiddenCards.collectAsState()
    SubPage("Today screen layout", { nav.pop() }, "Use the arrows to reorder, and the switch to show or hide") {
        item {
            GroupCard {
                order.forEachIndexed { i, key ->
                    Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(CARD_NAMES[key] ?: key, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        IconButton(onClick = { vm.moveCard(key, -1) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Move up") }
                        IconButton(onClick = { vm.moveCard(key, 1) }, enabled = i < order.size - 1) { Icon(Icons.Rounded.KeyboardArrowDown, "Move down") }
                        Switch(key !in hidden, { vm.toggleCard(key) })
                    }
                    if (i < order.size - 1) RowDivider(20.dp)
                }
            }
        }
    }
}

@Composable
fun DataScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<String?>(null) }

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

    SubPage("Backup and data", { nav.pop() }, "Everything is stored only on this phone") {
        item {
            GroupCard {
                ListRow("Back up everything", "Save a JSON file you can restore later", Icons.Rounded.Download, OneUi.Blue,
                    onClick = { exportJson.launch("leanline-backup-${Dates.today()}.json") })
                RowDivider()
                ListRow("Restore from backup", "Replaces what's on this phone", Icons.Rounded.Restore, OneUi.Teal, onClick = { importJson.launch(arrayOf("application/json", "*/*")) })
                RowDivider()
                ListRow("Export to spreadsheet", "Food log and weigh-ins as CSV", Icons.Rounded.TableChart, OneUi.Green, onClick = { exportCsv.launch("leanline-export.csv") })
            }
        }
        item { SectionLabel("Danger zone") }
        item { GroupCard { ListRow("Delete all data", "Removes everything from this phone", Icons.Rounded.DeleteForever, OneUi.Red, onClick = { confirmDelete = true }) } }
        item { Note("Nothing is uploaded. Food searches send only your search words or barcode to Open Food Facts. Nightscout and Health Connect are read only.",
            Modifier.padding(horizontal = 28.dp, vertical = 12.dp)) }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete all data?") },
        text = { Text("Every food entry, weigh-in, workout and your profile will be removed from this phone. Back up first if you might want it back.") },
        confirmButton = { TextButton(onClick = { vm.deleteEverything(); confirmDelete = false; nav.home(uk.matty77o.leanline.ui.Tab.TODAY) }) { Text("Delete everything", color = OneUi.Red) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } })
    pendingRestore?.let { json ->
        AlertDialog(onDismissRequest = { pendingRestore = null }, title = { Text("Restore this backup?") },
            text = { Text("This replaces everything currently in Leanline with the backup's contents.") },
            confirmButton = { TextButton(onClick = {
                pendingRestore = null
                scope.launch { vm.message.value = try { vm.restore(json) } catch (e: Exception) { "Restore failed: ${e.message}" } }
            }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } })
    }
}

@Composable
fun AboutScreen() {
    val nav = LocalNav.current
    SubPage("How the numbers work", { nav.pop() }) {
        item {
            AppCard {
                CardTitle("Energy in and out", icon = Icons.AutoMirrored.Rounded.ShowChart)
                listOf(
                    "Resting metabolism uses the Mifflin-St Jeor equation. Breathing, heart, brain, organs and temperature are all inside that one figure.",
                    "Sleep energy is part of resting metabolism. It's shown but never added again.",
                    "Steps: distance from your stride (based on height) × about 0.5 kcal per kg per km above resting.",
                    "Workouts use MET values from the Compendium of Physical Activities, or heart rate when known, minus what you'd burn resting anyway. Walks and runs already in your steps aren't added twice.",
                    "Digesting food costs about 25 % of protein energy, 7.5 % of carbohydrate and 2 % of fat.",
                    "Today's budget starts from a typical day. More steps or workouts than usual raise it. A quiet morning never lowers it.",
                    "Food energy uses UK/EU label factors: 4 kcal/g protein and carbs, 9 fat, 2 fibre, 2.4 polyols, 7 alcohol."
                ).forEach { Note("• $it") }
            }
        }
        item {
            AppCard {
                CardTitle("Fat loss vs weight loss", icon = Icons.Rounded.Flag, tint = OneUi.Green)
                listOf(
                    "Trend weight smooths out water, glycogen and what's in your gut.",
                    "The fat share is estimated with the Forbes body-composition curve (Hall, 2008). A phone or home scale can't measure it directly.",
                    "Each kg lost holds less energy as you get leaner, so predictions slow down rather than using a fixed 7,700 kcal/kg.",
                    "Burned fat leaves mostly as carbon dioxide you breathe out (about 84 %) and the rest as water. Measuring that needs lab equipment.",
                    "Toilet visits and sweat change the scales, but they aren't fat loss and don't burn meaningful calories."
                ).forEach { Note("• $it") }
            }
        }
        item {
            AppCard {
                CardTitle("Targets", icon = Icons.Rounded.Info, tint = OneUi.Purple)
                listOf(
                    "Protein 1.6 g per kg (at most 35 % of calories). Fat at least 30 % of calories. Carbs fill the rest after fibre.",
                    "Saturates up to 10 % of energy (UK SACN). Sugars scale from the UK reference intake of 90 g. Fibre 30 g and salt 6 g are UK guidance.",
                    "The deficit is capped at 25 % of maintenance, and calories never go below 1,500 (men) or 1,200 (women).",
                    "After 2 weeks of logging, maintenance adapts to what your own intake and weight trend show."
                ).forEach { Note("• $it") }
            }
        }
    }
}
