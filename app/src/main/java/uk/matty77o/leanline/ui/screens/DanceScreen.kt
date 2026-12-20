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
import androidx.compose.foundation.background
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
                    notes = "Dance: ${secs / 60} min ${secs % 60} s" + (if (pocket) " (phone in pocket)" else ""), source = "Lemy",
                    verifiedBy = if (pocket) "Movement tracked by phone" else "Movement tracked by camera"))
            }
            vm.message.value = "Saved: ${secs / 60} min of dancing, ${f0(kcal)} kcal"
            nav.pop()
        }
    }
    BackHandler { if (mode != null) save() else nav.pop() }

    Column(Modifier.fillMaxSize().background(Color(0xFF1C140C)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("💃 Dance", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 24.dp))
        if (mode == null) {
            Text("Put some music on and dance. Lemy times only the time you're actually moving, and works out calories from how hard you go.",
                color = Color(0xFFE8DCCB), textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 16.dp))
            Button(onClick = { if (camOk) mode = "camera" else askCam.launch(Manifest.permission.CAMERA) }, shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("📷 Prop the phone up (camera)") }
            Text("Most accurate. Stand back so Lemy can see all of you. Nothing is recorded or saved.", color = Color(0xFFB9A98F), fontSize = 13.sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            OutlinedButton(onClick = { mode = "pocket" }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("📱 Phone in my pocket", color = Color.White) }
            Text("Uses the phone's motion sensor.", color = Color(0xFFB9A98F), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            if (WorkoutMusic.installed(ctx)) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 20.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Play Spotify", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Carries on from your last song and queue, then pauses when you stop. Also for Lemy's exercises.", color = Color(0xFFB9A98F), fontSize = 13.sp)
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
                    Text(f0(tracker.kcal(kg)), color = Color(0xFFFFC56B), fontSize = 26.sp, fontWeight = FontWeight.Bold); Text("kcal", color = Color(0xFFB9A98F)) }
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
            Button(onClick = { save() }, enabled = !saved, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(if (saved) "Saved" else "Stop and save") }
        }
    }
}
