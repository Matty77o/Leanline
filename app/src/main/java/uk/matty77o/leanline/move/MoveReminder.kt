package uk.matty77o.leanline.move

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import uk.matty77o.leanline.MainActivity
import uk.matty77o.leanline.data.Dates
import kotlin.coroutines.resume

/** Settings and scheduling for the hourly 100-steps alarm. */
object MoveReminder {
    private const val PREFS = "move_hourly"
    const val CHANNEL = "move_alarm_v1"

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = prefs(ctx).getBoolean("enabled", false)

    fun setEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("enabled", on).apply()
        if (on) schedule(ctx, 1) else cancel(ctx)
    }

    fun canExact(ctx: Context) = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    fun hasStepPermission(ctx: Context) = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    fun hasStepSensor(ctx: Context) = ctx.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    fun state(ctx: Context) = prefs(ctx).let { p ->
        MovePlan.State(p.getLong("day", -1), p.getBoolean("started", false),
            if (p.contains("baseline")) p.getLong("baseline", 0) else null,
            if (p.contains("last_total")) p.getLong("last_total", 0) else null)
    }

    fun save(ctx: Context, s: MovePlan.State) = prefs(ctx).edit().putLong("day", s.day).putBoolean("started", s.started)
        .apply { if (s.baseline != null) putLong("baseline", s.baseline) else remove("baseline") }
        .apply { if (s.lastTotal != null) putLong("last_total", s.lastTotal) else remove("last_total") }.apply()

    private fun pending(ctx: Context) = PendingIntent.getBroadcast(ctx, 7100, Intent(ctx, MoveCheckReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Next check in [minutes]. Exact when allowed (so the alarm can start its sound right away), otherwise close enough. */
    fun schedule(ctx: Context, minutes: Int) {
        val at = System.currentTimeMillis() + minutes * 60_000L
        val am = ctx.getSystemService(AlarmManager::class.java)
        prefs(ctx).edit().putLong("next_at", at).apply()
        if (canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx))
    }

    fun cancel(ctx: Context) = ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx))

    /** Reads the phone's step counter (steps since it was switched on). */
    suspend fun readSteps(ctx: Context): Long? {
        if (!hasStepPermission(ctx)) return null
        val sm = ctx.getSystemService(SensorManager::class.java)
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return null
        return withTimeoutOrNull(5000) {
            suspendCancellableCoroutine { cont ->
                val l = object : SensorEventListener {
                    override fun onSensorChanged(e: SensorEvent) { sm.unregisterListener(this); if (cont.isActive) cont.resume(e.values[0].toLong()) }
                    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
                }
                sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                cont.invokeOnCancellation { sm.unregisterListener(l) }
            }
        }
    }

    /** If Android won't let the alarm start from the background, at least ring a loud alarm-sound notification. */
    fun fallback(ctx: Context, reason: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel("move_nudge_v1") == null) nm.createNotificationChannel(
            NotificationChannel("move_nudge_v1", "Hourly move nudge", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                enableVibration(true)
            })
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            nm.notify(7102, NotificationCompat.Builder(ctx, "move_nudge_v1").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Time for a quick move").setContentText(reason).setContentIntent(open)
                .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX)
                .setDefaults(0).setAutoCancel(true).build())
        }
    }

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Hourly move alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "The hourly alarm to get up and move. The app plays the alarm sound itself."
                setSound(null, null)
            })
    }
}

/** Runs each check: decides whether this hour needs the alarm, then books the next check. */
class MoveCheckReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!MoveReminder.enabled(ctx)) return
        val nowMs = System.currentTimeMillis()
        // A hypo lock holds the move alarm for 30 minutes at a time; a seizure pause until it ends.
        val safetyEnd = maxOf(uk.matty77o.leanline.data.SeizureSafetyPrefs.pauseEndMs(ctx),
            if (uk.matty77o.leanline.data.HypoLock.active(ctx, nowMs)) nowMs + uk.matty77o.leanline.data.HypoLock.RECOVER_MS else 0L)
        if (nowMs < safetyEnd) {
            MoveReminder.cancel(ctx)
            ctx.stopService(Intent(ctx, MoveAlarmService::class.java))
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.cancel(MoveAlarmService.NOTIF); nm.cancel(MoveAlarmService.NOTIF + 1); nm.cancel(7102)
            MoveReminder.schedule(ctx, kotlin.math.ceil((safetyEnd - nowMs) / 60000.0).toInt().coerceAtLeast(1))
            return
        }
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) { MoveReminder.schedule(ctx, 1); return }
        val result = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val total = MoveReminder.readSteps(ctx)
                // The same reading keeps today's step count up to date in the app.
                total?.let { t -> runCatching { PhoneSteps.record(ctx, uk.matty77o.leanline.data.LeanDb.get(ctx).dao(), t) } }
                val d = MovePlan.check(MoveReminder.state(ctx), Dates.today(), Dates.nowMinute(), total)
                MoveReminder.save(ctx, d.state)
                // Glucose first: never ring for a low (or under 5 and falling); check twice as often when high.
                val gate = uk.matty77o.leanline.lemy.LemyPrefs.glucoseGate(ctx)
                // Only at home (if that's switched on): out and about, the alarm stays quiet.
                val away = d.action == MovePlan.Action.ALARM && runCatching { HomePlace.awayChecked(ctx) }.getOrDefault(false)
                if (d.action == MovePlan.Action.ALARM && gate != uk.matty77o.leanline.engine.GlucoseGate.Gate.BLOCK && !away)
                    runCatching { MoveAlarmService.start(ctx) }.onFailure { MoveReminder.fallback(ctx, d.reason) }
                val nextMin = d.nextCheckInMinutes ?: 60
                MoveReminder.schedule(ctx, when {
                    gate == uk.matty77o.leanline.engine.GlucoseGate.Gate.BOOST && d.state.started && nextMin >= 60 -> 30
                    gate == uk.matty77o.leanline.engine.GlucoseGate.Gate.BLOCK && d.state.started -> minOf(nextMin, 20)
                    else -> nextMin
                })
            } finally { result.finish() }
        }
    }
}

/**
 * The loud part: plays the alarm sound on repeat (alarm volume, turned up) and vibrates until 100 steps are counted,
 * then stops by itself. Never rings during a call, gives up after 15 minutes, and "Not now" silences it.
 */
class MoveAlarmService : Service(), SensorEventListener {
    private var player: MediaPlayer? = null
    private var startSteps: Long? = null
    private var steps = 0L
    private var lastTotal: Long? = null
    private var restoreVolume: Int? = null
    private val handler = Handler(Looper.getMainLooper())
    private val giveUp = Runnable { finish("Missed this one. I'll ask again next hour.") }
    private var challenge = MoveChallenges.ALL.first()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { finish("Silenced. I'll ask again next hour."); return START_NOT_STICKY }
        MoveReminder.ensureChannel(this)
        if (player == null) {
            // A different little job each hour.
            val prefs = getSharedPreferences("move", Context.MODE_PRIVATE)
            // Fitted to today's food, drinks, water and toilet log (gentler, a drink, or a walk after a big meal).
            val (i, c) = MoveChallenges.pick(prefs.getInt("last_challenge", -1), uk.matty77o.leanline.data.MoveTailorData.planBlocking(this))
            prefs.edit().putInt("last_challenge", i).apply()
            challenge = c
        }
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
        ServiceCompat.startForeground(this, NOTIF, notification(0), type)
        val audio = getSystemService(AudioManager::class.java)
        if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) {
            // On a call: don't ring now, try again in 10 minutes.
            MoveReminder.schedule(this, 10); stopSelf(); return START_NOT_STICKY
        }
        if (player == null) startSound(audio)
        getSystemService(SensorManager::class.java).let { sm ->
            sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        }
        handler.removeCallbacks(giveUp); handler.postDelayed(giveUp, 15 * 60_000L)
        return START_NOT_STICKY
    }

    private fun startSound(audio: AudioManager) {
        restoreVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@MoveAlarmService, uri); isLooping = true; prepare(); start()
            }
        }.getOrNull()
        runCatching {
            getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400), 0))
        }
    }

    override fun onSensorChanged(e: SensorEvent) {
        val total = e.values[0].toLong()
        lastTotal = total
        val start = startSteps ?: total.also { startSteps = it }
        steps = (total - start).coerceAtLeast(0)
        if (steps >= challenge.steps) { finish("Nice one, ${challenge.title.lowercase()} done. See you next hour."); return }
        getSystemService(NotificationManager::class.java).notify(NOTIF, notification(steps))
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    private fun notification(done: Long): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, MoveAlarmService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, MoveReminder.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Up you get: ${challenge.title.lowercase()}")
            .setContentText("${challenge.detail} $done / ${challenge.steps} steps; the alarm stops when you get there.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${challenge.detail}\n$done / ${challenge.steps} steps. The alarm stops when you get there."))
            .setProgress(challenge.steps, done.toInt().coerceAtMost(challenge.steps), false)
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX).setContentIntent(open)
            .addAction(0, "Not now", stop).build()
    }

    private fun finish(message: String, notify: Boolean = true) {
        handler.removeCallbacks(giveUp)
        // Put the 100 steps into today's step count straight away, without waiting for Google Fit or Health Connect.
        lastTotal?.let { t -> val app = applicationContext
            CoroutineScope(Dispatchers.IO).launch { runCatching { PhoneSteps.record(app, uk.matty77o.leanline.data.LeanDb.get(app).dao(), t) } } }
        runCatching { player?.stop(); player?.release() }; player = null
        runCatching { getSystemService(Vibrator::class.java).cancel() }
        restoreVolume?.let { v -> runCatching { getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, v, 0) } }
        restoreVolume = null
        getSystemService(SensorManager::class.java).unregisterListener(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (notify) getSystemService(NotificationManager::class.java).notify(NOTIF + 1,
            NotificationCompat.Builder(this, MoveReminder.CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(challenge.title).setContentText(message).setAutoCancel(true).setTimeoutAfter(10 * 60_000L).build())
        stopSelf()
    }

    override fun onDestroy() {
        if (player != null) finish("Stopped.", notify = !uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(this))
        super.onDestroy()
    }

    companion object {
        const val NOTIF = 7101
        const val ACTION_STOP = "uk.matty77o.leanline.MOVE_STOP"
        fun start(ctx: Context) = ContextCompat.startForegroundService(ctx, Intent(ctx, MoveAlarmService::class.java))
    }
}
