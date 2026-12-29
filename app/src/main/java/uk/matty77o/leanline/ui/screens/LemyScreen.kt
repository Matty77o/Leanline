package uk.matty77o.leanline.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import uk.matty77o.leanline.lemy.LemyBrain
import uk.matty77o.leanline.lemy.LemyPrefs
import uk.matty77o.leanline.lemy.LemyStage
import uk.matty77o.leanline.lemy.Line
import uk.matty77o.leanline.lemy.Mood
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.SubPage

/** Lemy in the app: crawls out of his cave when the page opens. Shared by the setup and Ask Lemy pages. */
@Composable
fun LemyCave(onReady: (LemyStage) -> Unit, modifier: Modifier = Modifier, firstLine: Line? = null) {
    Box(modifier.fillMaxWidth().wrapContentHeight(), contentAlignment = Alignment.BottomEnd) {
        AndroidView(factory = { ctx ->
            LemyStage(ctx).also { stage ->
                onReady(stage)
                stage.postDelayed({ stage.lemy.emerge() }, 350)
                if (firstLine != null) stage.postDelayed({ stage.say(firstLine) }, 1500)
            }
        })
    }
}

@Composable
fun LemyScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    var stage by remember { mutableStateOf<LemyStage?>(null) }
    var serviceOn by remember { mutableStateOf(LemyPrefs.serviceOn(ctx)) }
    var enabled by remember { mutableStateOf(LemyPrefs.enabled(ctx)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) serviceOn = LemyPrefs.serviceOn(ctx) }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }

    val cornerStats by androidx.compose.runtime.produceState<uk.matty77o.leanline.lemy.LemyStats?>(null) { value = vm.lemyStats() }
    SubPage("${uk.matty77o.leanline.lemy.LemyName.value}", { nav.pop() }, "Your cheeky leopard cub in supermarket and takeaway apps") {
        item(key = "design") {
            AppCard(onClick = { nav.push(uk.matty77o.leanline.ui.Route.LemyDesigner) }, padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    uk.matty77o.leanline.ui.LemyIcon(56.dp, mood = Mood.CHEEKY)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Design your ${uk.matty77o.leanline.lemy.LemyName.value}", style = MaterialTheme.typography.titleMedium)
                        Text("Fur, eyes and loads of outfits to unlock", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Text("›", style = MaterialTheme.typography.titleLarge, color = Muted)
                }
                if (uk.matty77o.leanline.plus.Plus.active.collectAsState().value) uk.matty77o.leanline.ui.screens.ShowOffButtons(vm)
            }
        }
        // Lemy's corner: level, photo booth and scrapbook, all earned with healthy habits
        item(key = "friend") { LemyFriendCard(cornerStats) }
        item(key = "booth") {
            if (uk.matty77o.leanline.plus.Plus.active.collectAsState().value) LemyPhotoBoothCard(vm, cornerStats)
            else PlusLocked(uk.matty77o.leanline.plus.PlusFeature.LEMY_EXTRAS, Modifier.padding(horizontal = 14.dp)) }
        item(key = "homelemy") {
            if (uk.matty77o.leanline.plus.Plus.active.collectAsState().value) HomeLemyCard(vm)
            else PlusLocked(uk.matty77o.leanline.plus.PlusFeature.HOME_LEMY, Modifier.padding(horizontal = 14.dp)) }
        item(key = "scrapbook") { LemyScrapbookCard(cornerStats) }
        item {
            AppCard(padding = 14.dp) {
                LemyCave({ stage = it }, Modifier.height(260.dp),
                    Line("Alright! I'm ${uk.matty77o.leanline.lemy.LemyName.value}. I live in this cave and pop out when you open a food app. Tap me there and I'll find the lighter options.", Mood.HAPPY))
                Text("Try ${uk.matty77o.leanline.lemy.LemyP.their} moods", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
                val moods = listOf(
                    "Happy" to Line("Look at that, right on target today. Chuffed for you.", Mood.HAPPY),
                    "Cheeky" to Line("A large chips AND a side of chips? Bold move. Respect. Still no.", Mood.CHEEKY),
                    "Proud" to Line("Trend's down again this week. Proper job, mate.", Mood.PROUD),
                    "Shocked" to Line("1,650 kcal for one burger?! That's your whole day, that is.", Mood.SURPRISED),
                    "Worried" to Line("Only 180 kcal left. Snack-sized, not feast-sized.", Mood.WORRIED),
                    "Sad" to Line("We're a bit over today. Not cross. Just... sad in my cave.", Mood.SAD),
                    "Sleepy" to Line("Pop into the app so I know what you've eaten. Zzz.", Mood.SLEEPY)
                )
                // Even chips that wrap onto a second line, rather than squashed text in fixed rows.
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 10.dp)) {
                    moods.forEach { (label, line) -> uk.matty77o.leanline.ui.Pill(label, false, Modifier.padding(horizontal = 4.dp)) { stage?.say(line) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                        stage?.let { s -> s.quiet(); s.lemy.onHidden = { s.postDelayed({ s.lemy.emerge() }, 500) }; s.lemy.retreat() }
                    }, modifier = Modifier.weight(1f)) { uk.matty77o.leanline.ui.ButtonText("Back in cave") }
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = { stage?.say(LemyBrain.greeting("Uber Eats", LemyPrefs.snapshot(ctx))) },
                        modifier = Modifier.weight(1f)) { uk.matty77o.leanline.ui.ButtonText("Today's chat") }
                }
            }
        }
        item {
            AppCard {
                CardTitle("Set up ${uk.matty77o.leanline.lemy.LemyName.value}")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (serviceOn) "${uk.matty77o.leanline.lemy.LemyName.value} is switched on" else "${uk.matty77o.leanline.lemy.LemyName.value} isn't switched on yet", style = MaterialTheme.typography.titleMedium,
                            color = if (serviceOn) OneUi.Green else OneUi.Orange)
                        if (serviceOn) LemyPrefs.offTodayReason()?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = OneUi.Pink) }
                        Text("Android calls this an accessibility service. It's how ${uk.matty77o.leanline.lemy.LemyName.value} reads menus on screen.", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
                if (!serviceOn) {
                    Text("1. Because Lemy isn't from the Play Store, Android blocks this at first. Tap below, then the ⋮ menu (top right) → Allow restricted settings.",
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Open Lemy's app info") }
                    Text("2. Then open Accessibility → Installed apps → Lemy on-screen helper and switch it on.",
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
                    uk.matty77o.leanline.ui.PillButton(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Open accessibility settings") }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Show ${uk.matty77o.leanline.lemy.LemyName.value} in food apps", style = MaterialTheme.typography.titleMedium)
                            Text("Turn off to hide ${uk.matty77o.leanline.lemy.LemyP.them} without changing Android settings.", style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Switch(enabled, { enabled = it; LemyPrefs.setEnabled(ctx, it) })
                    }
                }
            }
        }
        item { LockCard(serviceOn) }
        item {
            AppCard {
                CardTitle("What ${uk.matty77o.leanline.lemy.LemyName.value} does")
                Text("• Crawls out of ${uk.matty77o.leanline.lemy.LemyP.their} cave when you open a supermarket app (Sainsbury's, Tesco, Asda, Morrisons, Waitrose, Ocado, M&S, Iceland, Co-op, Aldi or Lidl), Uber Eats, Deliveroo or Just Eat, and tells you what you've got left today.\n" +
                    "• On takeaway menus that show calories, ${uk.matty77o.leanline.lemy.LemyP.they} ${uk.matty77o.leanline.lemy.LemyP.v("point", "points")} out the lightest mains and ${uk.matty77o.leanline.lemy.LemyP.v("warn", "warns")} you about the monsters.\n" +
                    "• On a supermarket product, tap ${uk.matty77o.leanline.lemy.LemyP.them} and ${uk.matty77o.leanline.lemy.LemyP.they} ${uk.matty77o.leanline.lemy.LemyP.v("look", "looks")} for lighter swaps on Open Food Facts.\n" +
                    "• Tap ${uk.matty77o.leanline.lemy.LemyP.them} to talk, drag ${uk.matty77o.leanline.lemy.LemyP.them} up or down, long-press to send ${uk.matty77o.leanline.lemy.LemyP.them} back in ${uk.matty77o.leanline.lemy.LemyP.their} cave until next time.",
                    style = MaterialTheme.typography.bodyMedium)
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                    val seen = uk.matty77o.leanline.lemy.LemyService.lastSeen
                    val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("What ${uk.matty77o.leanline.lemy.LemyName.value} read", seen.ifBlank { "(${uk.matty77o.leanline.lemy.LemyName.value} hasn't read anything since ${uk.matty77o.leanline.lemy.LemyP.they} ${uk.matty77o.leanline.lemy.LemyP.v("were", "was")} last started)" }))
                    vm.message.value = if (seen.isBlank()) "${uk.matty77o.leanline.lemy.LemyName.value} hasn't read a screen yet" else "Copied what ${uk.matty77o.leanline.lemy.LemyName.value} last read"
                }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Copy what ${uk.matty77o.leanline.lemy.LemyName.value} last read") }
                Note("If ${uk.matty77o.leanline.lemy.LemyName.value} gets a menu wrong, tap that button straight after and paste it to whoever is fixing ${uk.matty77o.leanline.lemy.LemyP.them}. It's only kept in memory, never saved.")
                Note("Privacy: ${uk.matty77o.leanline.lemy.LemyName.value} only reads the screen in those shop and takeaway apps, never password fields, and nothing ${uk.matty77o.leanline.lemy.LemyP.they} ${uk.matty77o.leanline.lemy.LemyP.v("read", "reads")} is saved or sent anywhere. The only thing that leaves your phone is a product name when you ask ${uk.matty77o.leanline.lemy.LemyP.them} to look up a supermarket swap. ${uk.matty77o.leanline.lemy.LemyP.They} never makes calories up, and ${uk.matty77o.leanline.lemy.LemyP.they} never gives insulin or medication advice.")
            }
        }
    }
}

/** Lemy's exercise lock settings. */
@Composable
internal fun LockCard(serviceOn: Boolean) {
    val ctx = LocalContext.current
    val L = uk.matty77o.leanline.lock.LockPrefs
    var enabled by remember { mutableStateOf(L.enabled(ctx)) }
    var perDay by remember { mutableStateOf(L.perDay(ctx)) }
    var hasCode by remember { mutableStateOf(L.hasCode(ctx)) }
    var c1 by remember { mutableStateOf("") }
    var c2 by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var next by remember { mutableStateOf(L.nextAt(ctx)) }
    AppCard {
        CardTitle("${uk.matty77o.leanline.lemy.LemyName.value}'s exercise lock")
        Text("A few times a day, between 9am and 9pm, ${uk.matty77o.leanline.lemy.LemyName.value} pinches your phone. To get it back, do enough jumping jacks, high knees, squats or burpees to burn at least 10 kcal (about a minute of hard work). ${uk.matty77o.leanline.lemy.LemyP.They} ${uk.matty77o.leanline.lemy.LemyP.v("count", "counts")} them with the front camera; nothing is recorded or saved.",
            style = MaterialTheme.typography.bodyMedium)
        if (!hasCode) {
            Text("First, set your emergency code. It unlocks the phone straight away if you need it. It's kept scrambled on this phone only.",
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
            androidx.compose.material3.TextField(c1, { c1 = it.filter(Char::isDigit) }, label = { Text("Emergency code (6+ digits)") }, singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            androidx.compose.material3.TextField(c2, { c2 = it.filter(Char::isDigit) }, label = { Text("Type it again") }, singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            uk.matty77o.leanline.ui.PillButton(onClick = {
                msg = when {
                    c1.length < 6 -> "Use at least 6 digits."
                    c1 != c2 -> "Those don't match."
                    else -> { L.setCode(ctx, c1); hasCode = true; c1 = ""; c2 = ""; "Emergency code saved." }
                }
            }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Save emergency code") }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Exercise lock", style = MaterialTheme.typography.titleMedium)
                    val guarded = uk.matty77o.leanline.engine.Safeguards.on(ctx)
                    Text(if (guarded) "🔒 " + uk.matty77o.leanline.engine.Safeguards.reason(ctx) else if (!serviceOn) "Switch ${uk.matty77o.leanline.lemy.LemyName.value} on above first: ${uk.matty77o.leanline.lemy.LemyP.theyre} the one who does the locking."
                        else if (enabled && next > 0) "Next one: around ${java.time.Instant.ofEpochMilli(next).atZone(java.time.ZoneId.systemDefault()).let { z -> String.format(java.util.Locale.UK, "%s %02d:%02d", if (z.toLocalDate() == java.time.LocalDate.now()) "today" else "tomorrow", z.hour, z.minute) }}"
                        else "Off", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Switch(enabled, { on -> L.setEnabled(ctx, on); enabled = L.enabled(ctx); next = L.nextAt(ctx) }, enabled = serviceOn && !uk.matty77o.leanline.engine.Safeguards.on(ctx))
            }
            if (uk.matty77o.leanline.media.WorkoutMusic.installed(ctx)) {
                var music by remember { mutableStateOf(uk.matty77o.leanline.media.WorkoutMusic.enabled(ctx)) }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Play Spotify during exercises", style = MaterialTheme.typography.titleMedium)
                        Text("Carries on from your last song and queue, then pauses when you're done", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Switch(music, { music = it; uk.matty77o.leanline.media.WorkoutMusic.setEnabled(ctx, it) })
                }
            }
            Text("How many times a day?", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            PillRow(listOf("1", "2", "3", "4"), perDay - 1) { i -> perDay = i + 1; L.setPerDay(ctx, perDay); next = L.nextAt(ctx) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                    L.lockNow(ctx)
                    ctx.startActivity(Intent(ctx, uk.matty77o.leanline.lock.LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }, modifier = Modifier.weight(1f)) { Text("Try it now") }
                uk.matty77o.leanline.ui.OutlinePillButton(onClick = {
                    L.setEnabled(ctx, false); enabled = false
                    ctx.getSharedPreferences("lemy_lock", 0).edit().remove("code_hash").remove("code_salt").apply(); hasCode = false
                }, modifier = Modifier.weight(1f)) { Text("Change code") }
            }
        }
        msg?.let { Note(it) }
        Note("Safety: the lock only starts while you are actually using the phone (unlocked and tapping or scrolling), never before 9am or after 9pm, waits at least 2 hours between locks, lets calls through, has an Emergency call 999 button, and skips itself if your CGM shows you low or dropping.")
    }
}
