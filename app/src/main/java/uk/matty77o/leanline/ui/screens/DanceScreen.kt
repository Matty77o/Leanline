package uk.matty77o.leanline.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.engine.Intensity
import uk.matty77o.leanline.lock.DanceTracker
import uk.matty77o.leanline.lock.PoseCamera
import uk.matty77o.leanline.media.WorkoutMusic
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.f0

/**
 * Dance workout: Lemy times how long you actually dance (camera, or the phone in your pocket) and works out the
 * calories from how hard you're moving. Saved to your diary as Dancing when you stop.
 */
@Composable
fun DanceScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val restrictionEndSeizure by vm.seizureRestrictionEndMs.collectAsState()
    val restrictionEndBreak by vm.breakEndMs.collectAsState()
    val restrictionEnd = maxOf(restrictionEndSeizure, restrictionEndBreak)
    val onBreakNow = System.currentTimeMillis() < restrictionEndBreak && System.currentTimeMillis() >= restrictionEndSeizure
    if (System.currentTimeMillis() < restrictionEnd) {
        uk.matty77o.leanline.ui.SubPage("Exercise paused", { nav.pop() }) {
            item { uk.matty77o.leanline.ui.AppCard { Text(if (onBreakNow) "You're on a break until " + uk.matty77o.leanline.ui.screens.breakEndText(restrictionEnd) + ". Exercise is off until then, or end the break early from Today." else "Dance workouts are suspended following your reported seizure until " + java.time.Instant.ofEpochMilli(restrictionEnd).atZone(uk.matty77o.leanline.data.Dates.zone).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy 'at' HH:mm", java.util.Locale.UK)) + ". The 48-hour pause is a precaution, not medical clearance. Seek medical advice before returning to exercise.") } }
        }
        return
    }
    val scope = rememberCoroutineScope()
    val m by vm.dashboard.collectAsState()
    val kg = m?.trendKg ?: uk.matty77o.leanline.lemy.LemyPrefs.weightKg(ctx)
    var mode by remember { mutableStateOf<String?>(null) }      // "camera" or "pocket"
    val tracker = remember { DanceTracker() }
    var tick by remember { mutableIntStateOf(0) }
    var saved by remember { mutableStateOf(false) }
    var music by remember { mutableStateOf(WorkoutMusic.enabled(ctx)) }
    var camOk by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val askCam = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camOk = it; if (it) mode = "camera" }
    var startSteps by remember { mutableStateOf<Long?>(null) }
    var routine by remember { mutableStateOf<uk.matty77o.leanline.lock.DanceRoutines.Routine?>(null) }
    val gentleOnly = remember { uk.matty77o.leanline.lock.CSection.on(ctx) }
    val focusD = uk.matty77o.leanline.ui.focusNutrient()

    routine?.let { rt ->
        RoutinePlayer(rt, kg, camOk) { secs, tracked ->
            routine = null
            if (uk.matty77o.leanline.data.ExerciseGate.blocked(ctx)) { vm.message.value = "Dance workouts are paused " + uk.matty77o.leanline.data.ExerciseGate.reason(ctx) + "."; return@RoutinePlayer }
            if (secs < 30) { vm.message.value = "Under 30 seconds, so nothing was saved"; return@RoutinePlayer }
            scope.launch {
                // Camera tracking used when it saw you dancing for at least half the time; otherwise the routine's own estimate.
                val useTracked = tracked != null && tracked.danceSeconds >= secs / 2
                val kcal = if (useTracked) tracked!!.kcal(kg) else rt.kcalUpTo(kg, secs)
                val lvl = rt.levelUpTo(secs)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    LeanDb.get(ctx).dao().insertExercise(ExerciseEntity(epochDay = Dates.today(),
                        minuteOfDay = (Dates.nowMinute() - kotlin.math.ceil(secs / 60.0).toInt()).coerceAtLeast(0),
                        type = ExerciseType.DANCING.name,
                        intensity = when (lvl) { DanceTracker.Level.VIGOROUS -> Intensity.VIGOROUS; DanceTracker.Level.MODERATE -> Intensity.MODERATE; else -> Intensity.LOW }.name,
                        minutes = secs / 60.0, claimedKcal = kcal, useClaimed = true, claimedType = "ACTIVE", countedInSteps = false,
                        notes = "Dance: ${rt.name} (${secs / 60} min ${secs % 60} s)", source = "${uk.matty77o.leanline.lemy.LemyName.value}",
                        verifiedBy = if (useTracked) "Movement tracked by camera" else "Routine estimate"))
                }
                vm.message.value = "Saved: ${rt.name}, " + uk.matty77o.leanline.engine.FuelBurn.label(focusD, kcal)
            }
        }
        return
    }

    // Refresh the numbers once a second.
    LaunchedEffect(mode) { while (mode != null && !saved) { kotlinx.coroutines.delay(1000); tick++ } }

    // Pocket mode: the phone's motion sensor. Music for pocket mode (camera mode starts it with the camera).
    DisposableEffect(mode) {
        val m0 = mode
        val sm = ctx.getSystemService(SensorManager::class.java)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { tracker.feedAccel(e.values[0], e.values[1], e.values[2], android.os.SystemClock.elapsedRealtime()) }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (m0 == "pocket") {
            sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(l, it, SensorManager.SENSOR_DELAY_GAME) }
            WorkoutMusic.start(ctx)
            scope.launch { startSteps = uk.matty77o.leanline.move.MoveReminder.readSteps(ctx) }
        }
        onDispose { sm.unregisterListener(l); if (m0 == "pocket") WorkoutMusic.stop(ctx) }
    }

    fun save() {
        if (saved || mode == null) return
        if (uk.matty77o.leanline.data.ExerciseGate.blocked(ctx)) { vm.message.value = "Dance workouts are paused " + uk.matty77o.leanline.data.ExerciseGate.reason(ctx) + "."; nav.pop(); return }
        saved = true
        val secs = tracker.danceSeconds
        if (secs < 30) { vm.message.value = "Under 30 seconds of dancing, so nothing was saved"; return }
        val pocket = mode == "pocket"
        scope.launch {
            // In a pocket the step counter also picks up dance steps, which already count through your steps,
            // so take their share off to avoid counting the same energy twice.
            val stepsDuring = if (pocket) startSteps?.let { s0 -> uk.matty77o.leanline.move.MoveReminder.readSteps(ctx)?.minus(s0) } ?: 0L else 0L
            val kcal = (tracker.kcal(kg) - stepsDuring * kg * 0.00055).coerceAtLeast(0.0)
            val main = tracker.main()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                LeanDb.get(ctx).dao().insertExercise(ExerciseEntity(epochDay = Dates.today(),
                    minuteOfDay = (Dates.nowMinute() - kotlin.math.ceil(secs / 60.0).toInt()).coerceAtLeast(0),
                    type = ExerciseType.DANCING.name,
                    intensity = when (main) { DanceTracker.Level.VIGOROUS -> Intensity.VIGOROUS; DanceTracker.Level.MODERATE -> Intensity.MODERATE; else -> Intensity.LOW }.name,
                    minutes = secs / 60.0, claimedKcal = kcal, useClaimed = true, claimedType = "ACTIVE", countedInSteps = false,
                    notes = "Dance: ${secs / 60} min ${secs % 60} s" + (if (pocket) " (phone in pocket)" else ""), source = "${uk.matty77o.leanline.lemy.LemyName.value}",
                    verifiedBy = if (pocket) "Movement tracked by phone" else "Movement tracked by camera"))
            }
            vm.message.value = "Saved: ${secs / 60} min of dancing, " + uk.matty77o.leanline.engine.FuelBurn.label(focusD, kcal)
            nav.pop()
        }
    }
    BackHandler { if (mode != null) save() else nav.pop() }

    Column(Modifier.fillMaxSize().background(if (mode == null) MaterialTheme.colorScheme.background else Color(0xFF1C140C)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // Same header as the rest of the app: back button, then the title on the left.
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            uk.matty77o.leanline.ui.HeaderButton(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.padding(top = 4.dp)) {
                if (mode != null) save() else nav.pop() }
            Text("Dance", color = if (mode == null) MaterialTheme.colorScheme.onBackground else Color.White, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 16.dp))
            if (mode == null) Text("Follow a routine or dance your own way", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
        if (mode == null) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Follow a routine", color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp))
            uk.matty77o.leanline.lock.DanceRoutines.ALL.filter { !gentleOnly || it.parts.all { p -> p.step.noJump } }.forEach { rt ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface)
                    .clickable { routine = rt }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    uk.matty77o.leanline.lock.PoseFigure(rt.parts.first().step.frames(), rt.parts.first().step.beatMs, modifier = Modifier.size(56.dp), stillIn = true)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(rt.name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        Text("${rt.seconds / 60} min · ${rt.level.label} · ≈" + uk.matty77o.leanline.engine.FuelBurn.label(focusD, rt.kcal(kg)).removePrefix("≈"), color = uk.matty77o.leanline.ui.OneUi.Orange, fontSize = 13.sp)
                        Text(rt.about, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            }
            if (gentleOnly) Text("Showing gentle routines only, as your C-section setting is on.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            Text("Or dance your own way", color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().padding(top = 20.dp))
            Text("Put some music on and dance. ${uk.matty77o.leanline.lemy.LemyName.value} times only the time you're actually moving, and works out calories from how hard you go.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 16.dp))
            uk.matty77o.leanline.ui.PillButton(onClick = { if (camOk) mode = "camera" else askCam.launch(Manifest.permission.CAMERA) }, shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("📷 Prop the phone up (camera)") }
            Text("Most accurate. Stand back so ${uk.matty77o.leanline.lemy.LemyName.value} can see all of you. Nothing is recorded or saved.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            uk.matty77o.leanline.ui.OutlinePillButton(onClick = { mode = "pocket" }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("📱 Phone in my pocket", color = MaterialTheme.colorScheme.onSurface) }
            Text("Uses the phone's motion sensor.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            if (WorkoutMusic.installed(ctx)) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 20.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Play Spotify", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                    Text("Carries on from your last song and queue, then pauses when you stop. Also for ${uk.matty77o.leanline.lemy.LemyName.value}'s exercises.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
                Switch(music, { music = it; WorkoutMusic.setEnabled(ctx, it) })
            }
        } else {
            if (tick < 0) return@Column   // reading tick redraws this once a second
            val secs = tracker.danceSeconds
            Text(String.format(java.util.Locale.UK, "%d:%02d", secs / 60, secs % 60), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Bold)
            Text("dancing", color = Color(0xFFE8DCCB))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.padding(vertical = 10.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val share = uk.matty77o.leanline.engine.FuelBurn.fatShare(when (tracker.main()) { DanceTracker.Level.VIGOROUS -> Intensity.VIGOROUS; DanceTracker.Level.MODERATE -> Intensity.MODERATE; else -> Intensity.LOW })
                    val g = uk.matty77o.leanline.engine.FuelBurn.grams(focusD, tracker.kcal(kg), share)
                    Text(g?.let { f0(it) + " g" } ?: f0(tracker.kcal(kg)), color = Color(0xFFFFC56B), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(if (g != null) "${uk.matty77o.leanline.engine.FuelBurn.word(focusD)} · ${f0(tracker.kcal(kg))} kcal" else "kcal", color = Color(0xFFB9A98F)) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(tracker.current.label, color = when (tracker.current) {
                        DanceTracker.Level.VIGOROUS -> Color(0xFFFF7A59); DanceTracker.Level.MODERATE -> Color(0xFF2EB872)
                        DanceTracker.Level.LIGHT -> Color(0xFFFFC56B); else -> Color(0xFFB9A98F) }, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("right now", color = Color(0xFFB9A98F)) }
            }
            // Where the time went, so you can see it isn't all being called vigorous.
            fun mmss(x: Long) = String.format(java.util.Locale.UK, "%d:%02d", x / 60, x % 60)
            Text("Light ${mmss(tracker.secondsAt(DanceTracker.Level.LIGHT))} · Moderate ${mmss(tracker.secondsAt(DanceTracker.Level.MODERATE))} · Vigorous ${mmss(tracker.secondsAt(DanceTracker.Level.VIGOROUS))}",
                color = Color(0xFFE8DCCB), fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
            Text(if (mode == "camera") "Vigorous only counts when your whole body is working: jumping or big bouncing steps. Arm moves alone count as light."
                else "Intensity comes from how hard the phone is moving (standard activity cut-points), judged over 5 seconds.",
                color = Color(0xFFB9A98F), fontSize = 12.sp, textAlign = TextAlign.Center)
            if (tracker.current == DanceTracker.Level.STILL) Text(if (mode == "camera") "Paused: keep moving (and stay in view) and the timer carries on." else "Paused: the timer carries on when you move.",
                color = Color(0xFFB9A98F), fontSize = 13.sp, textAlign = TextAlign.Center)
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp).clip(RoundedCornerShape(24.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                if (mode == "camera") PoseCamera { body -> tracker.feed(body, android.os.SystemClock.elapsedRealtime()) }
                else Text("Pop the phone in your pocket and dance. Come back and tap Stop when you're done.", color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(20.dp))
            }
            uk.matty77o.leanline.ui.PillButton(onClick = { save() }, enabled = !saved, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(if (saved) "Saved" else "Stop and save") }
        }
    }
}


/** Follow-along: the figure shows each step, with a countdown, what's next and the time left. */
@Composable
private fun RoutinePlayer(rt: uk.matty77o.leanline.lock.DanceRoutines.Routine, kg: Double, camOk: Boolean, onDone: (Int, DanceTracker?) -> Unit) {
    val ctx = LocalContext.current
    var elapsed by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var useCam by remember { mutableStateOf(camOk) }
    val tracker = remember { DanceTracker() }
    var done by remember { mutableStateOf(false) }
    fun finish() { if (!done) { done = true; onDone(elapsed, if (useCam) tracker else null) } }
    DisposableEffect(Unit) { WorkoutMusic.start(ctx); onDispose { WorkoutMusic.stop(ctx) } }
    LaunchedEffect(paused) { while (!paused && !done) { kotlinx.coroutines.delay(1000); elapsed++; if (elapsed >= rt.seconds) finish() } }
    BackHandler { finish() }

    // Which part are we on?
    var acc = 0; var ix = 0
    while (ix < rt.parts.size - 1 && elapsed >= acc + rt.parts[ix].seconds) { acc += rt.parts[ix].seconds; ix++ }
    val part = rt.parts[ix]
    val partLeft = (acc + part.seconds - elapsed).coerceAtLeast(0)
    fun mmss(x: Int) = String.format(java.util.Locale.UK, "%d:%02d", x / 60, x % 60)

    Column(Modifier.fillMaxSize().background(Color(0xFF1C140C)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(rt.name, color = Color(0xFFFFC56B), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp))
        Text(part.step.label, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("${part.step.level.label} · ${mmss(partLeft)}", color = Color(0xFFE8DCCB), fontSize = 18.sp)
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            uk.matty77o.leanline.lock.PoseFigure(part.step.frames(), part.step.beatMs, modifier = Modifier.fillMaxSize(), stillIn = paused, key = part.step to paused)
            if (useCam) Box(Modifier.align(Alignment.BottomEnd).size(110.dp, 150.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black)) {
                PoseCamera { body -> if (!paused) tracker.feed(body, android.os.SystemClock.elapsedRealtime()) }
            }
        }
        Text(part.step.how, color = Color(0xFFE8DCCB), textAlign = TextAlign.Center, fontSize = 15.sp)
        rt.parts.getOrNull(ix + 1)?.let { Text("Next: ${it.step.label}", color = Color(0xFFB9A98F), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
        LinearProgressIndicator(progress = { elapsed.toFloat() / rt.seconds }, color = Color(0xFFFF9F2E), trackColor = Color(0x33FFFFFF),
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).height(8.dp).clip(RoundedCornerShape(50)))
        Text("${mmss(elapsed)} of ${mmss(rt.seconds)} · ≈" + uk.matty77o.leanline.engine.FuelBurn.label(uk.matty77o.leanline.ui.focusNutrient(), rt.kcalUpTo(kg, elapsed)).removePrefix("≈"),
            color = Color.White, fontSize = 14.sp)
        if (camOk) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Track me with the camera", color = Color(0xFFB9A98F), fontSize = 13.sp, modifier = Modifier.weight(1f))
            Switch(useCam, { useCam = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            uk.matty77o.leanline.ui.OutlinePillButton(onClick = { paused = !paused }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                Text(if (paused) "Resume" else "Pause", color = Color.White) }
            uk.matty77o.leanline.ui.PillButton(onClick = { finish() }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Finish and save") }
        }
    }
}
