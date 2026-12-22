package uk.matty77o.leanline.lock

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import uk.matty77o.leanline.lemy.LemyPrefs
import uk.matty77o.leanline.lemy.LemyView
import uk.matty77o.leanline.lemy.Mood
import uk.matty77o.leanline.ui.LeanTheme
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Lemy's exercise lock: the phone stays here until the reps are done (counted live by the front camera),
 * the emergency code is entered, or you call 999. Nothing from the camera is recorded or saved.
 */
class LockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!LockPrefs.locked(this) || uk.matty77o.leanline.data.ExerciseGate.blocked(this)) {
            // Never leave a lock set that can't be shown (that made the lock flash open and shut).
            if (LockPrefs.locked(this)) { LockPrefs.unlock(this); LockPrefs.postpone(this, 60) }
            finish(); return
        }
        setContent { LeanTheme { LockScreen(onDone = { LockPrefs.unlock(this); finish() }) } }
    }
}

@Composable
private fun LockScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val steps = remember { LockPrefs.circuit(ctx) }
    var stepIx by remember { mutableIntStateOf(0) }
    val move = steps[stepIx].move
    val target = steps[stepIx].reps
    val counter = remember(stepIx) { RepCounter(move) }
    var reps by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf<String?>(null) }
    var next by remember { mutableStateOf<String?>(null) }
    var firstRepAt by remember { mutableStateOf(0L) }
    // A few seconds to get into position between exercises; movement during it is never counted.
    var readyUntil by remember { mutableStateOf(0L) }
    var nowTick by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    androidx.compose.runtime.LaunchedEffect(readyUntil) { while (SystemClock.elapsedRealtime() < readyUntil) { nowTick = SystemClock.elapsedRealtime(); kotlinx.coroutines.delay(250) }; nowTick = SystemClock.elapsedRealtime() }
    val readyLeft = ((readyUntil - nowTick) / 1000.0).let { if (it > 0) kotlin.math.ceil(it).toInt() else 0 }
    var finishedSeconds by remember { mutableStateOf<Double?>(null) }
    var camOk by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var showCode by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var codeError by remember { mutableStateOf<String?>(null) }
    val askCam = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camOk = it }
    BackHandler { /* no escaping with the back button */ }

    val done = finishedSeconds != null
    val paces = remember { mutableMapOf<Move, uk.matty77o.leanline.lock.RepPace>() }
    var paceLevel by remember { mutableStateOf<uk.matty77o.leanline.lock.RepPace.Level?>(null) }
    // As soon as the reps are done, log them as a workout so they count towards calories burnt.
    val kg = LemyPrefs.weightKg(ctx)
    androidx.compose.runtime.LaunchedEffect(finishedSeconds) {
        if (finishedSeconds == null) return@LaunchedEffect
        steps.forEach { s -> val p = paces[s.move]
            logCameraWorkout(ctx, s.move, p?.seconds ?: (s.reps * s.move.repSeconds), p?.kcal ?: s.kcal(kg),
                "Lemy's lock: ${s.reps} ${s.move.label}" + (p?.let { " (${it.level.label.lowercase()})" } ?: "")) }
    }
    val after = steps.getOrNull(stepIx + 1)
    LockContent(
        move = move, target = target, reps = reps, hint = if (readyLeft > 0) null else hint,
        next = if (readyLeft > 0) "Get into position for ${move.label.lowercase()}: starting in $readyLeft" else next + (paceLevel?.let { " · ${it.label}" } ?: ""),
        step = if (steps.size > 1) "Move ${stepIx + 1} of ${steps.size}" + (after?.let { " · then ${it.reps} ${it.move.label}" } ?: " · last one!") else null,
        doneKcal = finishedSeconds?.let { steps.sumOf { s -> paces[s.move]?.kcal ?: s.kcal(kg) } },
        camera = {
            if (camOk) PoseCamera { body ->
                if (SystemClock.elapsedRealtime() < readyUntil) { hint = null; return@PoseCamera }
                if (counter.feed(body)) {
                    if (firstRepAt == 0L) firstRepAt = SystemClock.elapsedRealtime()
                    paces.getOrPut(counter.move) { uk.matty77o.leanline.lock.RepPace(counter.move) }.rep(SystemClock.elapsedRealtime(), kg)
                    paceLevel = paces[counter.move]?.level
                    reps = counter.reps
                    if (reps >= target) {
                        if (stepIx < steps.size - 1) { stepIx++; reps = 0; readyUntil = SystemClock.elapsedRealtime() + 5_000 }
                        else finishedSeconds = ((SystemClock.elapsedRealtime() - firstRepAt) / 1000.0).coerceAtLeast(steps.sumOf { it.reps * it.move.repSeconds })
                    }
                }
                hint = counter.hint
                next = counter.next
            } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("I need the camera to count your reps. Nothing is recorded or saved.", color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
                Button(onClick = { askCam.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
            }
        },
        showCode = showCode, code = code, codeError = codeError,
        onToggleCode = { showCode = !showCode },
        onCodeChange = { code = it.filter(Char::isDigit); codeError = null },
        onCodeSubmit = { if (LockPrefs.checkCode(ctx, code)) onDone() else { codeError = "That's not the code."; code = "" } },
        onEmergency = {
            LockPrefs.allowEmergency(ctx)
            ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:999")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        },
        onUnlock = onDone
    )
}

/** The lock screen's layout, separate from the camera so it can be previewed and tested. */
@Composable
fun LockContent(
    move: Move, target: Int, reps: Int, hint: String?, doneKcal: Double?, camera: @Composable () -> Unit,
    showCode: Boolean, code: String, codeError: String?,
    onToggleCode: () -> Unit, onCodeChange: (String) -> Unit, onCodeSubmit: () -> Unit, onEmergency: () -> Unit, onUnlock: () -> Unit,
    next: String? = null, step: String? = null, stillDemo: Boolean = false
) {
    val done = doneKcal != null
    Column(
        // Always one screen, never scrolls: the camera view takes whatever space is left.
        Modifier.fillMaxSize().background(Color(0xFF15110E)).statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Just Lemy in a round bubble: cross while he's got your phone, worried if he can't see you, proud when you're done.
        Box(Modifier.padding(bottom = 8.dp).size(if (showCode) 84.dp else 120.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (done) Color(0xFF2E4A2E) else Color(0xFF4A2620)), contentAlignment = Alignment.Center) {
            AndroidView(factory = { c -> LemyView(c).apply { cave = false; showInstantly(); mood = Mood.ANGRY } },
                update = { v -> v.mood = if (done) Mood.PROUD else if (hint != null) Mood.WORRIED else Mood.ANGRY },
                modifier = Modifier.size(if (showCode) 74.dp else 106.dp))
        }
        Text(if (done) "Go on then, have your phone back." else "Oi! I've pinched your phone.",
            color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 28.sp)
        val fx = uk.matty77o.leanline.ui.focusNutrient()
        Text(if (done) "That burnt about ${uk.matty77o.leanline.engine.FuelBurn.label(fx, doneKcal ?: 0.0)}, and it's in your diary as a workout. You got up and moved, which is the whole point."
            else "Do $target ${move.label} to get it back. ${move.how}",
            color = Color(0xFFE8DCCB), fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
        if (!done && step != null) Text(step, color = Color(0xFFFFC56B), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp))

        if (!done) {
            Box(Modifier.padding(top = 12.dp).fillMaxWidth().weight(1f).clip(RoundedCornerShape(24.dp)).background(Color.Black),
                contentAlignment = Alignment.Center) {
                camera()
                // How the move is done: a small looping demo in the corner; tap it for the full how-to.
                var howTo by remember(move) { mutableStateOf(false) }
                Box(Modifier.align(Alignment.TopStart).padding(8.dp)) { MoveDemoThumb(move, { howTo = true }, still = stillDemo) }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${reps.coerceAtMost(target)} / $target", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    if (hint != null) Text(hint, color = Color(0xFFFFC56B), fontSize = 14.sp, textAlign = TextAlign.Center)
                    else next?.let { Text(it, color = Color(0xFF9EE6A0), fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                }
                if (howTo) MoveHowTo(move, { howTo = false }, still = stillDemo)
            }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Button(onClick = onUnlock, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(50)) {
                    Text("Unlock my phone", fontSize = 18.sp)
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onEmergency, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)), modifier = Modifier.weight(1f)) {
                uk.matty77o.leanline.ui.ButtonText("Call 999")
            }
            OutlinedButton(onClick = onToggleCode, modifier = Modifier.weight(1f)) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) { uk.matty77o.leanline.ui.ButtonText("Emergency code") }
            }
        }
        if (showCode) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                OutlinedTextField(code, onCodeChange, label = { Text(codeError ?: "Emergency code") }, isError = codeError != null,
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.weight(1f))
                TextButton(onClick = onCodeSubmit) { Text("Unlock", color = Color(0xFFFFC56B)) }
            }
        }
        Text("Calls coming in will always get through.", color = Color(0xFF9E9488), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

/** Front camera preview, with each frame's pose passed to [onBody]. Frames are analysed in memory and thrown away. */
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
internal fun PoseCamera(onBody: (Body) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    // The camera is set up once, but the move being counted changes between exercises. Always call the latest
    // callback, otherwise frames keep going to the first exercise's counter (which ended circuits early).
    val latest = androidx.compose.runtime.rememberUpdatedState(onBody)
    val executor = remember { Executors.newSingleThreadExecutor() }
    val detector = remember { PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build()) }
    DisposableEffect(Unit) { onDispose { detector.close(); executor.shutdown() } }
    // Spotify on while the exercise camera is up (your last song and queue), paused again when it closes.
    DisposableEffect(Unit) {
        uk.matty77o.leanline.media.WorkoutMusic.start(ctx)
        onDispose { uk.matty77o.leanline.media.WorkoutMusic.stop(ctx) }
    }
    AndroidView(factory = { c ->
        val view = PreviewView(c).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
        val future = ProcessCameraProvider.getInstance(c)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(executor) { proxy ->
                val media = proxy.image
                if (media == null) { proxy.close(); return@setAnalyzer }
                val img = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                detector.process(img).addOnSuccessListener { pose ->
                    fun pt(type: Int) = pose.getPoseLandmark(type)?.let { Pt(it.position.x, it.position.y, it.inFrameLikelihood) }
                    if (pose.allPoseLandmarks.isNotEmpty()) latest.value(Body(
                        pt(PoseLandmark.LEFT_SHOULDER), pt(PoseLandmark.RIGHT_SHOULDER), pt(PoseLandmark.LEFT_HIP), pt(PoseLandmark.RIGHT_HIP),
                        pt(PoseLandmark.LEFT_KNEE), pt(PoseLandmark.RIGHT_KNEE), pt(PoseLandmark.LEFT_ANKLE), pt(PoseLandmark.RIGHT_ANKLE),
                        pt(PoseLandmark.LEFT_WRIST), pt(PoseLandmark.RIGHT_WRIST)))
                }.addOnCompleteListener { proxy.close() }
            }
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(c))
        view
    }, modifier = Modifier.fillMaxSize())
}

/** Saves the lock's reps as a home workout, with the calories Lemy worked out (above resting, counted by the camera). */
/** Saves camera-counted reps as a home workout, so the calories count towards what you've burnt today. */
internal suspend fun logCameraWorkout(ctx: android.content.Context, move: Move, seconds: Double, kcal: Double, notes: String) =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            if (uk.matty77o.leanline.data.ExerciseGate.blocked(ctx)) return@withContext
            val start = uk.matty77o.leanline.data.Dates.nowMinute() - kotlin.math.ceil(seconds / 60.0).toInt()
            uk.matty77o.leanline.data.LeanDb.get(ctx).dao().insertExercise(uk.matty77o.leanline.data.ExerciseEntity(
                epochDay = uk.matty77o.leanline.data.Dates.today(), minuteOfDay = start.coerceAtLeast(0),
                type = uk.matty77o.leanline.engine.ExerciseType.HOME_WORKOUT.name,
                intensity = (if (move == Move.SQUATS) uk.matty77o.leanline.engine.Intensity.MODERATE else uk.matty77o.leanline.engine.Intensity.VIGOROUS).name,
                minutes = (seconds / 60.0).coerceAtLeast(0.5), claimedKcal = kcal, useClaimed = true, claimedType = "ACTIVE",
                countedInSteps = false, notes = notes, source = "Lemy", verifiedBy = "Reps counted by camera"))
        }
    }
