package uk.matty77o.leanline.net

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Weather from Open-Meteo (open-meteo.com: free for non-commercial use, no key, data under CC BY 4.0). Off until you
 * switch it on and type a town. Only that town's rough position (rounded to about 10 km) is sent, never your GPS.
 * Daily highs and hours of rain are kept on the phone to learn how the weather changes your steps.
 */
object Weather {
    data class Place(val name: String, val lat: Double, val lon: Double)
    data class Day(val epochDay: Long, val maxC: Double, val rainHours: Double)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("weather", Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = prefs(ctx).getBoolean("on", false)
    fun place(ctx: Context): Place? = prefs(ctx).run {
        val n = getString("name", null) ?: return null
        Place(n, getFloat("lat", 0f).toDouble(), getFloat("lon", 0f).toDouble())
    }
    fun turnOff(ctx: Context) { prefs(ctx).edit().clear().apply() }

    private fun get(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", OpenFoodFacts.USER_AGENT)
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        try {
            if (c.responseCode != 200) throw IllegalStateException("Weather service answered ${c.responseCode}")
            return JSONObject(c.inputStream.bufferedReader().readText())
        } finally { c.disconnect() }
    }

    /** Finds a UK town and switches weather on (rounded to 0.1°, about 10 km). */
    fun setTown(ctx: Context, town: String): Place {
        val j = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&countryCode=GB&name=" + URLEncoder.encode(town.trim(), "UTF-8"))
        val r = j.optJSONArray("results")?.optJSONObject(0) ?: throw IllegalArgumentException("Couldn't find \"$town\" in the UK. Try the nearest town.")
        val p = Place(r.getString("name") + (r.optString("admin1").takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""),
            Math.round(r.getDouble("latitude") * 10) / 10.0, Math.round(r.getDouble("longitude") * 10) / 10.0)
        prefs(ctx).edit().putBoolean("on", true).putString("name", p.name).putFloat("lat", p.lat.toFloat()).putFloat("lon", p.lon.toFloat())
            .remove("fetchedAt").apply()
        refresh(ctx, force = true)
        return p
    }

    /** The last 92 days and the next 2, at most every 3 hours. Quietly does nothing when off or offline. */
    fun refresh(ctx: Context, force: Boolean = false) {
        if (!enabled(ctx)) return
        val p = place(ctx) ?: return
        val at = prefs(ctx).getLong("fetchedAt", 0)
        if (!force && System.currentTimeMillis() - at < 3 * 3_600_000L) return
        val j = get("https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}" +
            "&daily=temperature_2m_max,precipitation_hours&past_days=92&forecast_days=2&timezone=Europe%2FLondon")
        val d = j.getJSONObject("daily")
        val t = d.getJSONArray("time"); val mx = d.getJSONArray("temperature_2m_max"); val rh = d.getJSONArray("precipitation_hours")
        val keep = JSONObject(prefs(ctx).getString("days", "{}") ?: "{}")
        for (i in 0 until t.length()) {
            if (mx.isNull(i) || rh.isNull(i)) continue
            keep.put(java.time.LocalDate.parse(t.getString(i)).toEpochDay().toString(), JSONObject().put("max", mx.getDouble(i)).put("rain", rh.getDouble(i)))
        }
        prefs(ctx).edit().putString("days", keep.toString()).putLong("fetchedAt", System.currentTimeMillis()).apply()
    }

    /** Stored days (past and the next two). */
    fun days(ctx: Context): Map<Long, Day> {
        if (!enabled(ctx)) return emptyMap()
        val j = runCatching { JSONObject(prefs(ctx).getString("days", "{}") ?: "{}") }.getOrNull() ?: return emptyMap()
        return j.keys().asSequence().mapNotNull { k -> val o = j.optJSONObject(k) ?: return@mapNotNull null
            k.toLongOrNull()?.let { it to Day(it, o.optDouble("max"), o.optDouble("rain")) } }.toMap()
    }
}
