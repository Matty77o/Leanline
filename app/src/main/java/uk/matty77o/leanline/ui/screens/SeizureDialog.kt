package uk.matty77o.leanline.ui.screens

import android.content.Intent
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.SeizureSafetyPrefs
import uk.matty77o.leanline.engine.SeizureEnergy
import uk.matty77o.leanline.engine.SeizureEvent
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.ButtonText
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.PillRow
import uk.matty77o.leanline.ui.TextFieldRow
import uk.matty77o.leanline.ui.TimeChip

private fun dayAndMinute(ms: Long): Pair<Long, Int> = java.time.Instant.ofEpochMilli(ms).atZone(Dates.zone).let { it.toLocalDate().toEpochDay() to it.hour * 60 + it.minute }
private fun mmol(v: Double) = String.format(java.util.Locale.UK, "%.1f mmol/L", v)

/** One past seizure: tap to see the details, correct it or delete it. */
@Composable
fun SeizureRow(vm: AppViewModel, event: SeizureEvent) {
    var open by remember { mutableStateOf(false) }
    val (day, minute) = dayAndMinute(event.recordedAtMs)
    Column(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 8.dp)) {
        Text("${Dates.friendly(day)} at ${Dates.time(minute)} · ${SeizureEnergy.duration(event.durationSec)}", style = MaterialTheme.typography.bodyMedium)
        Text(if (event.notes.isBlank()) "Tap for details or to correct it" else event.notes, style = MaterialTheme.typography.bodySmall, color = Muted)
        // With diabetes: was glucose low when it started (not just afterwards)?
        val g by androidx.compose.runtime.produceState<uk.matty77o.leanline.engine.SeizureGlucose.Result?>(null, event.recordedAtMs) { value = vm.seizureGlucose(event) }
        g?.let { r ->
            androidx.compose.foundation.layout.Box(Modifier.padding(top = 6.dp)) {
                uk.matty77o.leanline.ui.Tag(r.finding.label, when (r.finding) {
                    uk.matty77o.leanline.engine.SeizureGlucose.Finding.LOW_AT_START -> uk.matty77o.leanline.ui.OneUi.Red
                    uk.matty77o.leanline.engine.SeizureGlucose.Finding.NOT_LOW_AT_START -> uk.matty77o.leanline.ui.OneUi.Blue
                    else -> Muted })
            }
            Text(r.text(), style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
        }
    }
    if (open) SeizureDialog(vm, event) { open = false }
}

/**
 * Log a seizure, or correct one ([old]). Nothing is compulsory, because you may be filling this in while still groggy:
 * Save works straight away and details can be added later. Someone with you can time it live instead.
 */
@Composable
fun SeizureDialog(vm: AppViewModel, old: SeizureEvent?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val weights by vm.weights.collectAsState()
    val profile by vm.profile.collectAsState()
    val start = remember { dayAndMinute(old?.recordedAtMs ?: System.currentTimeMillis()) }
    var day by remember { mutableLongStateOf(start.first) }
    var minute by remember { mutableIntStateOf(start.second) }
    var min by remember { mutableStateOf(old?.durationSec?.let { "${it / 60}" } ?: "") }
    var sec by remember { mutableStateOf(old?.durationSec?.let { "${it % 60}" } ?: "") }
    // 0 yes, 1 no, 2 not sure
    var shaking by remember { mutableIntStateOf(when (old?.convulsive) { true -> 0; false -> 1; null -> 2 }) }
    var notes by remember { mutableStateOf(old?.notes ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    var timer by remember { mutableLongStateOf(if (old == null) SeizureSafetyPrefs.timerStart(ctx) else 0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    if (timer > 0L) LaunchedEffect(timer) { while (true) { now = System.currentTimeMillis(); delay(500) } }

    fun picked(): Long = java.time.LocalDate.ofEpochDay(day).atTime(minute / 60, minute % 60).atZone(Dates.zone).toInstant().toEpochMilli()
    // An untouched time keeps its seconds, so correcting another detail never moves the event.
    val at = if (old != null && day == start.first && minute == start.second) old.recordedAtMs else picked()
    val future = at > System.currentTimeMillis()
    val seconds = SeizureEnergy.seconds(min, sec)
    val convulsive = when (shaking) { 0 -> true; 1 -> false; else -> null }
    val kg = weights.lastOrNull()?.kg ?: profile?.startWeightKg
    var glucose by remember { mutableStateOf<SeizureEnergy.GlucoseAround?>(null) }
    LaunchedEffect(at) { glucose = vm.glucoseAroundSeizure(at) }

    if (confirmDelete && old != null) {
        uk.matty77o.leanline.ui.LemyDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete this entry?") },
            text = { Text("Only do this if it was logged by mistake. It also ends the 48-hour exercise pause this entry started.") },
            confirmButton = { uk.matty77o.leanline.ui.DialogPill(danger = true, onClick = { vm.removeSeizure(old); onClose() }) { Text("Delete") } },
            dismissButton = { uk.matty77o.leanline.ui.DialogPill(danger = false, onClick = { confirmDelete = false }) { Text("Keep it") } })
        return
    }

    SeizureFrame(timing = timer > 0L, urgent = timer > 0L && (now - timer) / 1000 >= SeizureEnergy.EMERGENCY_SEC, onDismissRequest = onClose,
        title = { Text(if (timer > 0L) "Timing a seizure" else if (old == null) "Log a seizure" else "Seizure details") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (timer > 0L) {
                    val s = ((now - timer) / 1000).coerceAtLeast(0).toInt()
                    val urgent = s >= SeizureEnergy.EMERGENCY_SEC
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        uk.matty77o.leanline.ui.Ring((s / SeizureEnergy.EMERGENCY_SEC.toDouble()).coerceIn(0.0, 1.0), 210.dp, 14.dp,
                            if (urgent) uk.matty77o.leanline.ui.Immersive.Danger else uk.matty77o.leanline.ui.Immersive.Accent, track = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.12f)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("%d:%02d".format(s / 60, s % 60), style = MaterialTheme.typography.displayLarge, color = if (urgent) uk.matty77o.leanline.ui.Immersive.Danger else MaterialTheme.colorScheme.onSurface)
                                Text(if (urgent) "call 999 now" else "5 min = emergency", style = MaterialTheme.typography.labelMedium, color = Muted)
                            }
                        }
                    }
                    Text(if (urgent) "It's been 5 minutes. Call 999 now." else "Call 999 if it's their first seizure, it reaches 5 minutes, lasts longer than usual for them, starts again without recovery, they're badly hurt or they're struggling to breathe.",
                        style = MaterialTheme.typography.bodyMedium, color = if (urgent) OneUi.Red else Muted)
                    Text("Cushion their head, move hard things away, and don't hold them down or put anything in their mouth. When the shaking stops, roll them onto their side.", style = MaterialTheme.typography.bodyMedium)
                    uk.matty77o.leanline.ui.PillButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:999")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                        colors = ButtonDefaults.buttonColors(containerColor = OneUi.Red), modifier = Modifier.fillMaxWidth()) { ButtonText("Call 999") }
                } else {
                    if (old == null) {
                        uk.matty77o.leanline.ui.OutlinePillButton(onClick = { timer = System.currentTimeMillis(); now = timer; SeizureSafetyPrefs.setTimerStart(ctx, timer) },
                            modifier = Modifier.fillMaxWidth()) { ButtonText("Happening now? Time it") }
                        PillRow(listOf("Today", "Yesterday"), (Dates.today() - day).toInt()) { day = Dates.today() - it }
                    }
                    TimeChip(minute, "Started") { minute = it }
                    if (future) Text("That time hasn't happened yet.", style = MaterialTheme.typography.bodySmall, color = OneUi.Red)
                    Text("How long did it last? Leave it empty if you don't know.", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Minutes", min, { min = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), decimal = false)
                        NumField("Seconds", sec, { sec = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f), decimal = false)
                    }
                    Text("Was there shaking or jerking?", style = MaterialTheme.typography.bodyMedium)
                    PillRow(listOf("Yes", "No", "Not sure"), shaking) { shaking = it }
                    TextFieldRow("Notes (optional)", notes, { notes = it })

                    val e = SeizureEnergy.estimate(seconds, convulsive, kg)
                    if (e != null) {
                        KeyValue("Calories used", SeizureEnergy.text(e.kcal, "kcal"))
                        KeyValue("Carbs used", SeizureEnergy.text(e.carbsG, "g"))
                        KeyValue("Fat used", SeizureEnergy.text(e.fatG, "g"))
                        uk.matty77o.leanline.ui.MoreText("A rough guess from your weight and the length, using figures for very hard exercise. No one has measured this properly. It isn't added to your diary or calories, and don't use it for insulin.")
                    } else Text(when {
                        convulsive == false -> "Without shaking the muscles use little extra energy, so there's no calorie or carb figure."
                        seconds != null && seconds > SeizureEnergy.MAX_SEC -> "That's too long for a sensible calorie or carb estimate."
                        else -> "Add the length and tap Yes for shaking to see a rough calorie and carb range."
                    }, style = MaterialTheme.typography.bodySmall, color = Muted)

                    glucose?.takeIf { it.before != null || it.lowestBefore != null || it.highestAfter != null }?.let { g ->
                        g.before?.let { KeyValue("Glucose just before", mmol(it), valueColor = if (it < 4) OneUi.Red else androidx.compose.ui.graphics.Color.Unspecified) }
                        g.lowestBefore?.let { KeyValue("Lowest, 2 h before", mmol(it), valueColor = if (it < 4) OneUi.Red else androidx.compose.ui.graphics.Color.Unspecified) }
                        g.highestAfter?.let { KeyValue("Highest, 2 h after", mmol(it)) }
                    }
                    if (profile?.glucoseRelevant() == true) Text("Check your glucose now. If it's under 4, treat the hypo once you're fully awake and can swallow safely.", style = MaterialTheme.typography.bodyMedium)
                    if (seconds != null && seconds >= SeizureEnergy.EMERGENCY_SEC) Text("5 minutes or more is an emergency. If you haven't been seen, call 999 or 111 now.", style = MaterialTheme.typography.bodyMedium, color = OneUi.Red)
                    if (old != null) uk.matty77o.leanline.ui.SoftPillButton(onClick = { confirmDelete = true }) { Text("Logged by mistake? Delete", color = OneUi.Red) }
                }
            }
        },
        confirmButton = {
            if (timer > 0L) uk.matty77o.leanline.ui.SoftPillButton(onClick = {
                val s = ((System.currentTimeMillis() - timer) / 1000).toInt().coerceAtLeast(1)
                min = "${s / 60}"; sec = "${s % 60}"
                dayAndMinute(timer).let { day = it.first; minute = it.second }
                timer = 0L; SeizureSafetyPrefs.setTimerStart(ctx, 0L)
            }) { Text("It's stopped") }
            else uk.matty77o.leanline.ui.SoftPillButton(enabled = !future, onClick = { vm.recordSeizure(SeizureEvent(at, notes, seconds, convulsive), old); onClose() }) { Text("Save") }
        },
        dismissButton = { uk.matty77o.leanline.ui.SoftPillButton(onClick = onClose) { Text(if (timer > 0L) "Hide" else "Cancel") } })
}

/**
 * The seizure screens fill the whole screen. While timing one it's a calm dark sky with a big ring counting to
 * 5 minutes (turning red at 5); otherwise a clean full page with the form and big buttons at the bottom.
 */
@Composable
private fun SeizureFrame(timing: Boolean, urgent: Boolean, onDismissRequest: () -> Unit, title: @Composable () -> Unit, text: @Composable () -> Unit,
                         confirmButton: @Composable () -> Unit, dismissButton: @Composable () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest, DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false)) {
        @Composable fun body(dark: Boolean) = Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 22.dp, vertical = 16.dp)) {
            androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.headlineLarge) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    Box(Modifier.padding(top = 12.dp, bottom = 16.dp)) { title() }
                }
            }
            Box(Modifier.weight(1f)) {
                if (dark) text()
                else androidx.compose.material3.Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                    Box(Modifier.padding(20.dp)) { text() }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.titleMedium) { dismissButton(); Spacer(Modifier.width(8.dp)); confirmButton() }
            }
        }
        if (timing) {
            val sky = MaterialTheme.colorScheme.copy(onSurface = uk.matty77o.leanline.ui.Immersive.Text, onSurfaceVariant = uk.matty77o.leanline.ui.Immersive.Sub,
                primary = uk.matty77o.leanline.ui.Immersive.Accent, surface = androidx.compose.ui.graphics.Color.Transparent)
            MaterialTheme(colorScheme = sky, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
                uk.matty77o.leanline.ui.ImmersiveBackdrop(if (urgent) uk.matty77o.leanline.ui.Immersive.Mood.ALERT else uk.matty77o.leanline.ui.Immersive.Mood.CALM) {
                    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides uk.matty77o.leanline.ui.Immersive.Text) { body(true) }
                }
            }
        } else androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { body(false) }
    }
}
