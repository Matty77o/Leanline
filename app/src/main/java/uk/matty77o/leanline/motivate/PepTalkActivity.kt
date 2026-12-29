package uk.matty77o.leanline.motivate

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.lemy.LemyView
import uk.matty77o.leanline.lemy.Mood
import uk.matty77o.leanline.ui.LeanTheme
import java.time.LocalDate
import java.time.ZoneId

/** Settings and the daily alarm for the pep talk. */
object PepTalkPrefs {
    private const val PREFS = "pep_talk"
    const val CHANNEL = "pep_talk_v1"
    const val NOTIF = 7201

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = p(ctx).getBoolean("enabled", false)
    fun allowOnline(ctx: Context) = p(ctx).getBoolean("online_speech", false)
    fun setAllowOnline(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("online_speech", on).apply()
    fun doneToday(ctx: Context) = p(ctx).getLong("done_day", -1) == Dates.today()
    fun markDone(ctx: Context) {
        if (doneToday(ctx)) return
        val run = if (p(ctx).getLong("streak_day", -9) == Dates.today() - 1) p(ctx).getInt("streak", 0) + 1 else 1
        p(ctx).edit().putLong("done_day", Dates.today()).putInt("streak", run).putLong("streak_day", Dates.today()).apply()
        ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF)
    }
    /** Days in a row it's been done. */
    fun streak(ctx: Context): Int = p(ctx).let { if (it.getLong("streak_day", -9) >= Dates.today() - 1) it.getInt("streak", 0) else 0 }

    fun setEnabled(ctx: Context, on: Boolean) {
        p(ctx).edit().putBoolean("enabled", on).apply()
        if (on) scheduleNext(ctx) else { cancel(ctx); ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF) }
    }

    fun onDeviceSpeech(ctx: Context) = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)
    fun anySpeech(ctx: Context) = SpeechRecognizer.isRecognitionAvailable(ctx)
    fun canFullScreen(ctx: Context) = Build.VERSION.SDK_INT < 34 || ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    fun fullScreenSettings(ctx: Context) = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}"))

    private fun pending(ctx: Context) = PendingIntent.getBroadcast(ctx, 7200, Intent(ctx, PepTalkReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Today's slot if it's still to come and not done, otherwise tomorrow's. */
    fun scheduleNext(ctx: Context) {
        val today = Dates.today()
        val now = Dates.nowMinute()
        val day = if (!doneToday(ctx) && now < PepTalk.minuteForDay(today)) today else today + 1
        val m = PepTalk.minuteForDay(day)
        at(ctx, LocalDate.ofEpochDay(day).atTime(m / 60, m % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }

    fun snooze(ctx: Context, minutes: Int) = at(ctx, System.currentTimeMillis() + minutes * 60_000L)

    private fun at(ctx: Context, millis: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending(ctx))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending(ctx))
    }

    fun cancel(ctx: Context) = ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx))

    /** Full-screen when the phone is locked or asleep; a pop-up banner that stays put if you're using it. */
    fun show(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Daily pep talk", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "${uk.matty77o.leanline.lemy.LemyName.value}'s daily read-it-out-loud pep talk, full screen at about 10am"
            })
        val open = PendingIntent.getActivity(ctx, 7202, Intent(ctx, PepTalkActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val line = PepTalk.forDay(Dates.today())
        if (uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)) return
        uk.matty77o.leanline.motivate.LemySounds.post(ctx, nm, NOTIF, NotificationCompat.Builder(ctx, uk.matty77o.leanline.motivate.LemySounds.channel(ctx, CHANNEL))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("${uk.matty77o.leanline.lemy.LemyName.value}'s pep talk: read this out loud")
            .setContentText(line)
            .setStyle(NotificationCompat.BigTextStyle().bigText("\"$line\"\nTap and read it out loud. I'm listening."))
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true).setContentIntent(open).setFullScreenIntent(open, true)
            .addAction(0, "Read it now", open).build())
    }
}

class PepTalkReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!PepTalkPrefs.enabled(ctx)) return
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                PepTalkPrefs.scheduleNext(ctx); return
            }
        }
        if (PepTalkPrefs.doneToday(ctx)) { PepTalkPrefs.scheduleNext(ctx); return }
        val audio = ctx.getSystemService(AudioManager::class.java)
        if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) {
            PepTalkPrefs.snooze(ctx, 10); return   // on a call: ask again in 10 minutes
        }
        PepTalkPrefs.show(ctx)
        // If it's ignored, nag again in an hour (until 9pm), otherwise tomorrow's alarm takes over.
        if (Dates.nowMinute() < 21 * 60) PepTalkPrefs.snooze(ctx, 60) else PepTalkPrefs.scheduleNext(ctx)
    }
}

class PepTalkActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        setContent {
            LeanTheme {
                PepTalkScreen(
                    onDone = { PepTalkPrefs.markDone(this); PepTalkPrefs.scheduleNext(this); finish() },
                    onLater = { PepTalkPrefs.snooze(this, 30); finish() })
            }
        }
    }
}

@Composable
private fun PepTalkScreen(onDone: () -> Unit, onLater: () -> Unit) {
    val ctx = LocalContext.current
    val line = remember { PepTalk.forDay(Dates.today()) }
    var heard by remember { mutableStateOf("") }
    var partial by remember { mutableStateOf("") }
    var score by remember { mutableStateOf(0.0) }
    var listening by remember { mutableStateOf(false) }
    var passed by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var micOk by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val canListen = PepTalkPrefs.onDeviceSpeech(ctx) || (PepTalkPrefs.allowOnline(ctx) && PepTalkPrefs.anySpeech(ctx))
    BackHandler { /* read it first */ }

    val recognizer = remember {
        when {
            !canListen -> null
            PepTalkPrefs.onDeviceSpeech(ctx) && Build.VERSION.SDK_INT >= 31 -> SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
            else -> SpeechRecognizer.createSpeechRecognizer(ctx)
        }
    }
    fun check(text: String) {
        val s = PepTalk.match(line, text)
        if (s > score) score = s
        if (score >= PepTalk.PASS) { passed = true; listening = false; runCatching { recognizer?.stopListening() } }
    }
    fun listen() {
        val r = recognizer ?: return
        problem = null
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(t: Int, p: Bundle?) {}
            override fun onPartialResults(b: Bundle?) {
                partial = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                check(PepTalk.combine(heard, partial))
            }
            override fun onResults(b: Bundle?) {
                listening = false
                val best = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    .maxByOrNull { PepTalk.match(line, PepTalk.combine(heard, it)) }.orEmpty()
                heard = PepTalk.combine(heard, best); partial = ""
                check(heard)
                if (!passed) problem = if (heard.isBlank()) "I didn't hear anything. Say it nice and loud." else "Not quite. Keep going, read the rest out."
            }
            override fun onError(e: Int) {
                listening = false
                problem = when (e) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't catch that. Tap the mic and say it out loud."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "I need the microphone to hear you."
                    else -> "The speech recogniser had a wobble. Tap the mic to try again."
                }
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-GB")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        runCatching { r.startListening(i) }.onFailure { problem = "Couldn't start listening. Tap the mic to try again." }
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> micOk = ok; if (ok) listen() }
    DisposableEffect(Unit) { onDispose { runCatching { recognizer?.destroy() } } }

    uk.matty77o.leanline.ui.ImmersiveBackdrop(if (passed) uk.matty77o.leanline.ui.Immersive.Mood.WIN else uk.matty77o.leanline.ui.Immersive.Mood.NIGHT) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
        .padding(horizontal = 24.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        uk.matty77o.leanline.ui.LemyHalo(if (passed) Mood.PROUD else if (listening) Mood.HAPPY else Mood.CHEEKY, 150.dp,
            if (passed) uk.matty77o.leanline.ui.Immersive.Good else uk.matty77o.leanline.ui.Immersive.Accent, Modifier.padding(top = 4.dp))
        Text(if (passed) "Lovely. Now go and live it." else "Morning pep talk. Say it like you mean it!",
            color = uk.matty77o.leanline.ui.Immersive.Text, style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
        Spacer(Modifier.weight(1f))
        Text("\u201C$line\u201D", color = uk.matty77o.leanline.ui.Immersive.Text, style = androidx.compose.material3.MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        LinearProgressIndicator(progress = { (score / PepTalk.PASS).coerceIn(0.0, 1.0).toFloat() },
            color = if (passed) Color(0xFF2EB872) else Color(0xFFFF9F2E), trackColor = Color(0x33FFFFFF),
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)))
        val status = when {
            passed -> "Heard you loud and clear.${PepTalkPrefs.streak(ctx).let { if (it > 0 && !PepTalkPrefs.doneToday(ctx)) " That's ${it + 1} days in a row." else "" }}"
            listening -> "Listening\u2026 ${PepTalk.combine(heard, partial).takeLast(80)}"
            problem != null -> problem!!
            !canListen -> "Speech recognition on this phone isn't available offline, so type it out instead (or allow online recognition in Lemy's settings)."
            else -> "Tap the mic and read it out loud. I'll check you said it."
        }
        Text(status, color = uk.matty77o.leanline.ui.Immersive.Sub, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp, bottom = 12.dp))
        when {
            passed -> uk.matty77o.leanline.ui.PillButton(onClick = onDone, shape = RoundedCornerShape(50), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2EB872)),
                modifier = Modifier.fillMaxWidth().height(60.dp)) { Text("Done", fontSize = 18.sp) }
            canListen -> uk.matty77o.leanline.ui.PillButton(onClick = { if (!micOk) askMic.launch(Manifest.permission.RECORD_AUDIO) else if (listening) recognizer?.stopListening() else listen() },
                enabled = true, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().height(60.dp)) {
                Text(if (listening) "Listening\u2026 tap when finished" else if (heard.isBlank()) "\uD83C\uDFA4  Read it out loud" else "\uD83C\uDFA4  Carry on", fontSize = 18.sp)
            }
            else -> {
                androidx.compose.material3.TextField(typed, { typed = it; check(it) }, label = { Text("Type it out") }, modifier = Modifier.fillMaxWidth(), colors = uk.matty77o.leanline.ui.filledFieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            }
        }
        if (!passed) uk.matty77o.leanline.ui.SoftPillButton(onClick = onLater) { Text("I can't talk right now (ask again in 30 min)", color = uk.matty77o.leanline.ui.Immersive.Faint) }
    }
}
}
