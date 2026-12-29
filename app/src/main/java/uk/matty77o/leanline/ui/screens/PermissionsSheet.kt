package uk.matty77o.leanline.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi

/** Every permission and special access Lemy uses, with what it's for, whether it's on, and one tap to allow it. */
object AppPermissions {
    enum class Kind { RUNTIME, SETTINGS }
    data class Item(val key: String, val title: String, val why: String, val essential: Boolean, val kind: Kind, val runtime: List<String> = emptyList(),
                    val isOn: (Context) -> Boolean, val open: (Context) -> Unit = {})

    private fun has(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    private fun go(ctx: Context, i: Intent) { runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    private fun pkg(ctx: Context) = Uri.parse("package:${ctx.packageName}")

    fun all(ctx: Context): List<Item> = buildList {
        if (Build.VERSION.SDK_INT >= 33) add(Item("notif", "Notifications", "Reminders, ${uk.matty77o.leanline.lemy.LemyName.value}, glucose alerts and the exercise lock", true, Kind.RUNTIME,
            listOf(Manifest.permission.POST_NOTIFICATIONS), { has(it, Manifest.permission.POST_NOTIFICATIONS) }))
        if (Build.VERSION.SDK_INT >= 29) add(Item("activity", "Physical activity", "Counts steps when Health Connect can't", true, Kind.RUNTIME,
            listOf(Manifest.permission.ACTIVITY_RECOGNITION), { has(it, Manifest.permission.ACTIVITY_RECOGNITION) }))
        add(Item("location", "Location", "GPS walks and the route map", false, Kind.RUNTIME,
            listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), { has(it, Manifest.permission.ACCESS_FINE_LOCATION) }))
        add(Item("camera", "Camera", "Scanning barcodes, food labels and photos", false, Kind.RUNTIME,
            listOf(Manifest.permission.CAMERA), { has(it, Manifest.permission.CAMERA) }))
        add(Item("mic", "Microphone", "Speaking to ${uk.matty77o.leanline.lemy.LemyName.value}", false, Kind.RUNTIME, listOf(Manifest.permission.RECORD_AUDIO), { has(it, Manifest.permission.RECORD_AUDIO) }))
        if (Build.VERSION.SDK_INT >= 31) add(Item("alarms", "Alarms and reminders", "So reminders and the move alarm arrive on time", true, Kind.SETTINGS,
            isOn = { it.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms() },
            open = { go(it, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg(it))) }))
        add(Item("battery", "Run in the background", "Stops the phone pausing sync, step counting and reminders", true, Kind.SETTINGS,
            isOn = { it.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(it.packageName) },
            open = { go(it, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg(it))) }))
        if (Build.VERSION.SDK_INT >= 34) add(Item("fullscreen", "Full-screen alerts", "The move alarm, pep talk and urgent glucose alerts", false, Kind.SETTINGS,
            isOn = { it.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent() },
            open = { go(it, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg(it))) }))
        add(Item("overlay", "Display over other apps", "${uk.matty77o.leanline.lemy.LemyName.value}'s bubble and glucose pop-ups", false, Kind.SETTINGS,
            isOn = { Settings.canDrawOverlays(it) }, open = { go(it, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg(it))) }))
        add(Item("lemy", "${uk.matty77o.leanline.lemy.LemyName.value} (accessibility)", "${uk.matty77o.leanline.lemy.LemyName.value} in food apps, the exercise lock, and blocking workout apps when exercise isn't safe", false, Kind.SETTINGS,
            isOn = { uk.matty77o.leanline.lemy.LemyPrefs.serviceOn(it) }, open = { go(it, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }))
        add(Item("listener", "Notification access", "Reading CamAPS FX glucose, and clearing workout app reminders when exercise isn't safe", false, Kind.SETTINGS,
            isOn = { androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(it).contains(it.packageName) },
            open = { go(it, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }))
        add(Item("usage", "Usage access", "Estimates sleep from when the phone was last used", false, Kind.SETTINGS,
            isOn = { uk.matty77o.leanline.remind.SleepTracking.hasUsageAccess(it) }, open = { go(it, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }))
    }

    fun missingEssential(ctx: Context) = all(ctx).filter { it.essential && !runCatching { it.isOn(ctx) }.getOrDefault(true) }

    private const val PREFS = "permissions_popup"
    /** Pop up on opening the app when something essential is off, at most once a week (and never during setup). */
    fun shouldPopUp(ctx: Context): Boolean {
        if (Build.FINGERPRINT == "robolectric") return false // not in test screenshots
        if (!uk.matty77o.leanline.setup.AppSetup.done(ctx) || missingEssential(ctx).isEmpty()) return false
        val last = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("shown", 0L)
        return System.currentTimeMillis() - last > 7L * 86_400_000
    }
    fun markShown(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("shown", System.currentTimeMillis()).apply()
}

@Composable
fun PermissionsSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    val items = remember(tick) { AppPermissions.all(ctx).map { it to runCatching { it.isOn(ctx) }.getOrDefault(false) } }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val missingRuntime = items.filter { (i, on) -> !on && i.kind == AppPermissions.Kind.RUNTIME }.flatMap { it.first.runtime }
    val onCount = items.count { it.second }

    uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = onClose,
        title = { Text("Permissions") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Text("$onCount of ${items.size} on. ★ = needed for the app to work properly; the rest are for the features that use them.",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
                if (missingRuntime.isNotEmpty()) uk.matty77o.leanline.ui.PillButton(onClick = { launcher.launch(missingRuntime.toTypedArray()) }, shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text("Allow the quick ones (${missingRuntime.size})") }
                items.forEach { (i, on) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text((if (i.essential) "★ " else "") + i.title, style = MaterialTheme.typography.titleSmall)
                            Text(i.why, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        if (on) Text("✅", fontSize = 20.sp)
                        else uk.matty77o.leanline.ui.SoftPillButton(onClick = {
                            if (i.kind == AppPermissions.Kind.RUNTIME) launcher.launch(i.runtime.toTypedArray()) else i.open(ctx)
                        }) { Text(if (i.kind == AppPermissions.Kind.RUNTIME) "Allow" else "Open", color = OneUi.Blue) }
                    }
                }
                Text("Settings pages open in Android: turn Lemy on there, then press back.", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = onClose) { Text("Done") } })
}
