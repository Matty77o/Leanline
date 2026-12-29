package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.heightIn
import uk.matty77o.leanline.ui.bouncyClick
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bloodtype
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Kitchen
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
import androidx.compose.material.icons.rounded.Palette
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
    val ctx = LocalContext.current
    val hc by vm.hcStatus.collectAsState()
    val ns by vm.nsConfig.collectAsState()
    LaunchedEffect(Unit) { vm.refreshHcStatus() }
    val prefs = remember { ctx.getSharedPreferences("me", android.content.Context.MODE_PRIVATE) }
    var name by remember { mutableStateOf(prefs.getString("name", "") ?: "") }
    var editName by remember { mutableStateOf(false) }
    var showPermissions by remember { mutableStateOf(false) }
    val p = m.profile
    val goalDays = m.prediction.central.daysToTarget
    // Same check as the Lemy page (Android's accessibility setting), refreshed whenever you come back to Me.
    var lemyOn by remember { mutableStateOf(uk.matty77o.leanline.lemy.LemyPrefs.serviceOn(ctx)) }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) lemyOn = uk.matty77o.leanline.lemy.LemyPrefs.serviceOn(ctx) }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    val d = MeData(
        name = name, nowKg = m.profile.startWeightKg - m.actualLostKg, goalKg = p.targetWeightKg, lostKg = m.actualLostKg, daysIn = (Dates.today() - p.startEpochDay).toInt().coerceAtLeast(0),
        budget = m.baseKcal, goalDate = goalDays?.let { Dates.uk(Dates.today() + it) },
        healthConnect = when {
            hc == null -> "Checking…"
            hc?.available != true -> if (hc?.needsUpdate == true) "Needs an update" else "Not available"
            hc?.granted.isNullOrEmpty() -> "Not connected"
            else -> "Synced ${Dates.ago(hc!!.lastSyncMs)}"
        },
        nightscout = if (ns != null) "Connected" else "Optional",
        lemyOn = lemyOn,
        version = "${uk.matty77o.leanline.BuildConfig.VERSION_NAME} · build ${Updater.installedBuild}",
        focus = if (uk.matty77o.leanline.setup.AppSetup.done(ctx)) uk.matty77o.leanline.setup.AppSetup.focus(ctx).title else "Choose your focus",
        goals = p.healthProfile().goals.joinToString(", ") { it.label }.ifBlank { "Choose your goals" })
    MeContent(d, onName = { editName = true }, onGoals = { nav.push(Route.Goals) }, onLemy = { nav.push(Route.Lemy) },
        onReminders = { nav.push(Route.Reminders) }, onConnections = { nav.push(Route.Connections) }, onLayout = { nav.push(Route.Layout) },
        onData = { nav.push(Route.Data) }, onUpdate = { vm.checkUpdate(true) }, onAbout = { nav.push(Route.About) }, onWhatsNew = { nav.push(Route.WhatsNew) },
        onSetup = { uk.matty77o.leanline.setup.AppSetup.setWizardStep(ctx, 0); nav.push(Route.Setup) }, onPantry = { nav.push(Route.Pantry) },
        onHealth = { nav.push(Route.Health) }, onInsights = { nav.push(Route.Insights) },
        permissions = remember(lemyOn) { AppPermissions.all(ctx).let { l -> "${l.count { i -> runCatching { i.isOn(ctx) }.getOrDefault(false) }} of ${l.size} on" } },
        onPermissions = { showPermissions = true }, onGp = { nav.push(Route.GpView(28)) })
    if (showPermissions) PermissionsSheet { showPermissions = false }
    if (editName) {
        var t by remember { mutableStateOf(name) }
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { editName = false }, title = { Text("Your name") },
            text = { androidx.compose.material3.TextField(t, { t = it.take(30) }, singleLine = true, label = { Text("Shown on your profile, kept on this phone") }, colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)) },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { name = t.trim(); prefs.edit().putString("name", name).apply(); editName = false }) { Text("Save") } },
            dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { editName = false }) { Text("Cancel") } })
    }
}

/** What the profile page shows, so it can be drawn (and screenshot-tested) without the database. */
data class MeData(
    val name: String, val nowKg: Double, val goalKg: Double, val lostKg: Double, val daysIn: Int, val budget: Double, val goalDate: String?,
    val healthConnect: String, val nightscout: String, val lemyOn: Boolean, val version: String,
    val focus: String = "Choose your focus",
    val goals: String = "Choose your goals"
)

@Composable
fun MeContent(d: MeData, onName: () -> Unit, onGoals: () -> Unit, onLemy: () -> Unit, onReminders: () -> Unit, onConnections: () -> Unit,
              onLayout: () -> Unit, onData: () -> Unit, onUpdate: () -> Unit, onAbout: () -> Unit, onWhatsNew: () -> Unit = {},
              onSetup: () -> Unit = {}, onPantry: () -> Unit = {}, onHealth: () -> Unit = {}, onInsights: () -> Unit = {},
              permissions: String = "", onPermissions: () -> Unit = {}, onGp: () -> Unit = {}) {
    TabPage("Me", compact = true, showPlus = true) {
        item {
            // Profile header: avatar, name and where you're at.
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val initials = d.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
                androidx.compose.foundation.layout.Box(Modifier.size(96.dp).clip(androidx.compose.foundation.shape.CircleShape).background(uk.matty77o.leanline.ui.heroBrush())
                    .clickable(onClick = onName), contentAlignment = Alignment.Center) {
                    if (initials.isNotEmpty()) Text(initials, style = MaterialTheme.typography.headlineMedium, color = androidx.compose.ui.graphics.Color.White)
                    else Icon(Icons.Rounded.Pets, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(44.dp))
                }
                Text(d.name.ifBlank { "Add your name" }, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 12.dp).clickable(onClick = onName))
                Text("${String.format(java.util.Locale.UK, "%.1f", d.nowKg)} kg now · goal ${String.format(java.util.Locale.UK, "%.1f", d.goalKg)} kg", style = MaterialTheme.typography.bodyMedium, color = uk.matty77o.leanline.ui.Muted)
            }
        }
        item {
            AppCard(onClick = onGoals, padding = 18.dp) {
                Row {
                    Stat(if (d.lostKg >= 0) "kg lost" else "kg gained", String.format(java.util.Locale.UK, "%.2f", kotlin.math.abs(d.lostKg)), Modifier.weight(1f), uk.matty77o.leanline.ui.lostColor(d.lostKg))
                    Stat("days in", "${d.daysIn}", Modifier.weight(1f))
                    Stat("kcal a day", f0(d.budget), Modifier.weight(1f))
                }
                Text("Goal date: ${d.goalDate ?: "not on current trend"} · tap to edit your plan", style = MaterialTheme.typography.bodySmall,
                    color = uk.matty77o.leanline.ui.Muted, modifier = Modifier.padding(top = 10.dp))
            }
        }
        // 3.0: four big tiles for what you use most, everything else in calm grouped lists.
        item {
            androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                TilePair({ MeTile(Icons.Rounded.MonitorHeart, OneUi.Red, "Goals and health", d.goals, it, onHealth) },
                    { MeTile(Icons.Rounded.Flag, OneUi.Green, "Goals and plan", "${f0(d.budget)} kcal a day", it, onGoals) })
                TilePair({ MeTile(Icons.Rounded.Kitchen, OneUi.Teal, "What have I got", "Fridge, freezer, cupboard", it, onPantry) },
                    { MeTile(Icons.Rounded.MonitorHeart, OneUi.Blue, "Show my GP", "For appointments", it, onGp) })
            }
        }
        item { SectionLabel("${uk.matty77o.leanline.lemy.LemyName.value} and reminders") }
        item { GroupCard {
            ListRow("${uk.matty77o.leanline.lemy.LemyName.value}", if (d.lemyOn) "On" else "Off", Icons.Rounded.Pets, OneUi.Orange, onClick = onLemy)
            ListRow("${uk.matty77o.leanline.lemy.LemyName.value}'s insights", "Personal suggestions", Icons.Rounded.Lightbulb, OneUi.Amber, onClick = onInsights)
            ListRow("Reminders", "Water, alarms, pep talk", Icons.Rounded.WaterDrop, OneUi.Teal, onClick = onReminders)
            ListRow("Sound and voice", "${uk.matty77o.leanline.lemy.LemyName.value}'s notification sound and talking", Icons.Rounded.Notifications, OneUi.Purple,
                onClick = uk.matty77o.leanline.ui.LocalNav.current.let { n -> { n.push(uk.matty77o.leanline.ui.Route.SoundVoice) } })
            ListRow("Challenges", "Races with your household or friends", androidx.compose.material.icons.Icons.Rounded.Star, OneUi.Orange,
                onClick = uk.matty77o.leanline.ui.LocalNav.current.let { n -> { n.push(uk.matty77o.leanline.ui.Route.Challenges) } })
            ListRow("Feast days", "Calories off on holidays you celebrate", androidx.compose.material.icons.Icons.Rounded.Celebration, OneUi.Pink, onClick = uk.matty77o.leanline.ui.LocalNav.current.let { n -> { n.push(uk.matty77o.leanline.ui.Route.FeastDays) } })
        } }
        item { SectionLabel("Setup") }
        item { GroupCard {
            ListRow("Focus and setup", d.focus, Icons.Rounded.Tune, OneUi.Purple, onClick = onSetup)
            ListRow("Today layout", "Reorder or hide cards", Icons.Rounded.SpaceDashboard, OneUi.Amber, onClick = onLayout)
            ListRow("Health Connect", d.healthConnect, Icons.Rounded.HealthAndSafety, OneUi.Blue, onClick = onConnections)
            ListRow("Nightscout", d.nightscout, Icons.Rounded.Bloodtype, OneUi.Red, onClick = onConnections)
            ListRow("AI photos and ideas", if (uk.matty77o.leanline.net.FoodPhoto.configured(LocalContext.current)) "On" else "Off. Free to set up, about 10 minutes",
                Icons.Rounded.PhotoCamera, OneUi.Purple, onClick = onConnections)
            ListRow("Lemy Plus", if (uk.matty77o.leanline.plus.Plus.active.collectAsState().value) "Unlocked" else "Optional extras, no adverts", Icons.Rounded.Star, OneUi.Amber,
                onClick = uk.matty77o.leanline.ui.LocalNav.current.let { n -> { n.push(uk.matty77o.leanline.ui.Route.Plus()) } })
            ListRow("Privacy policy", "What Lemy keeps and shares (very little)", Icons.Rounded.Lock, OneUi.Blue,
                onClick = LocalContext.current.let { c -> { runCatching { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse(uk.matty77o.leanline.BuildConfig.PRIVACY_URL)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } } })
            ListRow("Battery and background", "What runs while Lemy is closed", Icons.Rounded.Tune, OneUi.Green,
                onClick = uk.matty77o.leanline.ui.LocalNav.current.let { n -> { n.push(uk.matty77o.leanline.ui.Route.Battery) } })
            ListRow("Permissions", permissions.ifBlank { "Allow what Lemy needs" }, Icons.Rounded.Lock, OneUi.Amber, onClick = onPermissions)
        } }
        item { SectionLabel("App") }
        item { GroupCard {
            ListRow("Backup and data", "Back up, restore, export, look", Icons.Rounded.Backup, OneUi.Purple, onClick = onData)
            ListRow("Updates", d.version, Icons.Rounded.SystemUpdate, OneUi.Blue, onClick = onUpdate)
            ListRow("What's new", "Everything in " + uk.matty77o.leanline.BuildConfig.VERSION_NAME.substringBeforeLast('.'), Icons.Rounded.Flag, OneUi.Pink, onClick = onWhatsNew)
            ListRow("How it works", "The science behind the numbers", Icons.Rounded.Info, OneUi.Teal, onClick = onAbout)
            ListRow("Take the tour", "${uk.matty77o.leanline.lemy.LemyName.value} shows you round every screen", Icons.Rounded.Pets, OneUi.Orange, onClick = { uk.matty77o.leanline.ui.Tour.requested = true })
        } }
        item { Note("Lemy is an estimation tool, not medical advice. It never gives insulin or medication advice.", Modifier.padding(horizontal = 28.dp, vertical = 12.dp)) }
    }
}

@Composable
private fun TilePair(a: @Composable (Modifier) -> Unit, b: (@Composable (Modifier) -> Unit)?) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        a(Modifier.weight(1f)); if (b != null) b(Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
    }

@Composable
private fun MeTile(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: androidx.compose.ui.graphics.Color, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.heightIn(min = 124.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surface)
        .bouncyClick(onClick).padding(16.dp)) {
        androidx.compose.foundation.layout.Box(Modifier.size(42.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint) }
        Spacer(Modifier.height(14.dp))
        uk.matty77o.leanline.ui.FitLine(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, minScale = 0.75f)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

private val CARD_NAMES = mapOf("hero" to "Your rings (big ring and macros)", "tiles" to "Weight, goal, steps, sleep, water", "meals" to "Meals",
    "glucose" to "Glucose (Nightscout)", "journey" to "Journey to goal", "nutrients" to "Nutrients and energy", "prediction" to "Goal date prediction")

@Composable
fun LayoutScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val order by vm.cardOrder.collectAsState()
    val hidden by vm.hiddenCards.collectAsState()
    SubPage("Today screen layout", { nav.pop() }, "Choose your rings, then reorder or hide the cards below") {
        item {
            AppCard {
                val ctx = LocalContext.current
                var simple by remember { mutableStateOf(uk.matty77o.leanline.ui.screens.TodayPrefs.simple(ctx)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Simple Today", style = MaterialTheme.typography.titleMedium)
                        Text("Just the basics: your rings, meals and glucose if you use it. Everything else is one tap away under Show more.",
                            style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
                    }
                    Switch(simple, { simple = it; uk.matty77o.leanline.ui.screens.TodayPrefs.setSimple(ctx, it) })
                }
            }
        }
        item { RingsPicker() }
        item {
            AppCard {
                val ctx = LocalContext.current
                var live by remember { mutableStateOf(uk.matty77o.leanline.LiveIcon.enabled(ctx)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Live app icon", style = MaterialTheme.typography.titleMedium)
                        Text("The ring on Lemy's icon fills up as you eat (in quarters) and turns orange if you go over. It updates when you leave the app.",
                            style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
                    }
                    Switch(live, { live = it; uk.matty77o.leanline.LiveIcon.setEnabled(ctx, it) })
                }
            }
        }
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
                    onClick = { exportJson.launch("lemy-backup-${Dates.today()}.json") })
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
        item { SectionLabel("Look") }
        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val version = uk.matty77o.leanline.ui.LocalLookVersion.current
            var on by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(uk.matty77o.leanline.ui.LookPrefs.wallpaper(ctx)) }
            GroupCard { ListRow("Colours from my wallpaper", if (android.os.Build.VERSION.SDK_INT >= 31) "Lemy matches your phone's colours" else "Needs Android 12 or newer",
                Icons.Rounded.Palette, OneUi.Purple, chevron = false, trailing = {
                    androidx.compose.material3.Switch(on, { v -> on = v; uk.matty77o.leanline.ui.LookPrefs.setWallpaper(ctx, v); version.intValue++ },
                        enabled = android.os.Build.VERSION.SDK_INT >= 31)
                }) }
        }
        item {
            if (uk.matty77o.leanline.plus.Plus.active.collectAsState().value) SeasonThemeCard()
            else PlusLocked(uk.matty77o.leanline.plus.PlusFeature.SEASONS, Modifier.padding(horizontal = 14.dp))
        }
        item { SectionLabel("Danger zone") }
        item {
            val c = LocalContext.current
            var crash by remember { mutableStateOf(uk.matty77o.leanline.CrashReports.enabled(c)) }
            AppCard(padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Send crash reports", style = MaterialTheme.typography.titleMedium)
                        Text("If Lemy closes unexpectedly, what went wrong in the app (plus your phone model and Android version) is sent so it can be fixed. Nothing you log is included.",
                            style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
                    }
                    Switch(crash, { crash = it; uk.matty77o.leanline.CrashReports.setEnabled(c, it) })
                }
            }
        }
        item { GroupCard { ListRow("Delete all data", "Removes everything from this phone", Icons.Rounded.DeleteForever, OneUi.Red, onClick = { confirmDelete = true }) } }
        item { Note("On-phone automatic backups use this installation’s Android Keystore and may not survive uninstalling or moving to another phone. Off-device copies use the same key unless you set a portable passphrase; portable copies can be restored on another installation with that passphrase. Manual JSON/CSV exports are unencrypted files.",
            Modifier.padding(horizontal = 28.dp, vertical = 12.dp)) }
    }
    if (showPortableSetup) uk.matty77o.leanline.ui.LemyDialog(
        onDismissRequest = { showPortableSetup = false; newPortablePassphrase = ""; confirmPortablePassphrase = "" },
        title = { Text("Portable backup passphrase") },
        text = {
            Column {
                Text("Use at least 12 characters. Future off-device backups will be encrypted with this passphrase so they can be restored after reinstall or on another phone. Keep it safe; Lemy cannot recover it.")
                androidx.compose.material3.TextField(newPortablePassphrase, { newPortablePassphrase = it }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    label = { Text("Backup passphrase") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                androidx.compose.material3.TextField(confirmPortablePassphrase, { confirmPortablePassphrase = it }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text("Confirm passphrase") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            }
        },
        confirmButton = {
            uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = {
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
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { showPortableSetup = false; newPortablePassphrase = ""; confirmPortablePassphrase = "" }) { Text("Cancel") } }
    )
    if (showRestorePassphrase && encryptedBackupBytes != null) uk.matty77o.leanline.ui.LemyDialog(
        onDismissRequest = { showRestorePassphrase = false; encryptedBackupBytes = null; restorePassphrase = "" },
        title = { Text("Unlock portable backup") },
        text = {
            Column {
                Text("Enter the passphrase used when this backup was created.")
                androidx.compose.material3.TextField(restorePassphrase, { restorePassphrase = it }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    label = { Text("Backup passphrase") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            }
        },
        confirmButton = {
            uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = {
                val bytes = encryptedBackupBytes
                if (bytes != null) scope.launch {
                    try {
                        pendingRestore = withContext(Dispatchers.IO) { AutoBackup.decryptExternalBackup(ctx, bytes, restorePassphrase) }
                        showRestorePassphrase = false; encryptedBackupBytes = null; restorePassphrase = ""
                    } catch (e: Exception) { vm.message.value = "That passphrase did not unlock the backup: " + (e.message ?: "check the password") }
                }
            }) { Text("Unlock backup") }
        },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { showRestorePassphrase = false; encryptedBackupBytes = null; restorePassphrase = "" }) { Text("Cancel") } }
    )
    if (confirmDelete) uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete all data?") },
        text = { Text("Every food entry, weigh-in, workout and your profile will be removed from this phone. Back up first if you might want it back.") },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { vm.deleteEverything(); confirmDelete = false; nav.home(uk.matty77o.leanline.ui.Tab.TODAY) }) { Text("Delete everything") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { confirmDelete = false }) { Text("Cancel") } })
    pendingRestore?.let { json ->
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { pendingRestore = null }, title = { Text("Restore this backup?") },
            text = { Text("This replaces everything currently in Lemy with the backup's contents.") },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = {
                pendingRestore = null
                scope.launch { vm.message.value = try { vm.restore(json) } catch (e: Exception) { "Restore failed: ${e.message}" } }
            }) { Text("Restore") } },
            dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { pendingRestore = null }) { Text("Cancel") } })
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
                    "Digesting food costs about 25% of protein energy, 7.5% of carbohydrate and 2% of fat.",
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
                    "Burned fat leaves mostly as carbon dioxide you breathe out (about 84%) and the rest as water. Measuring that needs lab equipment.",
                    "Toilet visits and sweat change the scales, but they aren't fat loss and don't burn meaningful calories."
                ).forEach { Note("• $it") }
            }
        }
        item {
            AppCard {
                CardTitle("Targets", icon = Icons.Rounded.Info, tint = OneUi.Purple)
                listOf(
                    "Protein 1.6 g per kg (at most 35% of calories). Fat at least 30% of calories. Carbs fill the rest after fibre.",
                    "Saturates up to 10% of energy (UK SACN). Sugars scale from the UK reference intake of 90 g. Fibre 30 g and salt 6 g are UK guidance.",
                    "The deficit is capped at 25% of maintenance, and calories never go below 1,500 (men) or 1,200 (women).",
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
        if (!ok) vm.message.value = "Notifications are off for Lemy. Turn them on in Android settings to get reminders."
        pendingWaterEnable = false
        pendingMorningEnable = false
        pendingWeighInEnable = false
    }
    SubPage("Water and reminders", { nav.pop() }) {
        item { HourlyStepsCard() }
        item {
            var nudges by remember { mutableStateOf(uk.matty77o.leanline.remind.ExerciseNudges.enabled(context)) }
            AppCard {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Exercise ideas", style = MaterialTheme.typography.titleMedium)
                        Text("One idea a day (a dance, strength session or walk) if you haven't exercised, and \"Exercise till you're in range\" when your sugar is high. Never when you're low or after a seizure.",
                            style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
                    }
                    androidx.compose.material3.Switch(nudges, { nudges = it; uk.matty77o.leanline.remind.ExerciseNudges.setEnabled(context, it) })
                }
            }
        }
        item { LowFoodAlarmCard() }
        item { PepTalkCard() }
        item { LemyTipsSettingsCard() }
        item { MoodSettingsCard() }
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
                uk.matty77o.leanline.ui.OutlinePillButton(
                    onClick = {
                        val sent = uk.matty77o.leanline.remind.WaterNotifications.sendTest(context)
                        vm.message.value = if (sent) "Test notification sent. Check your notification shade." else "Lemy cannot post notifications. Check Android notification permission and the Water channel in Settings."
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
                Text("Lemy estimates your overnight sleep from long periods when your phone screen is off, then the time you start using it in the morning. No smartwatch or nightly logging needed.", style = MaterialTheme.typography.bodyMedium)
                Note("This is an estimate of your phone's inactive window, not proof that you were asleep. It can be wrong if your phone is idle while you're awake or used during the night. Health Connect sleep data takes priority.")
                Text(if (usageAccess) "Phone usage access is enabled." else "Android Usage Access is needed once to read screen on/off times.", style = MaterialTheme.typography.bodyMedium)
                uk.matty77o.leanline.ui.PillButton(onClick = {
                    uk.matty77o.leanline.remind.SleepTracking.enable(context)
                    uk.matty77o.leanline.remind.SleepTracking.openAccessSettings(context)
                }, modifier = Modifier.fillMaxWidth()) { Text(if (usageAccess) "Review phone usage access" else "Set up automatic sleep tracking") }
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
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
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = { notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Allow Lemy notifications")
                    }
                }
            }
        }
        item {
            uk.matty77o.leanline.ui.PillButton(onClick = {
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
                if (!M.canExact(ctx)) "On. For the alarm to go off bang on time, allow \"Alarms and reminders\" for Lemy in Settings → Apps → Lemy."
                else "On. Walk your first 100 steps in the morning and the hourly alarm starts from then."
            }
        }
    }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { finishEnable() }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Hourly move alarm", style = MaterialTheme.typography.titleMedium)
                Text("A loud alarm each hour you haven't moved, with a different little job each time (water, stairs, a lap of the house…). It stops once your steps count it.",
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
        uk.matty77o.leanline.ui.Expandable("How it works") {
            Note("Runs from your first 100 steps of the morning (or 10am) until 10pm. Plays at full alarm volume, even on silent. It won't ring during a call, gives up after 15 minutes, and \"Not now\" on the notification silences that hour.")
        }
        if (on) uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
            runCatching { uk.matty77o.leanline.move.MoveAlarmService.start(ctx) }
            msg = "Test alarm playing: do the job it shows or tap \"Not now\" to stop it."
        }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Test the alarm") }
        msg?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
    }
}


/** Full-screen siren if you're still under the adult minimum late in the evening. */
@Composable
internal fun LowFoodAlarmCard() {
    val ctx = LocalContext.current
    val A = uk.matty77o.leanline.motivate.LowFoodAlarm
    var on by remember { mutableStateOf(A.enabled(ctx)) }
    var start by remember { mutableStateOf(A.startMin(ctx)) }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Not eaten enough warning", style = MaterialTheme.typography.titleMedium)
                Text("If what you've logged is still under the adult minimum in the evening, a full-screen warning pops up with a siren. It checks again each hour until 10pm.",
                    style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
            }
            Switch(on, { on = it; A.setEnabled(ctx, it) })
        }
        if (on) {
            Text("First check at", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                A.START_CHOICES.forEach { m ->
                    androidx.compose.material3.FilterChip(selected = start == m, onClick = { start = m; A.setStart(ctx, m) },
                        label = { Text("${m / 60 - 12}pm") })
                }
            }
            Note("The minimum is 1500 kcal for men and 1200 for women, the usual safe floor without medical supervision. The siren uses your alarm volume, stops after a minute, and won't go off during a call or on a break or feast day.")
            if (!uk.matty77o.leanline.motivate.PepTalkPrefs.canFullScreen(ctx)) uk.matty77o.leanline.ui.OutlinePillButton(
                onClick = { runCatching { ctx.startActivity(uk.matty77o.leanline.motivate.PepTalkPrefs.fullScreenSettings(ctx)) } },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Allow full screen notifications") }
            uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                ctx.startActivity(android.content.Intent(ctx, uk.matty77o.leanline.motivate.LowFoodActivity::class.java).putExtra("test", true))
            }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Test the warning") }
        }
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
        msg = if (!P.canFullScreen(ctx)) "On. To pop up full screen, allow \"Full screen notifications\" for Lemy (button below)." else "On. See you tomorrow at about 10am."
    }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Daily pep talk", style = MaterialTheme.typography.titleMedium)
                Text("${uk.matty77o.leanline.lemy.LemyName.value} pops up between 10 and 11am with a line for you to say out loud.",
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
        if (on && !P.canFullScreen(ctx)) uk.matty77o.leanline.ui.OutlinePillButton(onClick = { runCatching { ctx.startActivity(P.fullScreenSettings(ctx)) } },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Allow full screen notifications") }
        if (on) uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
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
                Text("${uk.matty77o.leanline.lemy.LemyName.value} spots when you usually have a snack and nudges you 10 minutes before, with a lighter idea you've had before. ${uk.matty77o.leanline.lemy.LemyP.They} ${uk.matty77o.leanline.lemy.LemyP.v("keep", "keeps")} quiet if you've just eaten.",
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

/** Pick what the big ring, the two bars and the three small rings show. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RingsPicker() {
    val ctx = LocalContext.current
    val l by uk.matty77o.leanline.ui.RingPrefs.load(ctx).collectAsState()
    val all = uk.matty77o.leanline.engine.TodayRings.Metric.entries
    var editing by remember { mutableStateOf<Pair<String, Int>?>(null) }
    AppCard {
        Text("Your rings", style = MaterialTheme.typography.titleMedium)
        Text("Track what matters to you: sugar, carbs, fat or anything else can take the big ring. Tap one to change it. You can also hold the rings on Today.",
            style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.Muted)
        @Composable fun Slot(title: String, value: uk.matty77o.leanline.engine.TodayRings.Metric, key: Pair<String, Int>) {
            Row(Modifier.fillMaxWidth().clickable { editing = if (editing == key) null else key }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(value.label + "  ›", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
            }
            if (editing == key) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 8.dp)) {
                all.forEach { m ->
                    androidx.compose.material3.FilterChip(selected = m == value, onClick = {
                        val n = when (key.first) {
                            "hero" -> l.copy(hero = m)
                            "bars" -> l.copy(bars = l.bars.toMutableList().also { it[key.second] = m })
                            else -> l.copy(rings = l.rings.toMutableList().also { it[key.second] = m })
                        }
                        uk.matty77o.leanline.ui.RingPrefs.save(ctx, n); editing = null
                    }, label = { Text(m.label) })
                }
            }
        }
        Slot("Big ring", l.hero, "hero" to 0)
        l.bars.forEachIndexed { i, m -> Slot("Bar ${i + 1}", m, "bars" to i) }
        l.rings.forEachIndexed { i, m -> Slot("Small ring ${i + 1}", m, "rings" to i) }
        uk.matty77o.leanline.ui.SoftPillButton(onClick = { uk.matty77o.leanline.ui.RingPrefs.save(ctx, uk.matty77o.leanline.engine.TodayRings.DEFAULT) }) { Text("Back to calories, carbs, fat, protein, water, steps") }
    }
}
