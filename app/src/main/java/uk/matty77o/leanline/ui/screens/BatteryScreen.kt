package uk.matty77o.leanline.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.GroupCard
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.SubPage

/** One thing Lemy can do in the background, how much battery it costs, and how to switch it. */
private class BgFeature(val name: String, val what: String, val cost: Cost, val isOn: (Context) -> Boolean,
                        val set: ((Context, Boolean) -> Unit)? = null, val settings: ((Context) -> Unit)? = null, val canTurnOn: Boolean = true, val note: () -> String? = { null })

private enum class Cost(val label: String) { HIGH("Higher battery use"), MEDIUM("Some battery use"), LOW("Very little battery") }

private fun openApp(ctx: Context, action: String) = runCatching {
    ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun features() = listOf(
    BgFeature("Automatic walk tracking", "Notices when you go out walking and records it with GPS", Cost.HIGH,
        { uk.matty77o.leanline.track.AutoWalkDetection.enabled(it) }, { c, on ->
            if (!on) uk.matty77o.leanline.track.AutoWalkDetection.disable(c)
            // Back on with the home you've already saved; if home or a permission is missing, open the walk page to finish.
            else if (!uk.matty77o.leanline.track.AutoWalkDetection.turnOn(c))
                c.startActivity(Intent(c, uk.matty77o.leanline.MainActivity::class.java).putExtra("open", "track")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }),
    BgFeature("Keep ready for walks", "A quiet notification so automatic walks always start, even when Lemy's closed (like LibreLink)", Cost.LOW,
        { uk.matty77o.leanline.track.AutoWalkDetection.enabled(it) && uk.matty77o.leanline.track.WalkWatchService.wanted(it) },
        { c, on -> uk.matty77o.leanline.track.WalkWatchService.setWanted(c, on) }),
    BgFeature("Hourly move alarm", "Asks you to get up and move each hour", Cost.MEDIUM,
        { uk.matty77o.leanline.move.MoveReminder.enabled(it) }, { c, on -> uk.matty77o.leanline.move.MoveReminder.setEnabled(c, on) }),
    BgFeature("${uk.matty77o.leanline.lemy.LemyName.value} in other apps", "Pops up in food and shopping apps, and runs the exercise lock", Cost.MEDIUM,
        { uk.matty77o.leanline.lemy.LemyPrefs.serviceOn(it) }, settings = { openApp(it, Settings.ACTION_ACCESSIBILITY_SETTINGS) },
        note = { uk.matty77o.leanline.lemy.LemyPrefs.offTodayReason() }),
    BgFeature("Glucose from CamAPS FX", "Reads your sugar from the CamAPS notification", Cost.LOW,
        { androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(it).contains(it.packageName) },
        settings = { openApp(it, "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS") }),
    BgFeature("Water reminders", "A nudge to drink through the day", Cost.LOW,
        { uk.matty77o.leanline.remind.WaterPrefs.get(it).remind },
        { c, on -> uk.matty77o.leanline.remind.WaterPrefs.let { w -> w.save(c, w.get(c).copy(remind = on)) } }),
    BgFeature("Pep talk", "A daily motivational message", Cost.LOW,
        { uk.matty77o.leanline.motivate.PepTalkPrefs.enabled(it) }, { c, on -> uk.matty77o.leanline.motivate.PepTalkPrefs.setEnabled(c, on) }),
    BgFeature("Snack alerts", "Warns you at times you usually snack", Cost.LOW,
        { uk.matty77o.leanline.remind.SnackAlerts.enabled(it) }, { c, on -> uk.matty77o.leanline.remind.SnackAlerts.setEnabled(c, on) }),
    BgFeature("Mood check-ins", "Asks how you're feeling now and then", Cost.LOW,
        { uk.matty77o.leanline.mood.MoodCheck.enabled(it) }, { c, on -> uk.matty77o.leanline.mood.MoodCheck.setEnabled(c, on) }),
    BgFeature("Exercise nudges", "Suggests a quick workout when you've been still", Cost.LOW,
        { uk.matty77o.leanline.remind.ExerciseNudges.enabled(it) }, { c, on -> uk.matty77o.leanline.remind.ExerciseNudges.setEnabled(c, on) }),
    BgFeature("Ask ${uk.matty77o.leanline.lemy.LemyName.value} notification", "A pinned notification to ask questions quickly", Cost.LOW,
        { uk.matty77o.leanline.lemy.AskLemy.enabled(it) }, { c, on -> uk.matty77o.leanline.lemy.AskLemy.setEnabled(c, on) }),
    BgFeature("Live app icon", "The ring on Lemy's icon fills up as you eat", Cost.LOW,
        { uk.matty77o.leanline.LiveIcon.enabled(it) }, { c, on -> uk.matty77o.leanline.LiveIcon.setEnabled(c, on) }),
)

/** Battery and background: what Lemy does when it's closed, with switches. */
@Composable
fun BatteryScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val FEATURES = remember { features() }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    val states = remember(tick) { FEATURES.map { f -> runCatching { f.isOn(ctx) }.getOrDefault(false) } }
    SubPage("Battery and background", { nav.pop() }, "What Lemy does while it's closed") {
        item(key = "summary") {
            val on = states.count { it }; val high = FEATURES.indices.count { states[it] && FEATURES[it].cost == Cost.HIGH }
            val unrestricted = remember(tick) { ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) }
            AppCard(padding = 16.dp) {
                Text("$on of ${FEATURES.size} running", style = MaterialTheme.typography.titleLarge)
                Text(if (high > 0) "GPS walk tracking uses the most battery. Everything else is light." else "Nothing heavy is running. Lemy should barely touch your battery.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(top = 4.dp))
                Text(if (unrestricted) "Battery optimisation is off for Lemy, so reminders arrive on time." else
                    "Android may delay reminders to save battery. If alarms arrive late, set Lemy's battery use to Unrestricted.",
                    style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
                if (!unrestricted) uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }, modifier = Modifier.padding(top = 8.dp)) { Text("Open Lemy's battery settings") }
            }
        }
        item(key = "list") {
            GroupCard {
                FEATURES.forEachIndexed { i, f ->
                    val on = states[i]
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
                        .semantics(mergeDescendants = true) { contentDescription = "${f.name}, ${if (on) "on" else "off"}, ${f.cost.label}" },
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.name, style = MaterialTheme.typography.titleMedium)
                            Text(f.what, style = MaterialTheme.typography.bodySmall, color = Muted)
                            if (on) f.note()?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = OneUi.Pink, modifier = Modifier.padding(top = 2.dp)) }
                            Text(f.cost.label, style = MaterialTheme.typography.labelMedium,
                                color = when (f.cost) { Cost.HIGH -> OneUi.Orange; Cost.MEDIUM -> OneUi.Amber; Cost.LOW -> OneUi.Green }, modifier = Modifier.padding(top = 2.dp))
                        }
                        when {
                            f.settings != null -> uk.matty77o.leanline.ui.OutlinePillButton(onClick = { f.settings.invoke(ctx) }) { Text(if (on) "On" else "Off") }
                            f.set != null -> Switch(on, enabled = on || f.canTurnOn, onCheckedChange = {
                                f.set.invoke(ctx, it); tick++
                                if (it) vm.message.value = "${f.name} is on."
                            })
                        }
                    }
                    if (i < FEATURES.lastIndex) uk.matty77o.leanline.ui.RowDivider(20.dp)
                }
            }
        }
        item(key = "note") {
            uk.matty77o.leanline.ui.MoreText("Automatic walk tracking uses the home you saved in Move → Walk; if that's missing, switching it on takes you there. ${uk.matty77o.leanline.lemy.LemyName.value} in other apps and CamAPS glucose are switched in Android's own settings.", modifier = Modifier.padding(horizontal = 26.dp, vertical = 8.dp))
        }
    }
}
