package uk.matty77o.leanline.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

    SubPage("Connections", { nav.pop() }, "Choose what Leanline reads or writes through Health Connect. Your data stays under your control.") {
        // ---------------- Health Connect ----------------
        item {
            AppCard {
                CardTitle("Health Connect", icon = Icons.Rounded.HealthAndSafety)
                val s = hc
                when {
                    s == null -> Text("Checking…", color = Muted)
                    !s.available -> {
                        Text(if (s.needsUpdate) "Health Connect needs updating before Leanline can use it." else "Health Connect isn't available on this phone.",
                            style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = {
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
                        Text("Imports steps, sleep, workouts, weight and supported body-composition readings (including compatible VeSync scales via Samsung Health). Leanline can optionally write back only weigh-ins and water you record here.",
                            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
                        Button(onClick = { permissionLauncher.launch(HealthSync.PERMISSIONS.keys) }, shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(52.dp)) {
                            Text(if (connected) "Review permissions" else "Connect Health Connect")
                        }
                        if (connected) {
                            OutlinedButton(onClick = { vm.syncAll(true) }, enabled = !syncing, shape = RoundedCornerShape(50),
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
                        TextButton(onClick = {
                            runCatching { ctx.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }) { Text("Open Health Connect settings") }
                        Expandable("Getting your scale and Samsung Health in") {
                            listOf(
                                "In Samsung Health: Settings → Health Connect → allow it to share steps, exercise, sleep, weight and body composition.",
                                "VeSync scale: in the VeSync app, link Samsung Health. Readings then flow VeSync → Samsung Health → Health Connect → Leanline.",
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
                Text("Shows your CGM glucose next to meals and on Today. Display only. Leanline never gives insulin or treatment advice.",
                    style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(12.dp))
                TextFieldRow("Nightscout address", url, { url = it; testResult = null }, placeholder = "yoursite.herokuapp.com")
                TextFieldRow(if (isSecret) "API secret" else "Access token (readable role)", cred, { cred = it; testResult = null }, visual = PasswordVisualTransformation())
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("This is my API secret, not a token", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Switch(isSecret, { isSecret = it })
                }
                Note("A read-only token is safest: in Nightscout go to Admin tools → add a subject with the \"readable\" role and copy its token. It's stored encrypted on this phone.")
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        testing = true; testResult = null
                        scope.launch {
                            testResult = try {
                                val clean = url.trim().trimEnd('/').let { if (it.startsWith("http")) it else "https://$it" }
                                vm.testNightscout(NsConfig(clean, cred.trim(), isSecret))?.let { "Works. Latest reading ${f1(it.mmol)} mmol/L ${Glucose.arrow(it.direction)} at ${Dates.clock(it.epochMs)}" }
                                    ?: "Connected, but no readings found"
                            } catch (e: Exception) { "Couldn't connect: ${e.message}" }
                            testing = false
                        }
                    }, enabled = url.isNotBlank() && !testing, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).height(52.dp)) { Text(if (testing) "Testing…" else "Test") }
                    Button(onClick = { vm.saveNightscout(url, cred, isSecret) }, enabled = url.isNotBlank(), shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f).height(52.dp)) { Text(if (ns != null) "Save" else "Connect") }
                }
                testResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = if (it.startsWith("Works")) OneUi.Green else OneUi.Orange, modifier = Modifier.padding(top = 10.dp)) }
                if (ns != null) {
                    Note("Last sync ${Dates.ago(Nightscout.lastSync(ctx))}")
                    Nightscout.lastError(ctx)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = OneUi.Orange) }
                    TextButton(onClick = { vm.disconnectNightscout() }) { Text("Disconnect and remove glucose data", color = OneUi.Red) }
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
                CardTitle("📷 Food photos")
                Text("Snap a meal or a menu from Ask Lemy. Photos go only to your own Cloudflare Worker, and only when you take one. It names the foods; calories always come from UK food data and you check everything before it's logged.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
                TextFieldRow("Worker address (https://…workers.dev)", url, { url = it; result = null })
                TextFieldRow(if (hasKey) "Password (saved; type to replace)" else "Password (APP_KEY)", key, { key = it; result = null }, visual = PasswordVisualTransformation())
                Note("The password is stored encrypted on this phone and never leaves it except to your Worker.")
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        uk.matty77o.leanline.net.FoodPhoto.save(ctx, url, key.takeIf { it.isNotBlank() }); key = ""
                        busy = true; result = null
                        scope.launch {
                            result = try { "Works. Model: " + uk.matty77o.leanline.net.FoodPhoto.ping(ctx) } catch (e: Exception) { "Couldn't connect: ${e.message}" }
                            busy = false
                        }
                    }, enabled = url.startsWith("https://") && (hasKey || key.isNotBlank()) && !busy, shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f).height(52.dp)) { Text(if (busy) "Checking…" else "Save and test") }
                    Button(onClick = {
                        busy = true; result = null
                        scope.launch {
                            result = try { uk.matty77o.leanline.net.FoodPhoto.setup(ctx) } catch (e: Exception) { "Couldn't set up: ${e.message}" }
                            busy = false
                        }
                    }, enabled = uk.matty77o.leanline.net.FoodPhoto.configured(ctx) && !busy, shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f).height(52.dp)) { Text("Set up photo logging") }
                }
                Note("Tap \"Set up photo logging\" once: it accepts Meta's licence for the vision model on your Cloudflare account.")
                result?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = if (it.startsWith("Works") || it.startsWith("Licence")) OneUi.Green else OneUi.Orange, modifier = Modifier.padding(top = 10.dp)) }
            }
        }
    }
}
