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
        val request = GeofencingRequest.Builder().setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofence(geofence).build()
        LocationServices.getGeofencingClient(ctx).addGeofences(request, geofencePendingIntent(ctx))
        val transitions = listOf(
            ActivityTransition.Builder().setActivityType(DetectedActivity.WALKING).setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build(),
            ActivityTransition.Builder().setActivityType(DetectedActivity.ON_FOOT).setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build(),
            ActivityTransition.Builder().setActivityType(DetectedActivity.STILL).setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build()
        )
        ActivityRecognition.getClient(ctx).requestActivityTransitionUpdates(
            ActivityTransitionRequest(transitions), activityPendingIntent(ctx))
        } catch (_: SecurityException) {
            // A permission was revoked between the check and the call; detection simply stays off.
        }
    }

    /** Turn detection off properly: stop the geofence and activity updates, not just the setting. */
    fun disable(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, false).apply()
        runCatching { LocationServices.getGeofencingClient(ctx).removeGeofences(geofencePendingIntent(ctx)) }
        runCatching { ActivityRecognition.getClient(ctx).removeActivityTransitionUpdates(activityPendingIntent(ctx)) }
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

    internal fun onGeofence(ctx: Context, event: GeofencingEvent) {
        if (event.hasError()) return
        event.triggeringGeofences?.forEach { fence ->
            if (fence.requestId != "leanline_home") return@forEach
            when (event.geofenceTransition) {
                Geofence.GEOFENCE_TRANSITION_EXIT -> ctx.getSharedPreferences(PREFS, 0).edit().putBoolean(AWAY, true).apply()
                Geofence.GEOFENCE_TRANSITION_ENTER -> {
                    ctx.getSharedPreferences(PREFS, 0).edit().putBoolean(AWAY, false).apply()
                    if (WalkTrackerService.state.value.running && ctx.getSharedPreferences(PREFS, 0).getBoolean("auto_started", false))
                        WalkTrackerService.stop(ctx)
                }
            }
        }
    }

    internal fun onActivity(ctx: Context, intent: Intent) {
        if (!enabled(ctx)) return
        // No auto walks on feast days, breaks or after a seizure
        if (uk.matty77o.leanline.data.ExerciseGate.blocked(ctx)) return
        val result = ActivityTransitionResult.extractResult(intent) ?: return
        for (event in result.transitionEvents) {
            val p = ctx.getSharedPreferences(PREFS, 0)
            when {
                event.activityType == DetectedActivity.STILL &&
                    event.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER -> {
                    if (p.getBoolean("auto_started", false) && WalkTrackerService.state.value.running) {
                        WalkTrackerService.stop(ctx)
                        p.edit().putBoolean("auto_started", false).apply()
                    }
                }
                (event.activityType == DetectedActivity.WALKING || event.activityType == DetectedActivity.ON_FOOT) &&
                    event.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER &&
                    p.getBoolean(AWAY, false) && !WalkTrackerService.state.value.running -> {
                    // Android can refuse a background service start; never crash the receiver over it.
                    if (runCatching { WalkTrackerService.start(ctx) }.isSuccess)
                        p.edit().putBoolean("auto_started", true).apply()
                }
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
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> AutoWalkDetection.register(context)
        }
    }
}
