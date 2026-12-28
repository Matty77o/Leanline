package uk.matty77o.leanline.track

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.DetectedActivity
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch

/**
 * On-device home geofence + activity transitions. The home coordinates never leave
 * SharedPreferences and are not part of the public source repository.
 */
object AutoWalkDetection {
    private const val PREFS = "private_walk_detection"
    private const val LAT = "home_lat"
    private const val LNG = "home_lng"
    private const val ENABLED = "enabled"
    private const val AWAY = "away_from_home"
    private const val GEOFENCE_ACTION = "uk.matty77o.leanline.AUTO_WALK_GEOFENCE"
    private const val ACTIVITY_ACTION = "uk.matty77o.leanline.AUTO_WALK_ACTIVITY"
    private const val HOME_RADIUS_M = 150f

    fun hasHome(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(LAT)
    /** Where home is (saved on the GPS walk page), or null. */
    fun home(ctx: Context): Pair<Double, Double>? = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).takeIf { it.contains(LAT) }
        ?.let { it.getFloat(LAT, 0f).toDouble() to it.getFloat(LNG, 0f).toDouble() }
    /** What the home geofence last said: true after leaving the home zone, false after coming back. */
    fun awayFlag(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(AWAY, false)
    const val HOME_ZONE_M = 150f
    fun enabled(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ENABLED, false)

    fun saveHomeAndEnable(ctx: Context, latitude: Double, longitude: Double) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat(LAT, latitude.toFloat()).putFloat(LNG, longitude.toFloat())
            .putBoolean(ENABLED, true).putBoolean(AWAY, false).apply()
        register(ctx)
    }

    fun register(ctx: Context) {
        if (!enabled(ctx)) return
        val fine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val background = Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        val activity = Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        if (!fine || !background || !activity) return
        try {

        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lat = p.getFloat(LAT, 0f).toDouble()
        val lng = p.getFloat(LNG, 0f).toDouble()
        val geofence = Geofence.Builder().setRequestId("leanline_home")
            .setCircularRegion(lat, lng, HOME_RADIUS_M)
            .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
            .setLoiteringDelay(60_000).setExpirationDuration(Geofence.NEVER_EXPIRE).build()
        // Ask for the starting state either way, so "away" is right even if you set this up while out.
        val request = GeofencingRequest.Builder().setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER or GeofencingRequest.INITIAL_TRIGGER_EXIT)
            .addGeofence(geofence).build()
        LocationServices.getGeofencingClient(ctx).addGeofences(request, geofencePendingIntent(ctx))
        val transitions = listOf(
            ActivityTransition.Builder().setActivityType(DetectedActivity.WALKING).setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build(),
            ActivityTransition.Builder().setActivityType(DetectedActivity.ON_FOOT).setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build(),
            ActivityTransition.Builder().setActivityType(DetectedActivity.STILL).setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build(),
            // Buses, cars and bikes: so a ride out of the home zone isn't mistaken for a walk.
            ActivityTransition.Builder().setActivityType(DetectedActivity.IN_VEHICLE).setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build(),
            ActivityTransition.Builder().setActivityType(DetectedActivity.ON_BICYCLE).setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build()
        )
        ActivityRecognition.getClient(ctx).requestActivityTransitionUpdates(
            ActivityTransitionRequest(transitions), activityPendingIntent(ctx))
        WalkWatchService.start(ctx)
        } catch (_: SecurityException) {
            // A permission was revoked between the check and the call; detection simply stays off.
        }
    }

    /** Switch it back on (Battery and background), using the home already saved. False if home or a permission is missing. */
    fun turnOn(ctx: Context): Boolean {
        if (!hasHome(ctx) || missingStep(ctx) != null) return false
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, true).apply()
        register(ctx); return true
    }

    /** Turn detection off properly: stop the geofence and activity updates, not just the setting. */
    fun disable(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, false).apply()
        runCatching { LocationServices.getGeofencingClient(ctx).removeGeofences(geofencePendingIntent(ctx)) }
        runCatching { ActivityRecognition.getClient(ctx).removeActivityTransitionUpdates(activityPendingIntent(ctx)) }
        WalkWatchService.stop(ctx)
    }

    /** What's still missing for automatic detection, in the order Android requires them to be asked for. */
    fun missingStep(ctx: Context): String? {
        fun has(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
        return when {
            !has(Manifest.permission.ACCESS_FINE_LOCATION) -> Manifest.permission.ACCESS_FINE_LOCATION
            Build.VERSION.SDK_INT >= 29 && !has(Manifest.permission.ACTIVITY_RECOGNITION) -> Manifest.permission.ACTIVITY_RECOGNITION
            Build.VERSION.SDK_INT >= 29 && !has(Manifest.permission.ACCESS_BACKGROUND_LOCATION) -> Manifest.permission.ACCESS_BACKGROUND_LOCATION
            else -> null
        }
    }

    private fun geofencePendingIntent(ctx: Context) = PendingIntent.getBroadcast(ctx, 710,
        Intent(ctx, AutoWalkReceiver::class.java).setAction(GEOFENCE_ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)

    private fun activityPendingIntent(ctx: Context) = PendingIntent.getBroadcast(ctx, 711,
        Intent(ctx, AutoWalkReceiver::class.java).setAction(ACTIVITY_ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)

    private const val MOVING = "moving"   // last thing the phone noticed: walk, still, vehicle or bike

    /**
     * Start the walk once both are true, whichever happens second: you're out of the home zone, and the phone last
     * saw you walking. (Most walks start at the front door, so "walking" usually comes before "left home".)
     */
    private fun tryStart(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, 0)
        if (!enabled(ctx) || !p.getBoolean(AWAY, false) || p.getString(MOVING, null) != "walk") return
        if (WalkTrackerService.state.value.running || uk.matty77o.leanline.data.ExerciseGate.blocked(ctx)) return
        // Android can refuse to start tracking from the background: then a tap on a notification starts it instead.
        if (runCatching { WalkTrackerService.start(ctx) }.isSuccess) p.edit().putBoolean("auto_started", true).apply()
        else askToTrack(ctx)
    }

    private fun askToTrack(ctx: Context) {
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(ctx, 712, Intent(ctx, uk.matty77o.leanline.MainActivity::class.java).putExtra("open", "track")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        nm.notify(7120, androidx.core.app.NotificationCompat.Builder(ctx, WalkTrackerService.CHANNEL).setSmallIcon(uk.matty77o.leanline.R.drawable.ic_stat_lemy)
            .setContentTitle("Out for a walk?").setContentText("Tap and ${uk.matty77o.leanline.lemy.LemyName.value} will track it.")
            .setContentIntent(open).setAutoCancel(true).setTimeoutAfter(20 * 60_000L).build())
    }

    private const val CHECKS = "checks"
    private const val CHECK_ACTION = "uk.matty77o.leanline.AUTO_WALK_CHECK"
    private const val MAX_CHECKS = 10   // about 20 minutes of walking

    private fun checkIntent(ctx: Context) = PendingIntent.getBroadcast(ctx, 713,
        Intent(ctx, AutoWalkReceiver::class.java).setAction(CHECK_ACTION), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun scheduleCheck(ctx: Context, inMs: Long) {
        val am = ctx.getSystemService(android.app.AlarmManager::class.java)
        am.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, android.os.SystemClock.elapsedRealtime() + inMs, checkIntent(ctx))
    }
    private fun cancelCheck(ctx: Context) = ctx.getSystemService(android.app.AlarmManager::class.java).cancel(checkIntent(ctx))

    /** One location check while you're walking: away from home → start; still near home → look again in 2 minutes. */
    internal suspend fun check(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, 0)
        if (!enabled(ctx) || p.getString(MOVING, null) != "walk" || WalkTrackerService.state.value.running) return
        val away = runCatching { uk.matty77o.leanline.move.HomePlace.awayNowRaw(ctx) }.getOrNull()
        if (away == true) { p.edit().putBoolean(AWAY, true).apply(); tryStart(ctx); return }
        if (away == false) p.edit().putBoolean(AWAY, false).apply()
        val n = p.getInt(CHECKS, 0) + 1
        p.edit().putInt(CHECKS, n).apply()
        if (n < MAX_CHECKS) scheduleCheck(ctx, 2 * 60_000L)
    }

    private fun stopAuto(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, 0)
        if (p.getBoolean("auto_started", false) && WalkTrackerService.state.value.running) WalkTrackerService.stop(ctx)
        p.edit().putBoolean("auto_started", false).apply()
    }

    internal fun onGeofence(ctx: Context, event: GeofencingEvent) {
        if (event.hasError()) return
        event.triggeringGeofences?.forEach { fence ->
            if (fence.requestId != "leanline_home") return@forEach
            when (event.geofenceTransition) {
                Geofence.GEOFENCE_TRANSITION_EXIT -> {
                    ctx.getSharedPreferences(PREFS, 0).edit().putBoolean(AWAY, true).apply()
                    tryStart(ctx)
                }
                Geofence.GEOFENCE_TRANSITION_ENTER -> {
                    ctx.getSharedPreferences(PREFS, 0).edit().putBoolean(AWAY, false).apply()
                    stopAuto(ctx)
                    ctx.getSystemService(android.app.NotificationManager::class.java).cancel(7120)
                }
            }
        }
    }

    internal fun onActivity(ctx: Context, intent: Intent) {
        if (!enabled(ctx)) return
        val result = ActivityTransitionResult.extractResult(intent) ?: return
        val p = ctx.getSharedPreferences(PREFS, 0)
        for (event in result.transitionEvents) {
            if (event.transitionType != ActivityTransition.ACTIVITY_TRANSITION_ENTER) continue
            when (event.activityType) {
                DetectedActivity.WALKING, DetectedActivity.ON_FOOT -> {
                    p.edit().putString(MOVING, "walk").putInt(CHECKS, 0).apply()
                    tryStart(ctx)
                    // Like the exercise lock: look at where the phone really is, every couple of minutes while you're walking.
                    if (!WalkTrackerService.state.value.running) scheduleCheck(ctx, 30_000L)
                }
                DetectedActivity.STILL -> { p.edit().putString(MOVING, "still").apply(); cancelCheck(ctx); stopAuto(ctx) }
                DetectedActivity.IN_VEHICLE -> { p.edit().putString(MOVING, "vehicle").apply(); cancelCheck(ctx); stopAuto(ctx) }
                DetectedActivity.ON_BICYCLE -> { p.edit().putString(MOVING, "bike").apply(); cancelCheck(ctx); stopAuto(ctx) }
            }
        }
    }
}

class AutoWalkReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            "uk.matty77o.leanline.AUTO_WALK_GEOFENCE" -> {
                val event = GeofencingEvent.fromIntent(intent) ?: return
                AutoWalkDetection.onGeofence(context, event)
            }
            "uk.matty77o.leanline.AUTO_WALK_ACTIVITY" -> AutoWalkDetection.onActivity(context, intent)
            "uk.matty77o.leanline.AUTO_WALK_CHECK" -> {
                val done = goAsync()
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    try { AutoWalkDetection.check(context) } finally { done.finish() }
                }
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> AutoWalkDetection.register(context)
        }
    }
}
