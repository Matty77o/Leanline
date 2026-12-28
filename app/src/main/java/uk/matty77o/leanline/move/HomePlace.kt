package uk.matty77o.leanline.move

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import uk.matty77o.leanline.track.AutoWalkDetection
import kotlin.coroutines.resume

/**
 * "Only at home": the exercise lock and the hourly 100-steps alarm only go off at home. Uses the home you've
 * already saved on the GPS walk page (kept on this phone only) and its home-zone geofence; when that can't say,
 * a quick check of the phone's last known location. If the phone can't tell where it is, it assumes you're at home,
 * so nothing silently stops working.
 */
object HomePlace {
    private fun p(ctx: Context) = ctx.getSharedPreferences("home_place", Context.MODE_PRIVATE)
    fun isSet(ctx: Context) = AutoWalkDetection.hasHome(ctx)
    fun enabled(ctx: Context) = p(ctx).getBoolean("on", false) && isSet(ctx)
    fun setEnabled(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("on", on).apply()

    fun hasLocation(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun hasBackground(ctx: Context) = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun home(ctx: Context) = AutoWalkDetection.home(ctx)?.let { (lat, lng) -> Location("home").apply { latitude = lat; longitude = lng } }

    @SuppressLint("MissingPermission")
    private fun lastKnown(ctx: Context, maxAgeMs: Long): Location? {
        if (!hasLocation(ctx)) return null
        val lm = ctx.getSystemService(LocationManager::class.java)
        return runCatching { lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) } }.getOrDefault(emptyList())
            .filter { System.currentTimeMillis() - it.time <= maxAgeMs }.maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    private suspend fun current(ctx: Context, timeoutMs: Long): Location? {
        if (!hasLocation(ctx) || Build.VERSION.SDK_INT < 30) return null
        val lm = ctx.getSystemService(LocationManager::class.java)
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) } ?: return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont -> runCatching { lm.getCurrentLocation(provider, null, ctx.mainExecutor) { cont.resume(it) } }.onFailure { cont.resume(null) } }
        }
    }

    private fun away(loc: Location?, home: Location?) =
        if (loc == null || home == null) null else loc.distanceTo(home) > AutoWalkDetection.HOME_ZONE_M + 100f + minOf(loc.accuracy, 200f)

    /** Walk tracking: where the phone actually is right now, whether or not "only at home" is on. Null if it can't tell. */
    suspend fun awayNowRaw(ctx: Context): Boolean? = away(lastKnown(ctx, 3 * 60_000L) ?: current(ctx, 12_000), home(ctx))

    /** Quick check (no waiting): a recent location if there is one, otherwise what the home geofence last said. */
    fun awayNow(ctx: Context): Boolean {
        if (!enabled(ctx)) return false
        return away(lastKnown(ctx, 20 * 60_000L), home(ctx)) ?: (AutoWalkDetection.enabled(ctx) && AutoWalkDetection.awayFlag(ctx))
    }

    /** Fuller check that can ask for a fresh location (used by the hourly 100-steps check). */
    suspend fun awayChecked(ctx: Context): Boolean {
        if (!enabled(ctx)) return false
        val loc = lastKnown(ctx, 15 * 60_000L) ?: current(ctx, 10_000)
        return away(loc, home(ctx)) ?: (AutoWalkDetection.enabled(ctx) && AutoWalkDetection.awayFlag(ctx))
    }
}
