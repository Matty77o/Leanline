package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.clickable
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
    val restrictionEndSeizure by vm.seizureRestrictionEndMs.collectAsState()
    val restrictionEndBreak by vm.breakEndMs.collectAsState()
    val restrictionEnd = maxOf(restrictionEndSeizure, restrictionEndBreak)
    val onBreakNow = System.currentTimeMillis() < restrictionEndBreak && System.currentTimeMillis() >= restrictionEndSeizure
    if (System.currentTimeMillis() < restrictionEnd) {
        SubPage("Exercise paused", { nav.pop() }) { item { AppCard { Text(if (onBreakNow) "You're on a break until " + uk.matty77o.leanline.ui.screens.breakEndText(restrictionEnd) + ". Exercise is off until then, or end the break early from Today." else "Exercise challenges and calorie-earning workouts are disabled following your reported seizure. The restriction ends " + java.time.Instant.ofEpochMilli(restrictionEnd).atZone(uk.matty77o.leanline.data.Dates.zone).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy 'at' HH:mm", java.util.Locale.UK)) + ". This is a precaution, not medical clearance; seek medical advice before returning to exercise.") } } }
        return
    }
    var text by remember { mutableStateOf("") }
    // Sugar, carbs or fat in the big ring: burn off grams of it instead of calories.
    val fxB = uk.matty77o.leanline.ui.focusNutrient()?.takeIf { uk.matty77o.leanline.engine.FuelBurn.word(it) != null }
    var gramsText by remember { mutableStateOf("") }
    val grams = gramsText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 500 }
    val kcal = if (fxB != null && grams != null) uk.matty77o.leanline.engine.FuelBurn.kcalFor(fxB, grams, uk.matty77o.leanline.engine.FuelBurn.CIRCUIT_SHARE)?.toInt()?.takeIf { it in 1..3000 }
        else text.toIntOrNull()?.takeIf { it in 1..3000 }
    val left = m.targets.kcal - m.eaten.kcal
    val logs by vm.todayLogsState.collectAsState()
    val picked = remember { androidx.compose.runtime.mutableStateListOf<Long>() }
    fun applyPicked() {
        val chosen = logs.filter { it.id in picked }
        if (chosen.isEmpty()) { text = ""; gramsText = ""; return }
        if (fxB != null) gramsText = f0(chosen.sumOf { uk.matty77o.leanline.engine.TodayRings.foodValue(fxB, it.carbs, it.sugars, it.fat, it.satFat, it.salt, it.protein, it.fibre) ?: 0.0 }).let { g -> if (g == "0") "" else g }
        else { text = f0(chosen.sumOf { it.kcal }); gramsText = "" }
    }
    fun applyToggle(id: Long) { if (id in picked) picked.remove(id) else picked.add(id); applyPicked() }
    SubPage(if (fxB != null) "Burn it off" else "I need more calories", { nav.pop() },
        if (fxB != null) "Burn off ${uk.matty77o.leanline.engine.FuelBurn.word(fxB)} or calories with ${uk.matty77o.leanline.lemy.LemyName.value}'s moves" else "Earn them now, or move some from tomorrow") {
        item {
            AppCard {
                CardTitle("How many do you need?")
                val fxN = uk.matty77o.leanline.ui.focusNutrient()
                val fLeft = fxN?.let { f -> uk.matty77o.leanline.engine.TodayRings.targetOf(f, m.targets)?.let { t -> t - (uk.matty77o.leanline.engine.TodayRings.foodValue(f, m.eaten.carbs, m.eaten.sugars, m.eaten.fat, m.eaten.satFat, m.eaten.salt, m.eaten.protein, m.eaten.fibre) ?: 0.0) } }
                if (fxN != null && fLeft != null) Text((if (fLeft >= 0) uk.matty77o.leanline.engine.TodayRings.foodText(fxN, fLeft) + " left today." else uk.matty77o.leanline.engine.TodayRings.foodText(fxN, -fLeft) + " over today."),
                    style = MaterialTheme.typography.bodyMedium)
                if (fxB != null) {
                    val word = uk.matty77o.leanline.engine.FuelBurn.word(fxB)!!
                    NumField("${word.replaceFirstChar { it.uppercase() }} to burn off", gramsText, { gramsText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) }, suffix = "g",
                        modifier = Modifier.padding(top = 8.dp))
                    if (fLeft != null && fLeft < 0 && gramsText.isBlank()) uk.matty77o.leanline.ui.SoftPillButton(onClick = { gramsText = f0(-fLeft) }) { Text("Use ${f0(-fLeft)} g (what I'm over by)") }
                    if (grams != null) Note("About ${kcal ?: "-"} kcal of exercise uses roughly ${f0(grams)} g of $word as fuel " +
                        (if (word == "fat") "(more fat burns at a steady, moderate pace)." else "(the body burns glucose and stored glycogen, the same fuel as the sugar and carbs you eat).") +
                        " It's an estimate, and it doesn't undo the food itself, but it does use that energy.")
                    Text("Or in calories:", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 10.dp))
                }
                Text(if (left >= 0) "You've got ${f0(left)} kcal left today." else "You're ${f0(-left)} kcal over today's target.",
                    style = MaterialTheme.typography.bodyMedium)
                NumField("Calories needed", text, { text = it.filter(Char::isDigit).take(4); gramsText = "" }, suffix = "kcal", decimal = false,
                    modifier = Modifier.padding(top = 8.dp))
                if (left < 0 && text.isBlank()) uk.matty77o.leanline.ui.SoftPillButton(onClick = { text = f0(-left) }) { Text("Use ${f0(-left)} (what I'm over by)") }
   
            }
        }
        // Pick foods from today's diary: the amount to burn becomes what those foods had. The diary isn't changed.
        if (logs.isNotEmpty()) item {
            AppCard {
                CardTitle("Or pick foods to burn off")
                Text("Tick what you'd like to burn off and the amount fills in. Your diary stays exactly as it is.",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
                logs.forEach { l ->
                    val v = fxB?.let { f -> uk.matty77o.leanline.engine.TodayRings.foodValue(f, l.carbs, l.sugars, l.fat, l.satFat, l.salt, l.protein, l.fibre) }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                        if (l.id in picked) picked.remove(l.id) else picked.add(l.id)
                        applyPicked()
                    }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(l.id in picked, { applyToggle(l.id) })
                        Column(Modifier.weight(1f)) {
                            Text(l.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(uk.matty77o.leanline.data.Dates.time(l.minuteOfDay) + " · " + l.meal.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Text(if (fxB != null && v != null) uk.matty77o.leanline.engine.TodayRings.foodText(fxB, v) else "${f0(l.kcal)} kcal", style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(start = 10.dp))
                    }
                }
                if (picked.isNotEmpty()) uk.matty77o.leanline.ui.SoftPillButton(onClick = { picked.clear(); text = ""; gramsText = "" }) { Text("Clear") }
            }
        }
        if (m.borrowedToday > 0 || m.repayingToday > 0) item {
            AppCard {
                CardTitle("Already moved")
                if (m.borrowedToday > 0) KeyValue("Borrowed from tomorrow", "${f0(m.borrowedToday)} kcal", "Added to today, taken off tomorrow")
                if (m.repayingToday > 0) KeyValue("Paying back today", "−${f0(m.repayingToday)} kcal", "Borrowed yesterday")
                if (m.borrowedToday > 0) uk.matty77o.leanline.ui.SoftPillButton(onClick = { vm.undoBorrowToday(); vm.message.value = "Undone. Tomorrow is back to normal." }) { Text("Undo today's borrowing") }
            }
        }
        if (kcal != null) {
            item {
                AppCard {
                    CardTitle("Option 1: Earn them back")
                    Text("A mixed workout of different moves in a random order, with ${uk.matty77o.leanline.lemy.LemyName.value} counting your reps on the camera until you've burnt $kcal kcal. It goes in your diary and today's target goes up to match.",
                        style = MaterialTheme.typography.bodyMedium)
                    val kg = m.trendKg
                    val gentleCtx = androidx.compose.ui.platform.LocalContext.current
                    val sample = remember(kcal) { uk.matty77o.leanline.lock.Circuit.forEarning(kotlin.random.Random(kcal), kg, kcal.toDouble(), gentle = uk.matty77o.leanline.lock.CSection.on(gentleCtx)) }
                    val mins = sample.sumOf { it.reps * it.move.repSeconds } / 60.0
                    KeyValue("Roughly", "${f0(ceil(mins))} min of moving", "${sample.size} sets, mixed up each time")
                    if (mins > 30)
                        Note("That's a proper session. You can stop any time and keep what you've earned, then move the rest from tomorrow.")
                    uk.matty77o.leanline.ui.PillButton(onClick = { nav.push(Route.EarnCalories(kcal, burnGrams = if (fxB != null) grams else null)) }, shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(54.dp)) { Text("Start the full workout (${f0(ceil(mins))} min)") }
                }
            }
            item {
                AppCard {
                    CardTitle("Quick burn")
                    val kg = m.trendKg
                    val fullQuick = uk.matty77o.leanline.lock.Circuit.quickKcal(1, kg).let { kcal / it }
                    Text("Only the hardest moves (jumping jacks, high knees, butt kicks, skaters, burpees), back to back, for as long as you choose. Whatever's left over can come from tomorrow.",
                        style = MaterialTheme.typography.bodyMedium)
                    Note("Even flat out, $kcal kcal takes about ${f0(ceil(fullQuick))} min. Nothing burns calories much faster than that, so pick a time and top up from tomorrow.")
                    var mins by remember { mutableStateOf(15) }
                    val choices = listOf(5, 10, 15, 20, 30)
                    Text("Minutes", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
                    uk.matty77o.leanline.ui.PillRow(choices.map { "$it" }, choices.indexOf(mins)) { mins = choices[it] }
                    val burn = minOf(kcal.toDouble(), uk.matty77o.leanline.lock.Circuit.quickKcal(mins, kg))
                    val rest = kcal - burn
                    KeyValue("Burns about", "${f0(burn)} kcal")
                    if (rest >= 1) KeyValue("Left to move from tomorrow", "${f0(rest)} kcal",
                        if (rest > m.maxBorrowKcal) "You can only borrow ${f0(m.maxBorrowKcal)} today" else null)
                    uk.matty77o.leanline.ui.PillButton(onClick = { nav.push(Route.EarnCalories(maxOf(1, burn.toInt()), quick = true, wanted = kcal)) }, shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = OneUi.Orange),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(54.dp)) { Text("Start a $mins min quick burn") }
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
                        uk.matty77o.leanline.ui.PillButton(onClick = {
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
    val restrictionEndSeizure by vm.seizureRestrictionEndMs.collectAsState()
    val restrictionEndBreak by vm.breakEndMs.collectAsState()
    val restrictionEnd = maxOf(restrictionEndSeizure, restrictionEndBreak)
    val onBreakNow = System.currentTimeMillis() < restrictionEndBreak && System.currentTimeMillis() >= restrictionEndSeizure
    if (System.currentTimeMillis() < restrictionEnd) {
        SubPage("Exercise paused", { nav.pop() }) { item { AppCard { Text(if (onBreakNow) "You're on a break until " + uk.matty77o.leanline.ui.screens.breakEndText(restrictionEnd) + ". Exercise is off until then, or end the break early from Today." else "This workout cannot start during the post-seizure safety pause. It ends " + java.time.Instant.ofEpochMilli(restrictionEnd).atZone(uk.matty77o.leanline.data.Dates.zone).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy 'at' HH:mm", java.util.Locale.UK)) + ". Seek medical advice before returning to exercise.") } } }
        return
    }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val m by vm.dashboard.collectAsState()
    val kg = m?.trendKg ?: uk.matty77o.leanline.lemy.LemyPrefs.weightKg(ctx)
    val goal = r.kcal.toDouble()
    val gentleMode = remember { uk.matty77o.leanline.lock.CSection.on(ctx) }
    val steps = remember { androidx.compose.runtime.mutableStateListOf(*uk.matty77o.leanline.lock.Circuit.forEarning(kotlin.random.Random.Default, kg, goal, r.quick, gentleMode).toTypedArray()) }
    var stepIx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val move = steps.getOrNull(stepIx)?.move ?: steps.last().move
    val stepTarget = steps.getOrNull(stepIx)?.reps ?: 0
    var counter by remember { mutableStateOf(RepCounter(steps.first().move)) }
    var stepReps by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // A few seconds to get into position for the next move; movement then isn't counted.
    var readyUntil by remember { mutableStateOf(0L) }
    var nowTick by remember { mutableStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(readyUntil) { while (android.os.SystemClock.elapsedRealtime() < readyUntil) { nowTick = android.os.SystemClock.elapsedRealtime(); kotlinx.coroutines.delay(250) }; nowTick = android.os.SystemClock.elapsedRealtime() }
    val readyLeft = ((readyUntil - nowTick) / 1000.0).let { if (it > 0) kotlin.math.ceil(it).toInt() else 0 }
    val reps = remember { mutableStateMapOf<Move, Int>() }
    // Pace per move: faster reps burn more, slower less (see RepPace).
    val paces = remember { mutableMapOf<Move, uk.matty77o.leanline.lock.RepPace>() }
    var paceLevel by remember { mutableStateOf<uk.matty77o.leanline.lock.RepPace.Level?>(null) }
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
                val p = paces[mv]
                logCameraWorkout(ctx, mv, p?.seconds ?: (n * mv.repSeconds), p?.kcal ?: (n * mv.kcalPerRep(kg)),
                    "I need more calories: $n ${mv.label}" + (p?.let { " (${it.level.label.lowercase()})" } ?: ""))
            }
        }
    }
    BackHandler { save(); nav.pop() }

    Column(Modifier.fillMaxSize().background(uk.matty77o.leanline.ui.Immersive.brush(uk.matty77o.leanline.ui.Immersive.Mood.NIGHT)).statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        val reached = earned >= goal
        LaunchedEffect(reached) { if (reached) save() }
        val fxE = uk.matty77o.leanline.ui.focusNutrient()
        val burnWord = uk.matty77o.leanline.engine.FuelBurn.word(fxE)
        Text(if (finished) "Saved to your diary" else if (reached) (if (r.burnGrams != null) "Done! Burnt off." else "Done! You've earned them.")
            else if (r.burnGrams != null && burnWord != null) "Burn off ${f0(r.burnGrams)} g $burnWord"
            else if (r.quick) "Quick burn: ${r.kcal} kcal" else "Earn ${r.kcal} kcal",
            color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (r.burnGrams != null && burnWord != null) Text("≈${f0(uk.matty77o.leanline.engine.FuelBurn.grams(fxE, earned, uk.matty77o.leanline.engine.FuelBurn.CIRCUIT_SHARE) ?: 0.0)} of ${f0(r.burnGrams)} g $burnWord", color = if (reached) Color(0xFF2EB872) else uk.matty77o.leanline.ui.Immersive.Text,
            fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        // The big ring leads: grams of sugar, carbs or fat burnt first, calories underneath.
        val fuelNow = if (r.burnGrams == null) uk.matty77o.leanline.engine.FuelBurn.text(fxE, earned, uk.matty77o.leanline.engine.FuelBurn.CIRCUIT_SHARE) else null
        if (fuelNow != null) Text("$fuelNow burnt", color = if (reached) Color(0xFF2EB872) else uk.matty77o.leanline.ui.Immersive.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp))
        Text("${f0(earned)} of ${r.kcal} kcal", color = if (reached) Color(0xFF2EB872) else uk.matty77o.leanline.ui.Immersive.Text,
            fontSize = if (r.burnGrams != null || fuelNow != null) 18.sp else 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        LinearProgressIndicator(progress = { (earned / goal).coerceIn(0.0, 1.0).toFloat() },
            color = if (reached) Color(0xFF2EB872) else Color(0xFFFF9F2E), trackColor = Color(0x33FFFFFF),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(10.dp).clip(RoundedCornerShape(50)))
        if (!finished && !reached) {
            Text("Set ${stepIx + 1} of ${steps.size}: $stepReps / $stepTarget ${move.label}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            paceLevel?.let { pl -> Text("Intensity: ${pl.label}" + if (pl == uk.matty77o.leanline.lock.RepPace.Level.EASY) " · speed up to burn more" else "",
                color = when (pl) { uk.matty77o.leanline.lock.RepPace.Level.EASY -> uk.matty77o.leanline.ui.Immersive.Faint; uk.matty77o.leanline.lock.RepPace.Level.STEADY -> Color(0xFF2EB872)
                    else -> Color(0xFFFF7A59) }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            Text(if (readyLeft > 0) "Get into position: starting in $readyLeft" else move.how, color = if (readyLeft > 0) uk.matty77o.leanline.ui.Immersive.Accent else uk.matty77o.leanline.ui.Immersive.Sub,
                fontSize = if (readyLeft > 0) 18.sp else 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 4.dp))
            steps.getOrNull(stepIx + 1)?.let { n -> Text("Next: ${n.reps} ${n.move.label}", color = uk.matty77o.leanline.ui.Immersive.Faint, fontSize = 13.sp) }
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                if (camOk) PoseCamera { body ->
                    if (android.os.SystemClock.elapsedRealtime() < readyUntil) return@PoseCamera
                    val c = counter
                    if (c.feed(body)) {
                        val mv = c.move
                        stepReps = c.reps
                        reps[mv] = (reps[mv] ?: 0) + 1
                        val pace = paces.getOrPut(mv) { uk.matty77o.leanline.lock.RepPace(mv) }
                        earned += pace.rep(android.os.SystemClock.elapsedRealtime(), kg)
                        paceLevel = pace.level
                        if (stepReps >= (steps.getOrNull(stepIx)?.reps ?: 0)) {
                            // On to the next set. If the plan runs out before the target, add another set.
                            if (stepIx >= steps.size - 1 && earned < goal)
                                steps += uk.matty77o.leanline.lock.Circuit.plan(kotlin.random.Random.Default, kg, goal - earned, 12.0..22.0,
                                    uk.matty77o.leanline.lock.Circuit.movesFor(r.quick, gentleMode).filter { it != mv })
                            if (stepIx < steps.size - 1) { stepIx++; stepReps = 0; counter = RepCounter(steps[stepIx].move); readyUntil = android.os.SystemClock.elapsedRealtime() + 5_000 }
                        }
                    }
                    hint = c.hint
                } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${uk.matty77o.leanline.lemy.LemyName.value} needs the camera to count your reps. Nothing is recorded or saved.", color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
                    uk.matty77o.leanline.ui.PillButton(onClick = { askCam.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
                }
                // How the move is done: small looping demo in the corner, tap for the full how-to.
                var howTo by remember(move) { mutableStateOf(false) }
                Box(Modifier.align(Alignment.TopStart).padding(8.dp)) { uk.matty77o.leanline.lock.MoveDemoThumb(move, { howTo = true }) }
                if (howTo) uk.matty77o.leanline.lock.MoveHowTo(move, { howTo = false })
            }
            hint?.let { Text(it, color = Color(0xFFFF9F2E), fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp)) }
            uk.matty77o.leanline.ui.SoftPillButton(onClick = {
                // Can't do this one (knees, no room)? Swap it for a different move worth the same.
                val cur = steps[stepIx]
                val left = cur.kcal(kg) * (1 - stepReps.toDouble() / cur.reps)
                val mv = uk.matty77o.leanline.lock.Circuit.movesFor(r.quick, gentleMode).filter { it != cur.move && it != steps.getOrNull(stepIx + 1)?.move && it != steps.getOrNull(stepIx - 1)?.move }.random()
                var n = maxOf(4, ceil(left / mv.kcalPerRep(kg)).toInt()); if (mv.paired && n % 2 == 1) n++
                steps[stepIx] = uk.matty77o.leanline.lock.Circuit.Step(mv, n); stepReps = 0; counter = RepCounter(mv)
            }) { Text("Swap this move", color = uk.matty77o.leanline.ui.Immersive.Accent) }
            uk.matty77o.leanline.ui.OutlinePillButton(onClick = { save() }, enabled = earned > 0, shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp)) {
                Text(if (earned > 0) "Stop and keep ${f0(earned)} kcal" else "Do a few reps first", color = Color.White)
            }
            uk.matty77o.leanline.ui.SoftPillButton(onClick = { save(); nav.pop() }) { Text("Give up", color = uk.matty77o.leanline.ui.Immersive.Faint) }
        } else {
            Text(reps.filterValues { it > 0 }.entries.joinToString(", ") { "${it.value} ${it.key.label}" }.ifBlank { "No reps counted" },
                color = uk.matty77o.leanline.ui.Immersive.Sub, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp))
            Text("It's in your diary as a workout, and today's target goes up to match.", color = uk.matty77o.leanline.ui.Immersive.Sub, fontSize = 15.sp, textAlign = TextAlign.Center)
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            val short = r.wanted - earned
            val max = m?.maxBorrowKcal ?: 0.0
            if (short >= 1 && max >= 1) {
                val amount = minOf(short, max)
                uk.matty77o.leanline.ui.PillButton(onClick = {
                    vm.borrowFromTomorrow(amount); vm.message.value = "Moved ${f0(amount)} kcal from tomorrow to today"; nav.pop()
                }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Move the other ${f0(amount)} kcal from tomorrow") }
            }
            uk.matty77o.leanline.ui.PillButton(onClick = { nav.pop() }, shape = RoundedCornerShape(50), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2EB872)),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp)) { Text("Done") }
        }
    }
}
