package uk.matty77o.leanline.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import uk.matty77o.leanline.lock.Move
import uk.matty77o.leanline.lock.PoseCamera
import uk.matty77o.leanline.lock.RepCounter
import uk.matty77o.leanline.lock.logCameraWorkout
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.DashboardModel
import uk.matty77o.leanline.ui.KeyValue
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.NumField
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.f0
import kotlin.math.ceil

/** Minutes of a move to burn [kcal] at [kg] (net of what you'd burn sitting still). */
internal fun minutesFor(move: Move, kcal: Double, kg: Double) = kcal / ((move.met - 1.0) * kg / 60.0)

@Composable
fun NeedMoreScreen(vm: AppViewModel, m: DashboardModel) {
    val nav = LocalNav.current
    var text by remember { mutableStateOf("") }
    val kcal = text.toIntOrNull()?.takeIf { it in 1..3000 }
    val left = m.targets.kcal - m.eaten.kcal
    SubPage("I need more calories", { nav.pop() }, "Earn them now, or move some from tomorrow") {
        item {
            AppCard {
                CardTitle("How many do you need?")
                Text(if (left >= 0) "You've got ${f0(left)} kcal left today." else "You're ${f0(-left)} kcal over today's target.",
                    style = MaterialTheme.typography.bodyMedium)
                NumField("Calories needed", text, { text = it.filter(Char::isDigit).take(4) }, suffix = "kcal", decimal = false,
                    modifier = Modifier.padding(top = 8.dp))
                if (left < 0 && text.isBlank()) TextButton(onClick = { text = f0(-left) }) { Text("Use ${f0(-left)} (what I'm over by)") }
            }
        }
        if (m.borrowedToday > 0 || m.repayingToday > 0) item {
            AppCard {
                CardTitle("Already moved")
                if (m.borrowedToday > 0) KeyValue("Borrowed from tomorrow", "${f0(m.borrowedToday)} kcal", "Added to today, taken off tomorrow")
                if (m.repayingToday > 0) KeyValue("Paying back today", "−${f0(m.repayingToday)} kcal", "Borrowed yesterday")
                if (m.borrowedToday > 0) TextButton(onClick = { vm.undoBorrowToday(); vm.message.value = "Undone. Tomorrow is back to normal." }) { Text("Undo today's borrowing") }
            }
        }
        if (kcal != null) {
            item {
                AppCard {
                    CardTitle("Option 1: Earn them back")
                    Text("Lemy counts your reps with the camera until you've burnt $kcal kcal. It goes in your diary as a workout and today's target goes up to match.",
                        style = MaterialTheme.typography.bodyMedium)
                    val kg = m.trendKg
                    Move.entries.forEach { mv ->
                        KeyValue(mv.label.replaceFirstChar { it.uppercase() }, "about ${f0(ceil(minutesFor(mv, kcal.toDouble(), kg)))} min")
                    }
                    if (minutesFor(Move.JUMPING_JACKS, kcal.toDouble(), kg) > 30)
                        Note("That's a proper session. You can stop any time and keep what you've earned, then move the rest from tomorrow.")
                    Button(onClick = { nav.push(Route.EarnCalories(kcal)) }, shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(54.dp)) { Text("Start the workout") }
                }
            }
            item {
                AppCard {
                    CardTitle("Option 2: Move them from tomorrow")
                    val max = m.maxBorrowKcal
                    if (max < 1) Text("You can't borrow any more today: it's capped at ${f0(uk.matty77o.leanline.engine.CalorieBorrow.MAX_PER_DAY)} kcal a day, and tomorrow can't go under your safe minimum.",
                        style = MaterialTheme.typography.bodyMedium)
                    else {
                        val amount = minOf(kcal.toDouble(), max)
                        Text("Today's target goes up by ${f0(amount)} kcal and tomorrow's goes down by the same, so your week still adds up.",
                            style = MaterialTheme.typography.bodyMedium)
                        if (amount < kcal) Note("You can borrow up to ${f0(max)} kcal today, so the other ${f0(kcal - amount)} would need earning.")
                        Button(onClick = {
                            vm.borrowFromTomorrow(amount)
                            vm.message.value = "Moved ${f0(amount)} kcal from tomorrow to today"
                            nav.pop()
                        }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(54.dp)) {
                            Text("Move ${f0(amount)} kcal from tomorrow")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EarnCaloriesScreen(vm: AppViewModel, r: Route.EarnCalories) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val m by vm.dashboard.collectAsState()
    val kg = m?.trendKg ?: uk.matty77o.leanline.lemy.LemyPrefs.weightKg(ctx)
    val goal = r.kcal.toDouble()
    var move by remember { mutableStateOf(Move.JUMPING_JACKS) }
    val counters = remember { Move.entries.associateWith { RepCounter(it) } }
    val reps = remember { mutableStateMapOf<Move, Int>() }
    var earned by remember { mutableDoubleStateOf(0.0) }
    var hint by remember { mutableStateOf<String?>(null) }
    var finished by remember { mutableStateOf(false) }
    var camOk by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val askCam = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camOk = it }

    fun save() {
        if (finished) return
        finished = true
        val done = reps.filterValues { it > 0 }
        scope.launch {
            done.forEach { (mv, n) ->
                val secs = n * mv.repSeconds
                logCameraWorkout(ctx, mv, secs, n * mv.kcalPerRep(kg), "I need more calories: $n ${mv.label}")
            }
        }
    }
    BackHandler { save(); nav.pop() }

    Column(Modifier.fillMaxSize().background(Color(0xFF15110E)).statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        val reached = earned >= goal
        LaunchedEffect(reached) { if (reached) save() }
        Text(if (finished) "Saved to your diary" else if (reached) "Done! You've earned them." else "Earn ${r.kcal} kcal",
            color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("${f0(earned)} of ${r.kcal} kcal", color = if (reached) Color(0xFF2EB872) else Color(0xFFFFE7C2), fontSize = 34.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp))
        LinearProgressIndicator(progress = { (earned / goal).coerceIn(0.0, 1.0).toFloat() },
            color = if (reached) Color(0xFF2EB872) else Color(0xFFFF9F2E), trackColor = Color(0x33FFFFFF),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(10.dp).clip(RoundedCornerShape(50)))
        if (!finished && !reached) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Move.entries.forEach { mv ->
                    FilterChip(selected = mv == move, onClick = { move = mv }, label = { Text(mv.label.substringBefore(' ').replaceFirstChar { it.uppercase() }, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f))
                }
            }
            Text("${reps[move] ?: 0} ${move.label} · ${move.how}", color = Color(0xFFE8DCCB), fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 6.dp))
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                if (camOk) PoseCamera { body ->
                    val c = counters.getValue(move)
                    if (c.feed(body)) {
                        reps[move] = c.reps
                        earned += move.kcalPerRep(kg)
                    }
                    hint = c.hint
                } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Lemy needs the camera to count your reps. Nothing is recorded or saved.", color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
                    Button(onClick = { askCam.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
                }
            }
            hint?.let { Text(it, color = Color(0xFFFF9F2E), fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp)) }
            OutlinedButton(onClick = { save() }, enabled = earned > 0, shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp)) {
                Text(if (earned > 0) "Stop and keep ${f0(earned)} kcal" else "Do a few reps first", color = Color.White)
            }
            TextButton(onClick = { save(); nav.pop() }) { Text("Give up", color = Color(0xFFB9A98F)) }
        } else {
            Text(reps.filterValues { it > 0 }.entries.joinToString(", ") { "${it.value} ${it.key.label}" }.ifBlank { "No reps counted" },
                color = Color(0xFFE8DCCB), fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp))
            Text("It's in your diary as a workout, and today's target goes up to match.", color = Color(0xFFE8DCCB), fontSize = 15.sp, textAlign = TextAlign.Center)
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            val short = goal - earned
            val max = m?.maxBorrowKcal ?: 0.0
            if (short >= 1 && max >= 1) {
                val amount = minOf(short, max)
                Button(onClick = {
                    vm.borrowFromTomorrow(amount); vm.message.value = "Moved ${f0(amount)} kcal from tomorrow to today"; nav.pop()
                }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Move the other ${f0(amount)} kcal from tomorrow") }
            }
            Button(onClick = { nav.pop() }, shape = RoundedCornerShape(50), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2EB872)),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp)) { Text("Done") }
        }
    }
}
