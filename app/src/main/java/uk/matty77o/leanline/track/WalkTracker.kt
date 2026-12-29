package uk.matty77o.leanline.track

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import uk.matty77o.leanline.MainActivity
import uk.matty77o.leanline.R
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.SeizureSafetyPrefs
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.engine.Gait
import java.time.Instant

data class TrackState(
    val running: Boolean = false,
    val startMs: Long = 0,
    val distanceM: Double = 0.0,
    val points: Int = 0,
    val lastAccuracyM: Float? = null,
    val result: String? = null
) {
    val elapsedMin get() = if (startMs > 0) (System.currentTimeMillis() - startMs) / 60000.0 else 0.0
    val speedKmh get() = if (elapsedMin > 0.5) distanceM / 1000 / (elapsedMin / 60) else 0.0
}

/**
 * Personal stride learned from every walk with a measured distance (Lemy's GPS walks, or a watch's GPS via Health Connect)
 * and the steps taken during it. Uses the step-weighted median of the last year's walks, so long walks count for more
 * and one odd walk (GPS drift, phone left in a bag) can't move it.
 */
object Stride {
    private const val PREFS = "stride"
    fun get(ctx: Context): Double? = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("m", 0f).takeIf { it > 0.3f }?.toDouble()
    fun samples(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("n", 0)

    /** Kept for a single new walk; [recompute] then replaces it with the figure from all walks. */
    fun add(ctx: Context, metres: Double) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val n = p.getInt("n", 0); val cur = p.getFloat("m", 0f).toDouble()
        val next = if (n == 0) metres else cur + (metres - cur) / (minOf(n, 9) + 1)
        p.edit().putFloat("m", next.toFloat()).putInt("n", n + 1).apply()
    }

    /** Works your stride out again from every suitable walk. Leaves it alone if there aren't any. */
    suspend fun recompute(ctx: Context) {
        if (ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("reset", false)) return
        val walks = LeanDb.get(ctx).dao().walksWithSteps(Dates.today() - 365)
            .filter { runCatching { ExerciseType.valueOf(it.type) }.getOrNull() in setOf(ExerciseType.WALKING, ExerciseType.HIKING) }
            .mapNotNull { w -> val st = w.sessionSteps ?: 0; val d = (w.distanceKm ?: 0.0) * 1000
                if (st > 150 && d > 100) (d / st) to st else null }
        val m = weightedMedian(walks) ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("m", m.toFloat()).putInt("n", walks.count { it.first in 0.4..1.6 }).apply()
    }

    /** Step-weighted median of plausible strides (0.4–1.6 m). */
    fun weightedMedian(walks: List<Pair<Double, Int>>): Double? {
        val ok = walks.filter { it.first in 0.4..1.6 }.sortedBy { it.first }
        if (ok.isEmpty()) return null
        val half = ok.sumOf { it.second } / 2.0
        var acc = 0.0
        for ((s, n) in ok) { acc += n; if (acc >= half) return s }
        return ok.last().first
    }

    fun reset(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().putBoolean("reset", true).apply()
    /** A new GPS walk after a reset starts learning again. */
    fun resume(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("reset").apply()
}

/**
 * Foreground service that records a walk or run with GPS. On stop it saves a workout with distance, pace and route,
 * asks Health Connect how many steps were taken in the same window, and from distance ÷ steps learns your real stride.
 */
class WalkTrackerService : Service() {
    companion object {
        val state = MutableStateFlow(TrackState())
        const val CHANNEL = "tracking"
        private const val ACTION_STOP = "stop"
        private const val ACTION_CANCEL = "cancel_for_safety"
        fun start(ctx: Context) {
            // Check before asking Android for a foreground service: once asked, the service must go foreground
            // within seconds or Android closes the whole app (that was the Boxing Day crash).
            if (uk.matty77o.leanline.data.ExerciseGate.blocked(ctx)) {
                state.value = TrackState(result = "GPS exercise is paused " + uk.matty77o.leanline.data.ExerciseGate.reason(ctx) + ". No workout was started.")
                return
            }
            val i = Intent(ctx, WalkTrackerService::class.java)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }
        fun stop(ctx: Context) = ctx.startService(Intent(ctx, WalkTrackerService::class.java).setAction(ACTION_STOP))
        fun cancel(ctx: Context) = ctx.startService(Intent(ctx, WalkTrackerService::class.java).setAction(ACTION_CANCEL))
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val track = ArrayList<Location>()
    private var last: Location? = null
    private val client by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private val callback = object : LocationCallback() {
        override fun onLocationResult(r: LocationResult) {
            for (loc in r.locations) {
                if (loc.accuracy > 25f) continue                       // too vague to trust
                val prev = last
                if (prev != null) {
                    val d = prev.distanceTo(loc)
                    val dt = (loc.time - prev.time) / 1000.0
                    if (dt <= 0 || d / dt > 12.0) continue              // >43 km/h: a GPS jump, not you
                    if (d < 2.0) continue                               // standing still / jitter
                    state.value = state.value.copy(distanceM = state.value.distanceM + d)
                }
                last = loc; track += loc
                state.value = state.value.copy(points = track.size, lastAccuracyM = loc.accuracy)
            }
            updateNotification()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { finish(); return START_NOT_STICKY }
        if (intent?.action == ACTION_CANCEL) { cancelWithoutSaving(); return START_NOT_STICKY }
        if (state.value.running) return START_STICKY
        ensureChannel(this)
        val n = notification("Starting GPS…")
        // Always go foreground first, as Android requires, then stop straight away if a walk can't start.
        val ok = try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(42, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(42, n)
            true
        } catch (e: Exception) {
            // Android 12+ can refuse a location service started from the background
            state.value = TrackState(result = "Android didn't let Lemy start GPS in the background. Open Lemy and start the walk from there.")
            false
        }
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        if (uk.matty77o.leanline.data.ExerciseGate.blocked(this)) {
            state.value = TrackState(result = "GPS exercise is paused " + uk.matty77o.leanline.data.ExerciseGate.reason(this) + ". No workout was started.")
            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
            stopSelf(); return START_NOT_STICKY
        }
        track.clear(); last = null
        state.value = TrackState(running = true, startMs = System.currentTimeMillis())
        try {
            client.requestLocationUpdates(LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L).setMinUpdateDistanceMeters(3f).build(),
                callback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            state.value = TrackState(result = "Location permission is needed to track a walk")
            stopSelf()
        }
        return START_STICKY
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, WalkTrackerService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val s = state.value
        // Android 16 Live Updates: ask for the walk to be shown as a chip in the status bar (and Samsung's Now Bar),
        // with the distance so far, and a timer that ticks by itself.
        val live = android.os.Bundle().apply {
            putBoolean("android.requestPromotedOngoing", true)
            putString("android.shortCriticalText", String.format(java.util.Locale.UK, "%.1f km", s.distanceM / 1000))
        }
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_leanline).setContentTitle("Tracking your walk")
            .setContentText(text).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
            .setCategory("workout")
            .apply { if (s.startMs > 0) setWhen(s.startMs).setUsesChronometer(true).setShowWhen(true) }
            .addExtras(live)
            .addAction(0, "Stop and save", stop).build()
    }

    private fun updateNotification() {
        val s = state.value
        val text = String.format(java.util.Locale.UK, "%.2f km · %.0f min · %.1f km/h", s.distanceM / 1000, s.elapsedMin, s.speedKmh)
        getSystemService(NotificationManager::class.java).notify(42, notification(text))
    }

    private fun cancelWithoutSaving() {
        runCatching { client.removeLocationUpdates(callback) }
        track.clear(); last = null
        state.value = TrackState(result = "Walk cancelled " + uk.matty77o.leanline.data.ExerciseGate.reason(this) + ". No workout was saved.")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun finish() {
        runCatching { client.removeLocationUpdates(callback) }
        val s = state.value
        val endMs = System.currentTimeMillis()
        val minutes = (endMs - s.startMs) / 60000.0
        val pts = ArrayList(track)
        scope.launch {
            val msg = try { save(s, endMs, minutes, pts) } catch (e: Exception) { "Couldn't save the walk: ${e.message}" }
            state.value = TrackState(result = msg)
            stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
        }
    }

    private suspend fun save(s: TrackState, endMs: Long, minutes: Double, pts: List<Location>): String {
        if (SeizureSafetyPrefs.isRestricted(this, endMs)) return "Walk discarded because an exercise safety restriction became active."
        if (minutes < 2 || s.distanceM < 100) return "Walk too short to save (needs 2 min and 100 m)"
        val speed = s.distanceM / 1000 / (minutes / 60)
        // Steps from Health Connect for the same window
        var steps: Int? = null
        runCatching {
            if (HealthConnectClient.getSdkStatus(this) == HealthConnectClient.SDK_AVAILABLE) {
                val hc = HealthConnectClient.getOrCreate(this)
                if (HealthPermission.getReadPermission(StepsRecord::class) in hc.permissionController.getGrantedPermissions())
                    steps = hc.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL),
                        TimeRangeFilter.between(Instant.ofEpochMilli(s.startMs), Instant.ofEpochMilli(endMs))))[StepsRecord.COUNT_TOTAL]?.toInt()
            }
        }
        var strideNote = ""
        steps?.takeIf { it > 150 }?.let { st ->
            val stride = s.distanceM / st
            if (stride in 0.4..1.6) { Stride.resume(this); Stride.add(this, stride); strideNote = String.format(java.util.Locale.UK, " Stride %.2f m from %d steps.", stride, st) }
        }
        // Climbing from GPS heights: only fixes with a usable height (vertical accuracy within 15 m where the phone says).
        val heights = pts.filter { it.hasAltitude() && (android.os.Build.VERSION.SDK_INT < 26 || !it.hasVerticalAccuracy() || it.verticalAccuracyMeters <= 15f) }
            .map { it.altitude }
        // Can't climb more than a third of the distance walked: anything more is GPS height noise.
        val ascent = Gait.ascent(heights).takeIf { heights.size >= 10 }?.coerceAtMost(s.distanceM / 3)?.takeIf { it >= 5 }
        val route = pts.filterIndexed { i, _ -> i % 3 == 0 }.joinToString(";") { String.format(java.util.Locale.US, "%.5f,%.5f", it.latitude, it.longitude) }
        val start = Instant.ofEpochMilli(s.startMs).atZone(Dates.zone)
        LeanDb.get(this).dao().insertExercise(ExerciseEntity(
            epochDay = start.toLocalDate().toEpochDay(), minuteOfDay = start.hour * 60 + start.minute,
            type = (if (speed >= 8.0) ExerciseType.RUNNING else ExerciseType.WALKING).name, intensity = Gait.intensity(speed).name,
            minutes = minutes, distanceKm = s.distanceM / 1000, countedInSteps = true, source = "Lemy GPS",
            avgSpeedKmh = speed, sessionSteps = steps, route = route, ascentM = ascent, notes = String.format(java.util.Locale.UK, "≈ %.1f MET from pace", Gait.met(speed))))
        runCatching { Stride.recompute(this) }
        return String.format(java.util.Locale.UK, "Saved: %.2f km in %.0f min (%.1f km/h).", s.distanceM / 1000, minutes, speed) + strideNote +
            (ascent?.let { String.format(java.util.Locale.UK, " Climbed about %.0f m.", it) } ?: "")
    }

    override fun onDestroy() { runCatching { client.removeLocationUpdates(callback) }; super.onDestroy() }
}

fun ensureChannel(ctx: Context) {
    val nm = ctx.getSystemService(NotificationManager::class.java)
    if (nm.getNotificationChannel(WalkTrackerService.CHANNEL) == null)
        nm.createNotificationChannel(NotificationChannel(WalkTrackerService.CHANNEL, "Walk tracking", NotificationManager.IMPORTANCE_LOW))

    // Channel IDs are versioned because Android does not allow an app to change
    // the sound of a notification channel after it has been created.
    val audio = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    fun soundChannel(id: String, name: String, sound: Int) {
        if (nm.getNotificationChannel(id) != null) return
        val channel = NotificationChannel(id, name, NotificationManager.IMPORTANCE_DEFAULT)
        channel.setSound(Uri.parse("android.resource://${ctx.packageName}/$sound"), audio)
        nm.createNotificationChannel(channel)
    }
    // Remove channels left over from earlier builds so they don't clutter the app's notification settings.
    (listOf("water", "meals", "sleep", "weight", "calories", "reminders") +
        (1..9).map { "water_v$it" } + listOf("meals_v1", "sleep_v1", "weight_v1", "calories_v1"))
        .forEach { old -> if (nm.getNotificationChannel(old) != null) nm.deleteNotificationChannel(old) }
    soundChannel("water_v10", "Water reminders · pouring water", R.raw.water_pour)
    soundChannel("meals_v2", "Meal reminders · gentle chime", R.raw.meal_chime)
    soundChannel("sleep_v2", "Bedtime · soft wind-down", R.raw.bedtime_soft)
    soundChannel("weight_v2", "Weigh-in · gentle double ding", R.raw.weighin_ding)
    soundChannel("calories_v2", "Calorie nudge · light pop", R.raw.calorie_pop)
}
