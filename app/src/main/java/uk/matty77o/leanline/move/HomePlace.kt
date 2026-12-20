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
import kotlin.coroutines.resume

/**
 * "Only at home": the exercise lock and the hourly 100-steps alarm only go off near home. Home is a point you save
 * while you're there; it's kept on this phone only and never sent anywhere. If the phone can't tell where it is,
 * it assumes you're at home, so nothing silently stops working.
 */
object HomePlace {
    const val RADIUS_M = 250f
    private fun p(ctx: Context) = ctx.getSharedPreferences("home_place", Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = p(ctx).getBoolean("on", false) && p(ctx).contains("lat")
    fun setEnabled(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("on", on).apply()
    fun isSet(ctx: Context) = p(ctx).contains("lat")
    private fun home(ctx: Context) = if (!isSet(ctx)) null else Location("home").apply {
        latitude = p(ctx).getFloat("lat", 0f).toDouble(); longitude = p(ctx).getFloat("lng", 0f).toDouble() }

    fun hasLocation(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun hasBackground(ctx: Context) = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Saves where the phone is right now as home. Returns false if no location could be found. */
    suspend fun setHere(ctx: Context): Boolean {
        val loc = current(ctx, 15_000) ?: lastKnown(ctx, 10 * 60_000L) ?: return false
        p(ctx).edit().putFloat("lat", loc.latitude.toFloat()).putFloat("lng", loc.longitude.toFloat()).putBoolean("on", true).apply()
        return true
    }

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
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) } ?: return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont -> runCatching { lm.getCurrentLocation(provider, null, ctx.mainExecutor) { cont.resume(it) } }.onFailure { cont.resume(null) } }
        }
    }

    private fun away(loc: Location?, home: Location?) = if (loc == null || home == null) null else loc.distanceTo(home) > RADIUS_M + minOf(loc.accuracy, 200f)

    /** Quick check from the last known location (no waiting). True only when clearly away from home. */
    fun awayNow(ctx: Context): Boolean = enabled(ctx) && away(lastKnown(ctx, 30 * 60_000L), home(ctx)) == true

    /** Fuller check that can ask for a fresh location (used by the hourly 100-steps check). */
    suspend fun awayChecked(ctx: Context): Boolean {
        if (!enabled(ctx)) return false
        val loc = lastKnown(ctx, 15 * 60_000L) ?: current(ctx, 10_000)
        return away(loc, home(ctx)) == true
    }
}
