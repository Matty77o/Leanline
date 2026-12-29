package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.engine.LemyTips
import uk.matty77o.leanline.remind.LemyTipsReminder
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.ButtonText
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.PillRow

/** Today: a tip that fits the time of day and your focus, with a button for another. */
@Composable
fun LemyTipCard() {
    val ctx = LocalContext.current
    var insulin by remember { mutableStateOf(false) }
    var glucose by remember { mutableStateOf(false) }
    var bump by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { LeanDb.get(ctx).dao().profileNow()?.let { insulin = it.insulin(); glucose = it.glucoseRelevant() } }
    val slot = LemyTips.slotAt(Dates.nowMinute(), LemyTipsReminder.bedNight(ctx))
    val exercisePaused = uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)
    val tip = remember(slot, insulin, bump, exercisePaused) {
        // Same tip all through a time slot unless you ask for another; skips the ones you've just seen in notifications.
        LemyTips.pick(slot, LemyTipsReminder.focus(ctx), insulin, recent = LemyTipsReminder.recent(ctx).takeLast(20), seed = Dates.today() * 7 + slot.ordinal * 13 + bump, glucose = glucose, noCalories = exercisePaused,
            excludedTopics = if (exercisePaused) setOf(LemyTips.Topic.MOVE) else emptySet())
    } ?: return
    AppCard {
        CardTitle("${uk.matty77o.leanline.lemy.LemyName.value} tip", slot.label)
        Text(tip.text, style = MaterialTheme.typography.bodyLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { LemyTipsReminder.remember(ctx, tip.id); bump++ }) { ButtonText("Another tip") }
        }
    }
}

/** Today: the tip as a slim banner at the top. Tap for another; × hides it until the next part of the day. */
@Composable
fun LemyTipBanner() {
    val ctx = LocalContext.current
    var insulin by remember { mutableStateOf(false) }
    var glucose by remember { mutableStateOf(false) }
    var bump by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { LeanDb.get(ctx).dao().profileNow()?.let { insulin = it.insulin(); glucose = it.glucoseRelevant() } }
    val slot = LemyTips.slotAt(Dates.nowMinute(), LemyTipsReminder.bedNight(ctx))
    val slotKey = "${Dates.today()}-${slot.name}"
    val prefs = remember { ctx.getSharedPreferences("lemy_tips", android.content.Context.MODE_PRIVATE) }
    var hidden by remember(slotKey) { mutableStateOf(prefs.getString("banner_hidden", null) == slotKey) }
    if (hidden) return
    val exercisePaused = uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)
    // From your own data where Lemy has something to say; otherwise a general tip. Tapping alternates.
    var dataTip by remember { mutableStateOf<uk.matty77o.leanline.engine.DataTips.Tip?>(null) }
    LaunchedEffect(slot, bump, exercisePaused) { dataTip = if (exercisePaused) null else uk.matty77o.leanline.insights.LemyInsights.tipFor(ctx, slot, Dates.today() * 7 + slot.ordinal * 13 + bump / 2) }
    val libTip = remember(slot, insulin, bump, exercisePaused) {
        LemyTips.pick(slot, LemyTipsReminder.focus(ctx), insulin, recent = LemyTipsReminder.recent(ctx).takeLast(20), seed = Dates.today() * 7 + slot.ordinal * 13 + bump, glucose = glucose, noCalories = exercisePaused,
            excludedTopics = if (exercisePaused) setOf(LemyTips.Topic.MOVE) else emptySet())
    }
    val fromData = dataTip != null && bump % 2 == 0
    val tip = (if (fromData) dataTip?.let { TipShown(-1, it.text, it.id) } else null) ?: libTip?.let { TipShown(it.id, it.text, null) } ?: return
    val orange = androidx.compose.ui.graphics.Color(0xFFCD781E)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
            .background(orange.copy(alpha = 0.14f))
            .clickable { if (tip.dataId != null) uk.matty77o.leanline.insights.LemyInsights.rememberTip(ctx, tip.dataId) else LemyTipsReminder.remember(ctx, tip.id); bump++ }
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        uk.matty77o.leanline.ui.LemyIcon(36.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(if (tip.dataId != null) "LEMY TIP · FROM YOUR DATA" else "LEMY TIP", style = MaterialTheme.typography.labelSmall, color = orange, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text(tip.text, style = MaterialTheme.typography.bodyMedium)
        }
        androidx.compose.material3.IconButton(onClick = { prefs.edit().putString("banner_hidden", slotKey).apply(); hidden = true }) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Close, "Hide tip", tint = Muted)
        }
    }
}

/** Reminders: how many Lemy Tips a day. */
@Composable
fun LemyTipsSettingsCard() {
    val ctx = LocalContext.current
    var n by remember { mutableIntStateOf(LemyTipsReminder.perDay(ctx)) }
    AppCard {
        CardTitle("${uk.matty77o.leanline.lemy.LemyName.value} Tips")
        Text("${LemyTips.count()} healthy-habit tips, picked for the time of day and your focus: morning, before lunch, afternoon and an hour before bed.", color = Muted)
        Column(Modifier.padding(top = 6.dp)) {
            Text("Notifications a day", style = MaterialTheme.typography.labelLarge)
            PillRow(listOf("Off", "1", "2", "3", "4"), n) { n = it; LemyTipsReminder.setPerDay(ctx, it) }
        }
        val times = LemyTipsReminder.times(ctx)
        if (times.isNotEmpty()) Text("At " + times.joinToString(", ") { Dates.time(it) }, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

/** Reminders: Lemy's mood check-ins at 10:00, 15:00 and 22:00. */
@Composable
fun MoodSettingsCard() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(uk.matty77o.leanline.mood.MoodCheck.enabled(ctx)) }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardTitle("😊 Mood check-ins")
                Text("${uk.matty77o.leanline.lemy.LemyName.value} asks how you feel at 10am, 3pm and 10pm and suggests a bit of movement. Say you'll do it and ${uk.matty77o.leanline.lemy.LemyP.they} ${uk.matty77o.leanline.lemy.LemyP.v("check", "checks")}: steps for indoor moves, GPS for anything outside.", color = Muted)
            }
            androidx.compose.material3.Switch(on, { on = it; uk.matty77o.leanline.mood.MoodCheck.setEnabled(ctx, it) })
        }
        // Anything stopping the check-ins from arriving on time?
        var tick by remember { mutableIntStateOf(0) }
        val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(owner) {
            val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { tick++; uk.matty77o.leanline.mood.MoodCheck.schedule(ctx) } }
            owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
        }
        val notifOk = remember(tick) { androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
        val exactOk = remember(tick) { uk.matty77o.leanline.move.MoveReminder.canExact(ctx) }
        if (on && !notifOk) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text("⚠️ Notifications are off for Lemy, so check-ins can't reach you.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }) { ButtonText("Turn on") }
        }
        if (on && !exactOk) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text("⏰ Allow alarms so check-ins arrive exactly on time.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:" + ctx.packageName))) } }) { ButtonText("Allow") }
        }
        Row {
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { ctx.startActivity(android.content.Intent(ctx, uk.matty77o.leanline.mood.MoodActivity::class.java)) }) { ButtonText("Check in now") }
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { uk.matty77o.leanline.mood.MoodCheck.ask(ctx) }) { ButtonText("Send a test notification") }
        }
        Text("Next: " + uk.matty77o.leanline.engine.MoodCoach.Slot.entries.map { it.minute }.let { ms ->
            val now = uk.matty77o.leanline.data.Dates.nowMinute(); val n = ms.firstOrNull { it > now } ?: ms.first()
            "%02d:%02d".format(n / 60, n % 60) + if (n <= now) " tomorrow" else " today" }, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

private data class TipShown(val id: Int, val text: String, val dataId: String?)


/** "Only at home" for the exercise lock and the hourly 100-steps alarm, using the home saved on the GPS walk page. */
@Composable
fun HomeOnlyCard(onSetHome: () -> Unit) {
    val ctx = LocalContext.current
    val H = uk.matty77o.leanline.move.HomePlace
    var tick by remember { mutableIntStateOf(0) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    var on by remember(tick) { mutableStateOf(H.enabled(ctx)) }
    val hasHome = remember(tick) { H.isSet(ctx) }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardTitle("🏠 Only at home")
                Text(if (hasHome) "The exercise lock and the hourly move alarm only go off when you're at home (the home you saved for GPS walks)."
                    else "Save your home on the GPS walk page first, then the exercise lock and the hourly move alarm can stay quiet when you're out.",
                    color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            androidx.compose.material3.Switch(on, { v -> H.setEnabled(ctx, v); on = H.enabled(ctx) }, enabled = hasHome)
        }
        if (!hasHome) uk.matty77o.leanline.ui.SoftPillButton(onClick = onSetHome) { ButtonText("Set home on the GPS walk page") }
        else if (on && !H.hasBackground(ctx)) {
            Text("To know you're out while Lemy is closed, location needs \"Allow all the time\". Without it, ${uk.matty77o.leanline.lemy.LemyName.value} assumes you're at home.",
                style = MaterialTheme.typography.bodySmall, color = uk.matty77o.leanline.ui.OneUi.Orange)
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }) {
                ButtonText("Open settings: Permissions → Location") }
        }
    }
}
