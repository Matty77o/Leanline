package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.engine.InRangeSession
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.SubPage
import java.util.Locale

/** Shown on Today when glucose is high for type 1 and type 2 diabetes. */
fun inRangeOffered(diabetes: uk.matty77o.leanline.engine.HealthProfile.Diabetes, latestMmol: Double?, latestMs: Long?): Boolean =
    (diabetes == uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE1 || diabetes == uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE2) &&
        latestMmol != null && latestMmol > InRangeSession.START_ABOVE && latestMs != null && System.currentTimeMillis() - latestMs < 15 * 60_000L

@Composable
fun InRangeScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val glucose by vm.glucose.collectAsState()
    val profile by vm.profile.collectAsState()
    val type1 = profile?.healthProfile()?.diabetes == uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE1
    val latest = glucose.maxByOrNull { it.epochMs }
    var start by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var stop by remember { mutableStateOf(InRangeSession.Stop.NONE) }
    var ketonesOk by remember { mutableStateOf<Boolean?>(null) }
    val blocked = uk.matty77o.leanline.data.ExerciseGate.blocked(ctx)
    val view = LocalView.current
    DisposableEffect(start) { view.keepScreenOn = start > 0 && stop == InRangeSession.Stop.NONE; onDispose { view.keepScreenOn = false } }
    if (start > 0 && stop == InRangeSession.Stop.NONE) LaunchedEffect(start) { while (true) { now = System.currentTimeMillis(); delay(10_000) } }
    // Checks the readings every time a new one arrives and every 10 seconds.
    LaunchedEffect(now, glucose, start) {
        if (start == 0L || stop != InRangeSession.Stop.NONE) return@LaunchedEffect
        val s = InRangeSession.check(start, now, glucose.map { InRangeSession.Reading(it.epochMs, it.mmol) })
        if (s != InRangeSession.Stop.NONE) {
            stop = s
            val minutes = ((now - start) / 60_000.0).coerceAtLeast(1.0)
            val z = java.time.Instant.ofEpochMilli(start).atZone(Dates.zone)
            vm.addExercise(ExerciseEntity(epochDay = z.toLocalDate().toEpochDay(), minuteOfDay = z.hour * 60 + z.minute, type = "WALKING", intensity = "MODERATE",
                minutes = minutes, countedInSteps = true, notes = "Exercise till I'm in range", source = "Lemy"))
        }
    }
    fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)

    SubPage("Exercise till I'm in range", { nav.pop() }, "Gentle exercise while your sugar is high, watched live") {
        item {
            AppCard {
                Text(latest?.let { uk.matty77o.leanline.ui.d1(it.mmol) } ?: "–", fontSize = 56.sp, fontWeight = FontWeight.Bold,
                    color = when { latest == null -> Muted; latest.mmol <= InRangeSession.TARGET -> OneUi.Green; latest.mmol >= InRangeSession.KETONE_CHECK -> OneUi.Red; else -> OneUi.Orange })
                Text("mmol/L now · stopping at ${uk.matty77o.leanline.ui.d1(InRangeSession.TARGET)}", color = Muted)
                if (start > 0) Text("${(now - start) / 60_000} of up to ${InRangeSession.MAX_MINUTES} min", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            }
        }
        when {
            stop != InRangeSession.Stop.NONE -> item {
                AppCard {
                    CardTitle(if (stop == InRangeSession.Stop.IN_RANGE) "✅ Stop here" else "⚠️ Stop now")
                    Text(InRangeSession.message(stop, latest?.mmol), style = MaterialTheme.typography.bodyLarge,
                        color = if (stop == InRangeSession.Stop.IN_RANGE) MaterialTheme.colorScheme.onSurface else OneUi.Red)
                    Note("Saved as a walk in your diary.")
                    uk.matty77o.leanline.ui.PillButton(onClick = { nav.pop() }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Done") }
                }
            }
            blocked -> item { AppCard { Text("Exercise is paused " + uk.matty77o.leanline.data.ExerciseGate.reason(ctx) + ", so this isn't available right now.") } }
            start > 0 -> item {
                AppCard {
                    CardTitle("Keep it gentle")
                    Text("A brisk walk, easy marching on the spot or some dancing. Nothing hard: hard exercise can push sugar up.", style = MaterialTheme.typography.bodyMedium)
                    uk.matty77o.leanline.ui.MoreText("I'll tell you to stop at ${f1(InRangeSession.TARGET)}, if it drops quickly, if it isn't coming down, or after ${InRangeSession.MAX_MINUTES} minutes. Stop straight away if you feel shaky, dizzy or unwell.", modifier = Modifier.padding(top = 6.dp))
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = { stop = InRangeSession.Stop.IN_RANGE.takeIf { (latest?.mmol ?: 99.0) <= InRangeSession.TARGET } ?: InRangeSession.Stop.TIME_UP
                        val minutes = ((System.currentTimeMillis() - start) / 60_000.0).coerceAtLeast(1.0)
                        val z = java.time.Instant.ofEpochMilli(start).atZone(Dates.zone)
                        vm.addExercise(ExerciseEntity(epochDay = z.toLocalDate().toEpochDay(), minuteOfDay = z.hour * 60 + z.minute, type = "WALKING", intensity = "MODERATE",
                            minutes = minutes, countedInSteps = true, notes = "Exercise till I'm in range", source = "Lemy")) },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Stop") }
                }
            }
            latest == null || System.currentTimeMillis() - latest.epochMs > 15 * 60_000L -> item {
                AppCard { Text("This needs a glucose reading from the last 15 minutes (Nightscout or CamAPS FX), so I can watch it while you move.") }
            }
            latest.mmol <= InRangeSession.START_ABOVE -> item {
                AppCard { Text("You're at ${uk.matty77o.leanline.ui.d1(latest.mmol)}. This is for when you're above ${uk.matty77o.leanline.ui.d1(InRangeSession.START_ABOVE)}.") }
            }
            latest.mmol >= InRangeSession.KETONE_CHECK && ketonesOk != true -> item {
                AppCard {
                    CardTitle("Check ketones first")
                    Text("At ${uk.matty77o.leanline.ui.d1(latest.mmol)} mmol/L, check your blood ketones before exercising. Exercise isn't advised with raised ketones." +
                        if (type1) "" else " (This matters most with type 1 diabetes.)", style = MaterialTheme.typography.bodyMedium)
                    if (ketonesOk == false) Text("Then don't exercise now. Follow the plan your diabetes team gave you for high sugar and ketones, and get urgent help if you feel unwell or are being sick.",
                        color = OneUi.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                    else uk.matty77o.leanline.ui.AdaptiveRow(Modifier.fillMaxWidth().padding(top = 10.dp), spacing = 10.dp) {
                        uk.matty77o.leanline.ui.PillButton(onClick = { ketonesOk = true }) { Text("Under 0.6", textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                        uk.matty77o.leanline.ui.OutlinePillButton(onClick = { ketonesOk = false }) { Text("Higher / not checked", textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                    }
                }
            }
            else -> item {
                AppCard {
                    CardTitle("Ready when you are")
                    Text("Gentle exercise, watched on your CGM. I'll stop you at ${f1(InRangeSession.TARGET)} and no lower, or sooner if it isn't safe to carry on.",
                        style = MaterialTheme.typography.bodyMedium)
                    uk.matty77o.leanline.ui.PillButton(onClick = { start = System.currentTimeMillis(); now = start }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Start") }
                }
            }
        }
        item { Note("Not a substitute for your diabetes team's advice for high sugar. Lemy never gives insulin doses.", Modifier.padding(horizontal = 24.dp)) }
    }
}
