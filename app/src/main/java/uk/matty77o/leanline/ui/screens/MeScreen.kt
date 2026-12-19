package uk.matty77o.leanline.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bloodtype
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.AutoBackup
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
                ListRow("Lemy", "Your leopard cub in Sainsbury's, Uber Eats, Deliveroo and Just Eat", Icons.Rounded.Pets, OneUi.Orange, onClick = { nav.push(Route.Lemy) })
                ListRow("Ask Lemy", "Questions about your food, activity, progress, plus a weekly check-in", Icons.Rounded.Info, OneUi.Blue, onClick = { nav.push(Route.Assistant) })
                ListRow("Shopping list", "From your recipes and your own items", Icons.Rounded.ShoppingCart, OneUi.Green, onClick = { nav.push(Route.Shopping) })
                ListRow("Meal plan", "Plan the week, import your plan and shopping list", Icons.Rounded.TableChart, OneUi.Green, onClick = { nav.push(Route.MealPlan) })
                ListRow("Waist and progress photos", "Measurements, private photos and Lemy's feedback", Icons.AutoMirrored.Rounded.ShowChart, OneUi.Purple, onClick = { nav.push(Route.Body) })
                ListRow("Achievements", "Badges and streaks", Icons.Rounded.Flag, OneUi.Amber, onClick = { nav.push(Route.Achievements) })
                ListRow("I need more calories", "Earn them with a workout or move some from tomorrow", Icons.Rounded.Bloodtype, OneUi.Red, onClick = { nav.push(Route.NeedMore) })
                ListRow("Takeaway nights", "Plan one and save up for it over the days before", Icons.Rounded.DeliveryDining, OneUi.Orange, onClick = { nav.push(Route.Takeaway) })
                ListRow("Recipe from a link", "Paste a recipe web page and work out its nutrition", Icons.Rounded.Link, OneUi.Purple, onClick = { nav.push(Route.RecipeLink) })
                ListRow("Report for your doctor", "A PDF of weight, food, activity and glucose to share", Icons.Rounded.Description, OneUi.Blue, onClick = { nav.push(Route.Report) })
                RowDivider()
                ListRow("Craving Quest", "A playable memory game for a craving moment — with no food rules", Icons.Rounded.Flag, OneUi.Purple, onClick = { nav.push(Route.Cravings) })
                RowDivider()
                ListRow("UK food composition (CoFID)", "Search generic UK foods offline", Icons.Rounded.Search, OneUi.Green, onClick = { nav.push(Route.CofidFoods(uk.matty77o.leanline.ui.mealForNow(), Dates.today())) })
                RowDivider()
                ListRow("Compare UK products", "Compare nutrition from exact UK product records", Icons.Rounded.CompareArrows, OneUi.Blue, onClick = { nav.push(Route.ProductCompare) })
                RowDivider()
                ListRow("Water and reminders", "Daily target and reminder notifications", Icons.Rounded.WaterDrop, OneUi.Teal, onClick = { nav.push(Route.Reminders) })
                RowDivider()
                ListRow("GPS walks and stride", "Track a walk to measure your real stride", Icons.Rounded.MyLocation, OneUi.Orange, onClick = { nav.push(Route.Track) })
                RowDivider()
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
    var autoBackup by remember { mutableStateOf(AutoBackup.enabled(ctx)) }
    var externalBackup by remember { mutableStateOf(AutoBackup.hasDestination(ctx)) }
    var externalBackupError by remember { mutableStateOf(AutoBackup.externalError(ctx)) }
    var portableEnabled by remember { mutableStateOf(AutoBackup.hasPortablePassphrase(ctx)) }
    var showPortableSetup by remember { mutableStateOf(false) }
    var newPortablePassphrase by remember { mutableStateOf("") }
    var confirmPortablePassphrase by remember { mutableStateOf("") }
    var encryptedBackupBytes by remember { mutableStateOf<ByteArray?>(null) }
    var showRestorePassphrase by remember { mutableStateOf(false) }
    var restorePassphrase by remember { mutableStateOf("") }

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
    val chooseBackupFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                AutoBackup.setDestination(ctx, uri)
                externalBackup = true
                externalBackupError = null
                if (autoBackup) AutoBackup.backupNow(ctx)
                vm.message.value = if (autoBackup) "Backup folder saved. An encrypted copy is being created now." else "Backup folder saved. Turn on automatic backups to create scheduled copies."
            } catch (e: Exception) {
                vm.message.value = "Could not use that folder: ${e.message}"
            }
        }
    }
    val importEncryptedBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw java.io.IOException("Could not read the selected backup")
                }
                if (uk.matty77o.leanline.data.PortableBackupCrypto.isPortable(bytes)) {
                    encryptedBackupBytes = bytes
                    showRestorePassphrase = true
                } else {
                    pendingRestore = withContext(Dispatchers.IO) { AutoBackup.decryptExternalBackup(ctx, bytes) }
                }
            } catch (e: Exception) {
                vm.message.value = "Encrypted backup could not be opened: " + (e.message ?: "unknown error")
            }
        }
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            pendingRestore = try { withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } } }
            catch (e: Exception) { vm.message.value = "Couldn't read file"; null }
        }
    }

    SubPage("Backup and data", { nav.pop() }, "On-device storage with optional encrypted off-device copies") {
        item {
            GroupCard {
                ListRow("Automatic encrypted backups", if (autoBackup) "Daily on this phone · last backup: ${Dates.ago(AutoBackup.lastBackupMs(ctx))}" else "Off · backups are not being created", Icons.Rounded.Backup, OneUi.Teal,
                    chevron = false, trailing = { Switch(checked = autoBackup, onCheckedChange = { enabled -> autoBackup = enabled; AutoBackup.configure(ctx, enabled) }) })
                RowDivider()
                ListRow("Encrypted backup copy", if (externalBackup) "Selected folder or cloud provider · last copy: ${Dates.ago(AutoBackup.lastExternalBackupMs(ctx))}" else "Choose a folder or cloud drive for an encrypted off-device copy", Icons.Rounded.Backup, OneUi.Teal,
                    onClick = { chooseBackupFolder.launch(null) })
                RowDivider()
                ListRow("Portable cloud-backup passphrase", if (portableEnabled) "Set · future off-device copies can be restored after reinstall or on another phone" else "Optional · make encrypted cloud copies portable between installations", Icons.Rounded.Backup, OneUi.Teal,
                    onClick = { showPortableSetup = true })
                if (externalBackup) {
                    RowDivider()
                    ListRow("Remove backup destination", "Keep automatic backups on this phone only", Icons.Rounded.Restore, OneUi.Teal, onClick = {
                        AutoBackup.setDestination(ctx, null); externalBackup = false; externalBackupError = null
                    })
                }
                externalBackupError?.let { error ->
                    Note("Last off-device copy failed: $error. The encrypted on-phone backup is still retained.")
                }
                RowDivider()
                ListRow("Restore latest automatic backup", "Uses the most recent encrypted local backup", Icons.Rounded.Restore, OneUi.Teal, onClick = {
                    scope.launch { pendingRestore = try { AutoBackup.latestJson(ctx).also { if (it == null) vm.message.value = "No automatic backup is available yet" } } catch (e: Exception) { vm.message.value = "Automatic backup could not be read: ${e.message}"; null } }
                })
                RowDivider()
                ListRow("Back up everything", "Save a JSON file you can restore later", Icons.Rounded.Download, OneUi.Blue,
                    onClick = { exportJson.launch("leanline-backup-${Dates.today()}.json") })
                RowDivider()
                ListRow("Restore from backup", "Replaces what's on this phone", Icons.Rounded.Restore, OneUi.Teal, onClick = { importJson.launch(arrayOf("application/json", "*/*")) })
                if (externalBackup) {
                    RowDivider()
                    ListRow("Restore encrypted folder backup", "Choose a .llbak file from your selected folder or cloud drive", Icons.Rounded.Restore, OneUi.Teal,
                        onClick = { importEncryptedBackup.launch(arrayOf("application/octet-stream", "*/*")) })
                }
                RowDivider()
                ListRow("Export to spreadsheet", "Food log and weigh-ins as CSV", Icons.Rounded.TableChart, OneUi.Green, onClick = { exportCsv.launch("leanline-export.csv") })
            }
        }
        item { SectionLabel("Danger zone") }
        item { GroupCard { ListRow("Delete all data", "Removes everything from this phone", Icons.Rounded.DeleteForever, OneUi.Red, onClick = { confirmDelete = true }) } }
        item { Note("On-phone automatic backups use this installation’s Android Keystore and may not survive uninstalling or moving to another phone. Off-device copies use the same key unless you set a portable passphrase; portable copies can be restored on another installation with that passphrase. Manual JSON/CSV exports are unencrypted files.",
            Modifier.padding(horizontal = 28.dp, vertical = 12.dp)) }
    }
    if (showPortableSetup) AlertDialog(
        onDismissRequest = { showPortableSetup = false; newPortablePassphrase = ""; confirmPortablePassphrase = "" },
        title = { Text("Portable backup passphrase") },
        text = {
            Column {
                Text("Use at least 12 characters. Future off-device backups will be encrypted with this passphrase so they can be restored after reinstall or on another phone. Keep it safe; Leanline cannot recover it.")
                OutlinedTextField(newPortablePassphrase, { newPortablePassphrase = it }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    label = { Text("Backup passphrase") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                OutlinedTextField(confirmPortablePassphrase, { confirmPortablePassphrase = it }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text("Confirm passphrase") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (newPortablePassphrase.length < 12 || newPortablePassphrase != confirmPortablePassphrase) {
                    vm.message.value = "Use at least 12 characters and make sure both passphrases match."
                } else {
                    try {
                        AutoBackup.setPortablePassphrase(ctx, newPortablePassphrase)
                        portableEnabled = true
                        showPortableSetup = false
                        newPortablePassphrase = ""; confirmPortablePassphrase = ""
                        if (autoBackup && externalBackup) AutoBackup.backupNow(ctx)
                        vm.message.value = "Portable encryption is set. Future off-device backups will use it."
                    } catch (e: Exception) { vm.message.value = "Could not save the passphrase: " + (e.message ?: "unknown error") }
                }
            }) { Text("Save passphrase") }
        },
        dismissButton = { TextButton(onClick = { showPortableSetup = false; newPortablePassphrase = ""; confirmPortablePassphrase = "" }) { Text("Cancel") } }
    )
    if (showRestorePassphrase && encryptedBackupBytes != null) AlertDialog(
        onDismissRequest = { showRestorePassphrase = false; encryptedBackupBytes = null; restorePassphrase = "" },
        title = { Text("Unlock portable backup") },
        text = {
            Column {
                Text("Enter the passphrase used when this backup was created.")
                OutlinedTextField(restorePassphrase, { restorePassphrase = it }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    label = { Text("Backup passphrase") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val bytes = encryptedBackupBytes
                if (bytes != null) scope.launch {
                    try {
                        pendingRestore = withContext(Dispatchers.IO) { AutoBackup.decryptExternalBackup(ctx, bytes, restorePassphrase) }
                        showRestorePassphrase = false; encryptedBackupBytes = null; restorePassphrase = ""
                    } catch (e: Exception) { vm.message.value = "That passphrase did not unlock the backup: " + (e.message ?: "check the password") }
                }
            }) { Text("Unlock backup") }
        },
        dismissButton = { TextButton(onClick = { showRestorePassphrase = false; encryptedBackupBytes = null; restorePassphrase = "" }) { Text("Cancel") } }
    )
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

@Composable
fun RemindersScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val w by vm.water.collectAsState()
    val context = LocalContext.current
    var mealSettings by remember { mutableStateOf(uk.matty77o.leanline.remind.MealReminderPrefs.get(context)) }
    var usageAccess by remember { mutableStateOf(uk.matty77o.leanline.remind.SleepTracking.hasUsageAccess(context)) }
    var pendingWaterEnable by remember { mutableStateOf(false) }
    var pendingMorningEnable by remember { mutableStateOf(false) }
    var pendingWeighInEnable by remember { mutableStateOf(false) }
    var morningWater by remember { mutableStateOf(w.morning) }
    var target by remember { mutableStateOf(w.targetMl.toString()) }
    var start by remember { mutableStateOf(w.startHour) }
    var end by remember { mutableStateOf(w.endHour) }
    var every by remember { mutableStateOf(w.everyHours) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (pendingWaterEnable) vm.saveWater(w.copy(remind = ok))
        if (pendingMorningEnable) { morningWater = ok; vm.saveWater(w.copy(morning = ok)) }
        if (pendingWeighInEnable) {
            mealSettings = mealSettings.copy(weeklyWeighIn = ok)
            uk.matty77o.leanline.remind.MealReminderPrefs.save(context, mealSettings)
        }
        if (!ok) vm.message.value = "Notifications are off for Leanline. Turn them on in Android settings to get reminders."
        pendingWaterEnable = false
        pendingMorningEnable = false
        pendingWeighInEnable = false
    }
    SubPage("Water and reminders", { nav.pop() }) {
        item { HourlyStepsCard() }
        item { PepTalkCard() }
        item { SnackAlertsCard() }
        item {
            AppCard {
                CardTitle("Daily water target")
                uk.matty77o.leanline.ui.NumField("Target", target, { target = it.filter(Char::isDigit) }, suffix = "ml", decimal = false)
                Note("UK guidance (NHS) is 6-8 glasses a day, about 1.5-2 litres, more when it's hot or you exercise.")
            }
        }
        item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("First-thing morning water", style = MaterialTheme.typography.titleMedium)
                        Text("A separate once-a-day nudge at your chosen start time, without waiting for you to fall behind your target.", style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
                    }
                    Switch(morningWater, { on ->
                        if (on && android.os.Build.VERSION.SDK_INT >= 33) {
                            pendingMorningEnable = true
                            notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            morningWater = on
                            vm.saveWater(w.copy(morning = on))
                        }
                    })
                }
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        val sent = uk.matty77o.leanline.remind.WaterNotifications.sendTest(context)
                        vm.message.value = if (sent) "Test notification sent. Check your notification shade." else "Leanline cannot post notifications. Check Android notification permission and the Water channel in Settings."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Send test notification") }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Water reminders", style = MaterialTheme.typography.titleLarge)
                        Text("Only when you're behind pace for the day", style = MaterialTheme.typography.bodyMedium, color = uk.matty77o.leanline.ui.Muted)
                    }
                    Switch(w.remind, { on ->
                        if (on && android.os.Build.VERSION.SDK_INT >= 33) { pendingWaterEnable = true; notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                        else vm.saveWater(w.copy(remind = on))
                    })
                }
                Spacer(Modifier.height(16.dp))
                Text("Between", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                uk.matty77o.leanline.ui.PillRow(listOf("8:00", "9:00", "10:00", "11:00"), listOf(8, 9, 10, 11).indexOf(start)) { start = listOf(8, 9, 10, 11)[it] }
                Spacer(Modifier.height(8.dp))
                uk.matty77o.leanline.ui.PillRow(listOf("20:00", "21:00", "22:00", "23:00"), listOf(20, 21, 22, 23).indexOf(end)) { end = listOf(20, 21, 22, 23)[it] }
                Spacer(Modifier.height(16.dp))
                Text("At most every", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                uk.matty77o.leanline.ui.PillRow(listOf("1 h", "2 h", "3 h"), every - 1) { every = it + 1 }
                Note("Never between 23:00 and 08:00. Each reminder has a \"+250 ml\" button, so you can log a glass without opening the app.")
            }
        }
        item {
            AppCard {
                CardTitle("Automatic sleep tracking")
                Text("Leanline estimates your overnight sleep from long periods when your phone screen is off, then the time you start using it in the morning. No smartwatch or nightly logging needed.", style = MaterialTheme.typography.bodyMedium)
                Note("This is an estimate of your phone's inactive window, not proof that you were asleep. It can be wrong if your phone is idle while you're awake or used during the night. Health Connect sleep data takes priority.")
                Text(if (usageAccess) "Phone usage access is enabled." else "Android Usage Access is needed once to read screen on/off times.", style = MaterialTheme.typography.bodyMedium)
                androidx.compose.material3.Button(onClick = {
                    uk.matty77o.leanline.remind.SleepTracking.enable(context)
                    uk.matty77o.leanline.remind.SleepTracking.openAccessSettings(context)
                }, modifier = Modifier.fillMaxWidth()) { Text(if (usageAccess) "Review phone usage access" else "Set up automatic sleep tracking") }
                androidx.compose.material3.OutlinedButton(onClick = {
                    usageAccess = uk.matty77o.leanline.remind.SleepTracking.hasUsageAccess(context)
                    if (usageAccess) uk.matty77o.leanline.remind.SleepTracking.captureSoon(context)
                }, modifier = Modifier.fillMaxWidth()) { Text("I've enabled it — check again") }
            }
        }
        item {
            AppCard {
                CardTitle("Meal-time nudges")
                Text("Friendly, slightly silly reminders for your usual meal times.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Weekly weigh-in reminder", style = MaterialTheme.typography.titleMedium)
                        Text("At 09:15, once at least 7 days have passed since your last recorded weigh-in.", style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
                    }
                    Switch(mealSettings.weeklyWeighIn, { enabled ->
                        if (enabled && android.os.Build.VERSION.SDK_INT >= 33) {
                            pendingWeighInEnable = true
                            notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            mealSettings = mealSettings.copy(weeklyWeighIn = enabled)
                        }
                    })
                }
                Note("For a fair comparison, use the same scales on a firm, level floor, preferably in the morning, after using the toilet and before eating or drinking. Keep clothing similar. Weekly weighing is a reasonable routine; daily weighing is not required.")
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Nightly bedtime notification", style = MaterialTheme.typography.titleMedium)
                        Text("A gentle nudge to start winding down at the time you pick.", style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
                    }
                    Switch(mealSettings.bedtimeReminder, { mealSettings = mealSettings.copy(bedtimeReminder = it) })
                }
                if (mealSettings.bedtimeReminder) {
                    val windDown = listOf(21 * 60 + 30, 22 * 60, 22 * 60 + 30, 23 * 60, 23 * 60 + 30)
                    uk.matty77o.leanline.ui.PillRow(windDown.map { String.format(java.util.Locale.UK, "%02d:%02d", it / 60, it % 60) },
                        windDown.indexOf(mealSettings.windDownMinute).coerceAtLeast(0)) { choice ->
                        mealSettings = mealSettings.copy(windDownMinute = windDown[choice])
                    }
                }
                Note("Most adults need 7–9 hours. A regular bedtime doesn't burn extra calories, but enough sleep makes appetite easier to manage.")
                val rows = listOf(Triple("Breakfast", mealSettings.breakfast, 0), Triple("Lunch", mealSettings.lunch, 1), Triple("Dinner", mealSettings.dinner, 2))
                rows.forEach { (label, checked, index) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Switch(checked, { value ->
                            mealSettings = when (index) {
                                0 -> mealSettings.copy(breakfast = value)
                                1 -> mealSettings.copy(lunch = value)
                                else -> mealSettings.copy(dinner = value)
                            }
                        })
                    }
                    val hours = when (index) { 0 -> listOf(7, 8, 9, 10); 1 -> listOf(12, 13, 14); else -> listOf(17, 18, 19, 20) }
                    val selected = when (index) { 0 -> mealSettings.breakfastHour; 1 -> mealSettings.lunchHour; else -> mealSettings.dinnerHour }
                    uk.matty77o.leanline.ui.PillRow(hours.map { String.format(java.util.Locale.UK, "%02d:00", it) }, hours.indexOf(selected).coerceAtLeast(0)) { choice ->
                        mealSettings = when (index) {
                            0 -> mealSettings.copy(breakfastHour = hours[choice])
                            1 -> mealSettings.copy(lunchHour = hours[choice])
                            else -> mealSettings.copy(dinnerHour = hours[choice])
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Evening calorie nudge", style = MaterialTheme.typography.titleMedium)
                        Text("A light heads-up when your diary suggests there's room for a snack.", style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
                    }
                    Switch(mealSettings.calorieNudge, { mealSettings = mealSettings.copy(calorieNudge = it) })
                }
                Note("The calorie nudge is skipped if you haven't logged any food or the remaining estimate is unusually high. You never need to eat just to use a calorie allowance.")
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    androidx.compose.material3.OutlinedButton(onClick = { notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Allow Leanline notifications")
                    }
                }
            }
        }
        item {
            androidx.compose.material3.Button(onClick = {
                vm.saveWater(w.copy(targetMl = target.toIntOrNull()?.coerceIn(500, 6000) ?: w.targetMl, startHour = start, endHour = end, everyHours = every))
                uk.matty77o.leanline.remind.MealReminderPrefs.save(context, mealSettings)
                uk.matty77o.leanline.remind.SleepTracking.schedule(context)
                vm.message.value = "Saved"; nav.pop()
            }, shape = androidx.compose.foundation.shape.RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(58.dp)) {
                Text("Save", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}


/** The hourly 100-steps alarm: loud, repeating, stops itself once you've walked 100 steps. */
@Composable
internal fun HourlyStepsCard() {
    val ctx = LocalContext.current
    val M = uk.matty77o.leanline.move.MoveReminder
    var on by remember { mutableStateOf(M.enabled(ctx)) }
    var msg by remember { mutableStateOf<String?>(null) }
    fun finishEnable() {
        msg = when {
            !M.hasStepSensor(ctx) -> "This phone has no step counter, so the alarm can't tell when you've walked."
            !M.hasStepPermission(ctx) -> "Physical activity permission is needed to count your steps."
            else -> {
                M.setEnabled(ctx, true); on = true
                if (!M.canExact(ctx)) "On. For the alarm to go off bang on time, allow \"Alarms and reminders\" for Leanline in Settings → Apps → Leanline."
                else "On. Walk your first 100 steps in the morning and the hourly alarm starts from then."
            }
        }
    }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { finishEnable() }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Hourly 100 steps alarm", style = MaterialTheme.typography.titleMedium)
                Text("Every hour from your first 100 steps of the morning until 10pm. If you haven't walked 100 steps in the last hour, a loud alarm plays on repeat and only stops once you've walked 100 steps. No morning steps by 10am? It goes off then anyway.",
                    style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
            }
            Switch(on, { want ->
                if (!want) { M.setEnabled(ctx, false); on = false; msg = "Off." }
                else {
                    val need = buildList {
                        if (android.os.Build.VERSION.SDK_INT >= 29) add(android.Manifest.permission.ACTIVITY_RECOGNITION)
                        if (android.os.Build.VERSION.SDK_INT >= 33) add(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (need.isEmpty()) finishEnable() else perms.launch(need.toTypedArray())
                }
            })
        }
        Note("Plays at full alarm volume, even on silent. It won't ring during a call, gives up after 15 minutes, and \"Not now\" on the notification silences that hour.")
        if (on) androidx.compose.material3.OutlinedButton(onClick = {
            runCatching { uk.matty77o.leanline.move.MoveAlarmService.start(ctx) }
            msg = "Test alarm playing: walk 100 steps or tap \"Not now\" to stop it."
        }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Test the alarm") }
        msg?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
    }
}


/** Lemy's daily read-it-out-loud pep talk. */
@Composable
internal fun PepTalkCard() {
    val ctx = LocalContext.current
    val P = uk.matty77o.leanline.motivate.PepTalkPrefs
    var on by remember { mutableStateOf(P.enabled(ctx)) }
    var online by remember { mutableStateOf(P.allowOnline(ctx)) }
    var msg by remember { mutableStateOf<String?>(null) }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        P.setEnabled(ctx, true); on = true
        msg = if (!P.canFullScreen(ctx)) "On. To pop up full screen, allow \"Full screen notifications\" for Leanline (button below)." else "On. See you tomorrow at about 10am."
    }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Daily pep talk", style = MaterialTheme.typography.titleMedium)
                Text("Every day at a random time between 10 and 11am, Lemy pops up full screen with a line to read out loud. He listens and checks you actually said it.",
                    style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
            }
            Switch(on, { want ->
                if (!want) { P.setEnabled(ctx, false); on = false; msg = "Off." }
                else perms.launch(buildList {
                    add(android.Manifest.permission.RECORD_AUDIO)
                    if (android.os.Build.VERSION.SDK_INT >= 33) add(android.Manifest.permission.POST_NOTIFICATIONS)
                }.toTypedArray())
            })
        }
        Note(if (P.onDeviceSpeech(ctx)) "Your voice is checked on the phone itself. Nothing is recorded, saved or sent anywhere."
            else "This phone doesn't offer on-device speech recognition, so you'll type the line instead unless you allow online recognition below (your phone's speech service, usually Google, hears the clip).")
        if (!P.onDeviceSpeech(ctx)) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Allow online speech recognition", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(online, { online = it; P.setAllowOnline(ctx, it) })
        }
        if (on && !P.canFullScreen(ctx)) androidx.compose.material3.OutlinedButton(onClick = { runCatching { ctx.startActivity(P.fullScreenSettings(ctx)) } },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Allow full screen notifications") }
        if (on) androidx.compose.material3.OutlinedButton(onClick = {
            ctx.startActivity(android.content.Intent(ctx, uk.matty77o.leanline.motivate.PepTalkActivity::class.java))
        }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Try today's pep talk now") }
        msg?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
    }
}


/** Lemy's heads-up before the times you usually snack. */
@Composable
internal fun SnackAlertsCard() {
    val ctx = LocalContext.current
    val S = uk.matty77o.leanline.remind.SnackAlerts
    var on by remember { mutableStateOf(S.enabled(ctx)) }
    var found by remember { mutableStateOf<uk.matty77o.leanline.remind.SnackAlerts.Found?>(null) }
    LaunchedEffect(Unit) { found = runCatching { S.find(ctx) }.getOrNull() }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Snack heads-up", style = MaterialTheme.typography.titleMedium)
                Text("Lemy spots when you usually have a snack and nudges you 10 minutes before, with a lighter idea you've had before. He keeps quiet if you've just eaten.",
                    style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
            }
            Switch(on, { want -> on = want; S.setEnabled(ctx, want) })
        }
        val f = found
        when {
            f == null -> {}
            f.habits.isEmpty() -> Note("No regular snack times yet. A time counts once you've snacked around then on at least half your logged days over the last 4 weeks.")
            else -> f.habits.forEach { h ->
                uk.matty77o.leanline.ui.KeyValue((if (h.weekend) "Weekends" else "Weekdays") + " about " + S.time(h.minuteOfDay),
                    "${h.days} of ${h.outOf} days", h.usual.joinToString(", "))
            }
        }
    }
}
