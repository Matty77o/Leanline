package uk.matty77o.leanline.engine

/** Hours as hours and minutes: 4.3 → "4h 18m" (short) or "4 hours 18 minutes" (long). */
object Hm {
    fun of(hours: Double, long: Boolean = false): String {
        val total = Math.round(hours * 60).toInt().coerceAtLeast(0)
        val h = total / 60; val m = total % 60
        if (!long) return if (h == 0) "${m}m" else if (m == 0) "${h}h" else "${h}h ${m}m"
        val hs = if (h == 1) "1 hour" else "$h hours"
        val ms = if (m == 1) "1 minute" else "$m minutes"
        return if (h == 0) ms else if (m == 0) hs else "$hs $ms"
    }
}
