package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.MoveTailor
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Muted

private val BreakBlue = androidx.compose.ui.graphics.Color(0xFF5B8DEF)

fun breakEndText(endMs: Long): String =
    java.time.Instant.ofEpochMilli(endMs).atZone(Dates.zone).format(java.time.format.DateTimeFormatter.ofPattern("EEE HH:mm", java.util.Locale.UK))

/** Shown while a break is on: what's off, when it ends, and a way to end it early. */
@Composable
fun BreakCard(endMs: Long, onEnd: () -> Unit) {
    val left = ((endMs - System.currentTimeMillis()) / 3_600_000L).coerceAtLeast(0)
    AppCard(padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(BreakBlue.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Text("🛋️", fontSize = 22.sp) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("On a break", style = MaterialTheme.typography.titleLarge)
                Text("Back to normal " + breakEndText(endMs), style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            Text("${left}h", style = MaterialTheme.typography.labelLarge, color = BreakBlue,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(BreakBlue.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 6.dp))
        }
        Spacer(Modifier.height(14.dp))
        listOf("🚫" to "No exercise, exercise lock or hourly move alarm", "🍽️" to "No calorie logging needed. Today won't count against you",
            "💧" to "Drinks still count if you want to log them").forEach { (e, t) ->
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(e, fontSize = 16.sp); Spacer(Modifier.width(10.dp)); Text(t, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(10.dp))
        uk.matty77o.leanline.ui.OutlinePillButton(onClick = onEnd, modifier = Modifier.fillMaxWidth()) { Text("End break early") }
    }
}

/** The "I want a break" button, with a quick check first. */
@Composable
fun TakeBreakButton(modifier: Modifier = Modifier, breaksLeft: Int = 1, onConfirm: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    uk.matty77o.leanline.ui.TonalPillButton(onClick = { ask = true },
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = BreakBlue.copy(alpha = 0.14f), contentColor = BreakBlue),
        modifier = modifier.fillMaxWidth().height(52.dp)) {
        Text("I want a break" + if (breaksLeft > 0) " ($breaksLeft left)" else "", style = MaterialTheme.typography.titleMedium) }
    if (ask && breaksLeft < 1) uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { ask = false },
        title = { Text("No breaks left") },
        text = { Text("Breaks are earned now. Get the Day off reward: " + uk.matty77o.leanline.engine.Rewards.Kind.DAY_OFF.how + ".") },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { ask = false }) { Text("OK") } })
    else if (ask) uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { ask = false },
        title = { Text("Take a 24-hour break?") },
        text = { Text("For the next 24 hours: no exercise, no exercise lock, no hourly move alarm and no calorie logging. " +
            "Today won't break your streak or count towards your weekly balance. You can end it early, but the break is used up either way. Breaks left: $breaksLeft.") },
        confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { ask = false; onConfirm() }) { Text("Start break") } },
        dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { ask = false }) { Text("Not now") } })
}

/** "Tailored to today": what's been logged and what it changed. */
@Composable
fun TailorCard(p: MoveTailor.Plan) {
    if (!p.tailored) return
    val tint = when (p.level) { MoveTailor.Level.GENTLE, MoveTailor.Level.NO_JUMPING -> BreakBlue; MoveTailor.Level.MORE -> OneUi.Orange; else -> OneUi.Green }
    AppCard(padding = 18.dp) {
        Text("Tailored to today", style = MaterialTheme.typography.labelLarge, color = tint)
        Text(MoveTailor.headline(p), style = MaterialTheme.typography.titleMedium)
        Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            p.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = Muted) }
        }
        Text("From your food, drinks, water and toilet log. The hourly alarm and the lock follow this too.",
            style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
    }
}

/** Feast days: calories are blocked off today, or one's coming up tomorrow. */
@Composable
fun FeastCard(today: Long) {
    val now = uk.matty77o.leanline.engine.FeastDays.on(today)
    val soon = if (now == null) uk.matty77o.leanline.engine.FeastDays.on(today + 1) else null
    val f = now ?: soon ?: return
    val gold = androidx.compose.ui.graphics.Color(0xFFE0A12E)
    val nav = uk.matty77o.leanline.ui.LocalNav.current
    AppCard(onClick = { nav.push(uk.matty77o.leanline.ui.Route.FeastDays) }, padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(gold.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Text(f.emoji, fontSize = 24.sp) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(if (now != null) f.name else "${f.name} tomorrow", style = MaterialTheme.typography.titleMedium)
                Text(if (now != null) "Unlimited today: no calories and no need to log. No forfeits either. Enjoy it."
                     else "Unlimited tomorrow: eat and enjoy, no need to log. Once the holidays are over, food goes down and moving goes up for a little while to burn it off.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
    }
}

/** Tick the holidays you celebrate. On by default: the ones for your phone's region. */
@Composable
fun FeastDaysScreen(vm: uk.matty77o.leanline.ui.AppViewModel) {
    val nav = uk.matty77o.leanline.ui.LocalNav.current
    val version by vm.feastVersion.collectAsState()
    val region = uk.matty77o.leanline.data.FeastPrefs.region()
    val regionName = java.util.Locale("", region).getDisplayCountry(java.util.Locale.UK).ifBlank { region }
    val today = Dates.today()
    uk.matty77o.leanline.ui.SubPage("Feast days", { nav.pop() }, "Calories off on the days you celebrate") {
        item(key = "about") {
            Text("On these days it's unlimited: no calories, no need to log, ${uk.matty77o.leanline.lemy.LemyName.value} keeps quiet about calories and there are no forfeits. " +
                "Your feast days come from your religion and region ($regionName).",
                style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        }
        item(key = "faith:$version") {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val faith = uk.matty77o.leanline.data.FeastPrefs.faith(ctx)
            AppCard(padding = 18.dp) {
                Text("Your religion or beliefs", style = MaterialTheme.typography.titleMedium)
                Text("Sets your feast days automatically. It stays on this phone and is used for nothing else.",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 10.dp)) {
                    uk.matty77o.leanline.engine.FeastDays.Faith.entries.forEach { f ->
                        uk.matty77o.leanline.ui.Pill(f.label, faith == f) { vm.setFaith(f) }
                    }
                }
            }
        }
        item(key = "recovery:$version") {
            AppCard(padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("🔥 Burn it off afterwards", style = MaterialTheme.typography.titleMedium)
                        Text("Feast days are unlimited with no need to log, and count as about 1.5× a normal day (or what you logged, if more). " +
                            "Once the holidays are over, there's a gentle taper: a little less food and a little more moving, easing off day by day (two weeks at most). " +
                            "Smaller food changes if you use insulin; never with a history of eating disorders.",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    androidx.compose.material3.Switch(checked = uk.matty77o.leanline.engine.FeastDays.recoveryOn, onCheckedChange = { vm.setFeastRecovery(it) })
                }
            }
        }
        item(key = "list:$version") {
            val on = uk.matty77o.leanline.engine.FeastDays.enabled()
            val plus by uk.matty77o.leanline.plus.Plus.active.collectAsState()
            if (!plus) uk.matty77o.leanline.ui.screens.PlusLocked(uk.matty77o.leanline.plus.PlusFeature.FEAST_CUSTOM, Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
            AppCard(padding = 8.dp) {
                // In date order, soonest first; any with no date known go at the end
                uk.matty77o.leanline.engine.FeastDays.CATALOGUE.map { h ->
                    h to (0..2).flatMap { h.dates(java.time.LocalDate.ofEpochDay(today).year + it) }.map { it.toEpochDay() }.filter { it >= today }.minOrNull()
                }.sortedBy { it.second ?: Long.MAX_VALUE }.forEach { (h, next) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(h.emoji, fontSize = 22.sp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(h.name, style = MaterialTheme.typography.titleMedium)
                            Text(listOfNotNull(next?.let { "Next: " + Dates.friendly(it) }, h.note.ifBlank { null }).joinToString(" · ")
                                .ifBlank { "Not available on this phone" }, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        androidx.compose.material3.Switch(checked = h.id in on, enabled = plus, onCheckedChange = { vm.setFeast(h.id, it) })
                    }
                }
            }
        }
        item(key = "reset") {
            if (uk.matty77o.leanline.plus.Plus.active.collectAsState().value)
                uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.resetFeasts() }, modifier = Modifier.fillMaxWidth()) { Text("Back to the preset for your religion and region") }
        }
    }
}

/** After the holidays: food at the safe minimum and more moving, until it's burned off. */
@Composable
fun FeastRecoveryCard(r: uk.matty77o.leanline.engine.FeastDays.Recovery, targetKcal: Double) {
    val orange = OneUi.Orange
    AppCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(orange.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Text("🔥", fontSize = 24.sp) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Burning off the holidays", style = MaterialTheme.typography.titleMedium)
                Text("Day ${r.dayNo} of ${r.days} · after ${r.feastNames.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        androidx.compose.material3.LinearProgressIndicator(progress = { r.dayNo.toFloat() / r.days }, color = orange, trackColor = orange.copy(alpha = 0.15f),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(8.dp).clip(RoundedCornerShape(50)))
        Text("🍽️ Food is down by just ${r.cutKcal.toInt()} kcal today (target ${targetKcal.toInt()} kcal), easing off a little more each day. Never below the safe minimum.",
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
        Text("🏃 A bit more moving: about ${r.extraBurnKcal.toInt()} kcal extra today, also easing off. No need to undo every mince pie: this is a gentle way back.",
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        Text("Feeling unwell, dizzy or very hungry? Eat something and take it easy. You can turn this off in Me → Feast days.",
            style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
    }
}

/** What Lemy says on a feast day. */
fun feastGreeting(f: uk.matty77o.leanline.engine.FeastDays.Feast): String = when (f.id) {
    "christmas", "christmas_eve" -> "Merry Christmas!"
    "boxing" -> "Happy Boxing Day!"
    "hogmanay" -> "Happy Hogmanay!"
    "new_year" -> "Happy New Year!"
    "eid_fitr", "eid_adha" -> "Eid Mubarak!"
    "burns" -> "Happy Burns Night!"
    "easter" -> "Happy Easter!"
    "thanksgiving", "thanksgiving_ca" -> "Happy Thanksgiving!"
    "lunar_new_year" -> "Happy Lunar New Year!"
    "st_andrews" -> "Happy St Andrew's Day!"
    "st_patricks" -> "Happy St Patrick's Day!"
    else -> "Happy ${f.name}!"
}

/**
 * Feast days lock the whole app out: a festive cover instead of the app. Everything that asks something of you is
 * off for the day. Glucose alerts carry on, and "Open Lemy anyway" is always there.
 */
@Composable
fun FeastLockout(f: uk.matty77o.leanline.engine.FeastDays.Feast, backMs: Long = uk.matty77o.leanline.data.SeizureSafetyPrefs.feastEndMs(), onOpen: () -> Unit) {
    // When Lemy's back: the morning after the last feast day in a row ("Sunday 27 December").
    val back = backMs.takeIf { it > 0L }?.let { java.time.Instant.ofEpochMilli(it).atZone(Dates.zone)
        .format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", java.util.Locale.UK)) }
    uk.matty77o.leanline.ui.ImmersiveBackdrop(uk.matty77o.leanline.ui.Immersive.Mood.WIN) {
        Column(Modifier.matchParentSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(90.dp))
            Text(f.emoji, fontSize = 84.sp)
            Text(feastGreeting(f), color = uk.matty77o.leanline.ui.Immersive.Text, style = MaterialTheme.typography.displaySmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
            Text("${uk.matty77o.leanline.lemy.LemyName.value}'s having the day off too.", color = uk.matty77o.leanline.ui.Immersive.Sub, style = MaterialTheme.typography.titleMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(28.dp))
            uk.matty77o.leanline.ui.GlassPanel {
                listOf("🍽️" to "No calories, targets or logging", "🚫" to "No exercise, exercise lock or hourly move alarm",
                    "🔕" to "No reminders, nudges or forfeits", "LEMY" to "${uk.matty77o.leanline.lemy.LemyName.value}'s off duty in other apps",
                    "🩸" to "Glucose alerts still work").forEach { (e, t) ->
                    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (e == "LEMY") uk.matty77o.leanline.ui.LemyIcon(24.dp, mood = uk.matty77o.leanline.lemy.Mood.SLEEPY) else Text(e, fontSize = 18.sp)
                        Spacer(Modifier.width(12.dp))
                        Text(t, color = uk.matty77o.leanline.ui.Immersive.Text, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(if (back != null) "Enjoy it! ${uk.matty77o.leanline.lemy.LemyName.value}'s back on $back to help with your mission." else "Enjoy it! ${uk.matty77o.leanline.lemy.LemyName.value}'s back once the holidays are over to help with your mission.", color = uk.matty77o.leanline.ui.Immersive.Faint,
                style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            uk.matty77o.leanline.ui.SoftPillButton(onClick = onOpen, modifier = Modifier.padding(top = 12.dp)) {
                Text("Open Lemy anyway", color = uk.matty77o.leanline.ui.Immersive.Sub) }
        }
    }
}
