package uk.matty77o.leanline.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bloodtype
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import kotlinx.coroutines.launch
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.health.HealthSync
import uk.matty77o.leanline.net.Nightscout
import uk.matty77o.leanline.net.NsConfig
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.Expandable
import uk.matty77o.leanline.ui.Glucose
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.Tag
import uk.matty77o.leanline.ui.TextFieldRow
import uk.matty77o.leanline.ui.f1

@Composable
fun ConnectionsScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val hc by vm.hcStatus.collectAsState()
    val ns by vm.nsConfig.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val weights by vm.importedWeights.collectAsState()
    val workouts by vm.importedWorkouts.collectAsState()
    LaunchedEffect(Unit) { vm.refreshHcStatus() }

    val permissionLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        vm.refreshHcStatus(); vm.syncAll(true)
    }

    SubPage("Connections", { nav.pop() }, "Choose what Lemy reads or writes through Health Connect. Your data stays under your control.") {
        item { HouseholdSyncCard() }
        item { WeatherCard() }
        // ---------------- Health Connect ----------------
        item {
            AppCard {
                CardTitle("Health Connect", icon = Icons.Rounded.HealthAndSafety)
                val s = hc
                when {
                    s == null -> Text("Checking…", color = Muted)
                    !s.available -> {
                        Text(if (s.needsUpdate) "Health Connect needs updating before Lemy can use it." else "Health Connect isn't available on this phone.",
                            style = MaterialTheme.typography.bodyLarge)
                        uk.matty77o.leanline.ui.PillButton(onClick = {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(52.dp)) { Text("Get Health Connect") }
                    }
                    else -> {
                        val connected = s.granted.isNotEmpty()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Tag(if (connected) "Connected" else "Not connected", if (connected) OneUi.Green else OneUi.Orange)
                            Spacer(Modifier.width(8.dp))
                            if (connected) Text("Last sync ${Dates.ago(s.lastSyncMs)}", style = MaterialTheme.typography.bodyMedium, color = Muted)
                        }
                        Text("Imports steps, sleep, workouts, weight and supported body-composition readings (including compatible VeSync scales via Samsung Health). Lemy can optionally write back only weigh-ins and water you record here.",
                            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
                        uk.matty77o.leanline.ui.PillButton(onClick = { permissionLauncher.launch(HealthSync.PERMISSIONS.keys) }, shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(52.dp)) {
                            Text(if (connected) "Review permissions" else "Connect Health Connect")
                        }
                        if (connected) {
                            uk.matty77o.leanline.ui.OutlinePillButton(onClick = { vm.syncAll(true) }, enabled = !syncing, shape = RoundedCornerShape(50),
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp)) { Text(if (syncing) "Syncing…" else "Sync now") }
                            s.summary?.let { Note(it) }
                            KeyValue("Weigh-ins imported", weights.toString())
                            KeyValue("Workouts imported", workouts.toString())
                            if (s.sources.isNotEmpty()) KeyValue("Data from", s.sources.sorted().joinToString(", "))
                            s.lastError?.let { Text("Some data couldn't be read:\n$it", style = MaterialTheme.typography.bodySmall, color = OneUi.Orange, modifier = Modifier.padding(top = 6.dp)) }
                        }
                        Expandable("Permissions (${s.granted.size} of ${HealthSync.PERMISSIONS.size})") {
                            HealthSync.PERMISSIONS.forEach { (perm, label) ->
                                val ok = perm in s.granted
                                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (ok) OneUi.Green else Muted, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(12.dp)); Text(label, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                        uk.matty77o.leanline.ui.SoftPillButton(onClick = {
                            runCatching { ctx.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }) { Text("Open Health Connect settings") }
                        Expandable("Getting your scale and Samsung Health in") {
                            listOf(
                                "In Samsung Health: Settings → Health Connect → allow it to share steps, exercise, sleep, weight and body composition.",
                                "VeSync scale: in the VeSync app, link Samsung Health. Readings then flow VeSync → Samsung Health → Health Connect → Lemy.",
                                "Health Connect aggregates daily steps using its configured source priority. Workout sessions are separately checked for time overlap before import.",
                                "Your own manual entry for a day always wins over imported data."
                            ).forEach { Note("• $it") }
                        }
                    }
                }
            }
        }
        // ---------------- CamAPS FX, and Lemy's glucose alerts ----------------
        item { if (uk.matty77o.leanline.setup.AppSetup.source(androidx.compose.ui.platform.LocalContext.current) == uk.matty77o.leanline.setup.AppSetup.GlucoseSource.CAMAPS) CamApsAccessCard() }
        item { HypoPlanCard() }
        // ---------------- Nightscout ----------------
        item {
            var url by remember(ns) { mutableStateOf(ns?.url ?: "") }
            var cred by remember(ns) { mutableStateOf(ns?.credential ?: "") }
            var isSecret by remember(ns) { mutableStateOf(ns?.isApiSecret ?: false) }
            var testResult by remember { mutableStateOf<String?>(null) }
            var testing by remember { mutableStateOf(false) }
            AppCard {
                CardTitle("Nightscout", if (ns != null) "Connected" else "Optional", Icons.Rounded.Bloodtype, OneUi.Red)
                Text("Shows your CGM glucose next to meals and on Today. Display only. Lemy never gives insulin or treatment advice.",
                    style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(12.dp))
                TextFieldRow("Nightscout address", url, { url = it; testResult = null }, placeholder = "yoursite.herokuapp.com")
                TextFieldRow(if (isSecret) "API secret" else "Access token (readable role)", cred, { cred = it; testResult = null }, visual = PasswordVisualTransformation())
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("This is my API secret, not a token", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Switch(isSecret, { isSecret = it })
                }
                Note("A read-only token is safest: in Nightscout go to Admin tools → add a subject with the \"readable\" role and copy its token. It's stored encrypted on this phone.")
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                        testing = true; testResult = null
                        scope.launch {
                            testResult = try {
                                val clean = url.trim().trimEnd('/').let { if (it.startsWith("http")) it else "https://$it" }
                                vm.testNightscout(NsConfig(clean, cred.trim(), isSecret))?.let { "Works. Latest reading ${uk.matty77o.leanline.ui.d1(it.mmol)} mmol/L ${Glucose.arrow(it.direction)} at ${Dates.clock(it.epochMs)}" }
                                    ?: "Connected, but no readings found"
                            } catch (e: Exception) { "Couldn't connect: ${e.message}" }
                            testing = false
                        }
                    }, enabled = url.isNotBlank() && !testing, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text(if (testing) "Testing…" else "Test") }
                    uk.matty77o.leanline.ui.PillButton(onClick = { vm.saveNightscout(url, cred, isSecret) }, enabled = url.isNotBlank(), shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text(if (ns != null) "Save" else "Connect") }
                }
                testResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = if (it.startsWith("Works")) OneUi.Green else OneUi.Orange, modifier = Modifier.padding(top = 10.dp)) }
                if (ns != null) {
                    Note("Last sync ${Dates.ago(Nightscout.lastSync(ctx))}")
                    Nightscout.lastError(ctx)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = OneUi.Orange) }
                    uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.disconnectNightscout() }) { Text("Disconnect and remove glucose data", color = OneUi.Red) }
                }
            }
        }
        // ---------------- Food photos (your Cloudflare Worker) ----------------
        item {
            var url by remember { mutableStateOf(uk.matty77o.leanline.net.FoodPhoto.url(ctx)) }
            var key by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            var result by remember { mutableStateOf<String?>(null) }
            val hasKey = uk.matty77o.leanline.net.FoodPhoto.hasKey(ctx)
            AppCard {
                CardTitle("🧰 Your Lemy Worker")
                Text("Optional, and free on your own Cloudflare account. It can do three things, each switched on separately and each working without the others: " +
                    "AI photos and ideas (snap a meal or menu, type a list, recipe ideas), ${uk.matty77o.leanline.lemy.LemyName.value}'s natural voice (Plus), and friend groups. " +
                    "The AI names foods; calories always come from UK food data and you check everything before it's logged. Test shows which parts are on.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://matty77o.github.io/lemy/help/#worker")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                    shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Open the step-by-step setup guide") }
                TextFieldRow("Worker address (https://…workers.dev)", url, { url = it; result = null })
                TextFieldRow(if (hasKey) "Password (saved; type to replace)" else "Password (APP_KEY)", key, { key = it; result = null }, visual = PasswordVisualTransformation())
                Note("The password is stored encrypted on this phone and never leaves it except to your Worker.")
                // Stacked full width, so the labels never wrap or get cut off on narrow phones or with large text
                Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                        uk.matty77o.leanline.net.FoodPhoto.save(ctx, url, key.takeIf { it.isNotBlank() }); key = ""
                        busy = true; result = null
                        scope.launch {
                            result = try { uk.matty77o.leanline.net.FoodPhoto.ping(ctx) } catch (e: Exception) { "Couldn't connect: ${e.message}" }
                            busy = false
                        }
                    }, enabled = url.startsWith("https://") && (hasKey || key.isNotBlank()) && !busy, shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(if (busy) "Checking…" else "Save and test") }
                    uk.matty77o.leanline.ui.PillButton(onClick = {
                        busy = true; result = null
                        scope.launch {
                            result = try { uk.matty77o.leanline.net.FoodPhoto.setup(ctx) } catch (e: Exception) { "Couldn't set up: ${e.message}" }
                            busy = false
                        }
                    }, enabled = uk.matty77o.leanline.net.FoodPhoto.configured(ctx) && !busy, shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Set up photo logging") }
                }
                Note("Tap \"Set up photo logging\" once: it accepts Meta's licence for the vision model on your Cloudflare account.")
                result?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = if (it.startsWith("Works") || it.startsWith("Licence")) OneUi.Green else OneUi.Orange, modifier = Modifier.padding(top = 10.dp)) }
            }
        }
    }
}


/**
 * Household sync set-up: your own MySQL/MariaDB login (kept encrypted on the phone) and a household code. Type the
 * same code on the other phone to share What have I got and the shopping list.
 */
@Composable
private fun HouseholdSyncCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val S = uk.matty77o.leanline.sync.HouseholdSync
    val saved = remember { S.config(ctx) }
    var editing by remember { mutableStateOf(saved == null) }
    var host by remember { mutableStateOf(saved?.host ?: "") }
    var port by remember { mutableStateOf(saved?.port?.toString() ?: "3306") }
    var db by remember { mutableStateOf(saved?.db ?: "") }
    var user by remember { mutableStateOf(saved?.user ?: "") }
    var pass by remember { mutableStateOf(saved?.password ?: "") }
    var code by remember { mutableStateOf(saved?.code ?: "") }
    var status by remember { mutableStateOf(S.status(ctx)) }
    var busy by remember { mutableStateOf(false) }
    val ok = host.isNotBlank() && port.toIntOrNull() != null && db.isNotBlank() && user.isNotBlank() && pass.isNotBlank() && code.filter { it.isLetterOrDigit() }.length >= 8
    fun cfg() = uk.matty77o.leanline.sync.HouseholdSync.Config(host, port.toInt(), db, user, pass, code)
    AppCard {
        CardTitle("Household sync")
        uk.matty77o.leanline.ui.MoreText("Share What have I got, the shopping list, recipes and food corrections between phones with the same household code, and race each other in household challenges (Me → Household challenges). Recipes show who made them, and a food fixed on one phone is fixed on the other. Diaries, weights and health stay on each phone.")
        if (!editing && saved != null) {
            KeyValue("Household code", saved.code, "Type this on the other phone")
            KeyValue("Database", "${saved.db} on ${saved.host}", null)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                uk.matty77o.leanline.ui.PillButton(enabled = !busy, onClick = { busy = true; scope.launch { status = S.syncNow(ctx); busy = false } }, modifier = Modifier.weight(1f)) {
                    uk.matty77o.leanline.ui.ButtonText(if (busy) "Syncing…" else "Sync now") }
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = { editing = true }, modifier = Modifier.weight(1f)) { uk.matty77o.leanline.ui.ButtonText("Change") }
            }
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { S.turnOff(ctx); editing = true; status = null }) { Text("Turn off on this phone", color = uk.matty77o.leanline.ui.OneUi.Red) }
        } else {
            TextFieldRow("Server (host)", host, { host = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextFieldRow("Port", port, { port = it.filter(Char::isDigit).take(5) }, Modifier.weight(0.4f))
                TextFieldRow("Database name", db, { db = it }, Modifier.weight(0.6f))
            }
            TextFieldRow("User", user, { user = it })
            androidx.compose.material3.TextField(pass, { pass = it }, label = { Text("Password") }, singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextFieldRow("Household code", code, { code = it.uppercase() }, Modifier.weight(1f))
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { code = S.newCode() }) { Text("New code") }
            }
            Note("Make a code on the first phone, then type the same code on the other. The login is kept encrypted on this phone and is never in the app's code. Your lists are encrypted with the household code before they're sent, so the database host can't read them.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                uk.matty77o.leanline.ui.OutlinePillButton(enabled = ok && !busy, onClick = { busy = true; scope.launch { status = S.test(cfg()); busy = false } }, modifier = Modifier.weight(1f)) {
                    uk.matty77o.leanline.ui.ButtonText("Test") }
                uk.matty77o.leanline.ui.PillButton(enabled = ok && !busy, onClick = { busy = true; S.save(ctx, cfg()); editing = false; scope.launch { status = S.syncNow(ctx); busy = false } },
                    modifier = Modifier.weight(1f)) { uk.matty77o.leanline.ui.ButtonText("Save and sync") }
            }
        }
        status?.let { Note(it) }
    }
}

/** Opt-in weather for learning how it changes your steps. Sends only a typed town's rough position to Open-Meteo. */
@Composable
private fun WeatherCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var place by remember { mutableStateOf(uk.matty77o.leanline.net.Weather.place(ctx)) }
    var town by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    AppCard {
        Text("🌦️ Weather", style = MaterialTheme.typography.titleMedium)
        Text("Lets Lemy learn how rain and cold change your steps, for a better step forecast. Off until you add a town. " +
            "Only the town's rough position (about 10 km) goes to Open-Meteo.com, never your GPS, and nothing about you.",
            style = MaterialTheme.typography.bodySmall, color = Muted)
        val p = place
        if (p != null) {
            Text("On for ${p.name}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
            uk.matty77o.leanline.ui.OutlinePillButton(onClick = { uk.matty77o.leanline.net.Weather.turnOff(ctx); place = null; msg = "Weather is off and its stored days were deleted." },
                modifier = Modifier.padding(top = 8.dp)) { Text("Turn off") }
        } else {
            androidx.compose.material3.TextField(town, { town = it }, label = { Text("Your town") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp), colors = uk.matty77o.leanline.ui.filledFieldColors())
            uk.matty77o.leanline.ui.PillButton(onClick = {
                busy = true; msg = null
                scope.launch {
                    val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { uk.matty77o.leanline.net.Weather.setTown(ctx, town) } }
                    busy = false
                    r.onSuccess { place = it; msg = "Got the last 3 months of weather for ${it.name}." }
                        .onFailure { msg = it.message ?: "Couldn't reach the weather service. Check your connection." }
                }
            }, enabled = town.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(if (busy) "Finding it…" else "Turn on weather") }
        }
        msg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp)) }
    }
}
