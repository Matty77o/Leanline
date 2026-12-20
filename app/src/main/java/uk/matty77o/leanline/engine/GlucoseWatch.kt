package uk.matty77o.leanline.engine

import kotlin.math.abs

/**
 * Glucose from the CamAPS FX ongoing notification, and how fast it's moving. Information only: Leanline never
 * decides treatment. When it's falling, it shows the hypo plan you entered from your diabetes team.
 */
object GlucoseWatch {
    data class Reading(val mmol: Double, val arrow: String?)

    // A decimal like 6.2 that isn't insulin (U), a percentage, grams or hours.
    private val NUM = Regex("""(?<![\d.])(\d{1,2}[.,]\d)(?![\d])(?!\s*(?:u\b|units?\b|%|g\b|h\b|hrs?\b))""", RegexOption.IGNORE_CASE)
    private val MMOL = Regex("""(?<![\d.])(\d{1,2}[.,]\d)\s*mmol""", RegexOption.IGNORE_CASE)
    private val MGDL = Regex("""(?<![\d.])(\d{2,3})\s*mg/dl""", RegexOption.IGNORE_CASE)
    private val ARROWS = mapOf(
        "⇈" to "DoubleUp", "↑↑" to "DoubleUp", "↑" to "SingleUp", "↗" to "FortyFiveUp", "→" to "Flat",
        "↘" to "FortyFiveDown", "↓↓" to "DoubleDown", "⇊" to "DoubleDown", "↓" to "SingleDown")

    /** Picks the glucose value (mmol/L, or mg/dL converted) and arrow out of the notification's title and text. */
    fun parse(vararg parts: String?): Reading? {
        val text = parts.filterNotNull().joinToString(" ")
        val mmol = MMOL.find(text)?.groupValues?.get(1)?.replace(',', '.')?.toDouble()?.takeIf { it in 1.0..33.3 }
            ?: NUM.findAll(text).map { it.groupValues[1].replace(',', '.').toDouble() }.firstOrNull { it in 1.0..33.3 }
            ?: MGDL.find(text)?.groupValues?.get(1)?.toDouble()?.let { it / 18.018 }?.takeIf { it in 1.0..33.3 }
            ?: return null
        val arrow = ARROWS.entries.firstOrNull { text.contains(it.key) }?.value
            ?: when {
                Regex("(?i)rising quickly|rapidly rising").containsMatchIn(text) -> "DoubleUp"
                Regex("(?i)falling quickly|rapidly falling").containsMatchIn(text) -> "DoubleDown"
                Regex("(?i)\\brising\\b").containsMatchIn(text) -> "SingleUp"
                Regex("(?i)\\bfalling\\b").containsMatchIn(text) -> "SingleDown"
                Regex("(?i)\\bstable|steady\\b").containsMatchIn(text) -> "Flat"
                else -> null
            }
        return Reading(Math.round(mmol * 10) / 10.0, arrow)
    }

    data class Trend(val now: Double, val perMin: Double, val minutesTo4: Int?, val falling: Boolean, val fast: Boolean)

    /** Rate of change from the last ~20 minutes of readings (time ms to mmol/L), newest last. */
    fun trend(readings: List<Pair<Long, Double>>): Trend? {
        val r = readings.sortedBy { it.first }
        if (r.size < 2) return null
        val last = r.last()
        val window = r.filter { last.first - it.first <= 25 * 60_000L }
        if (window.size < 2 || last.first - window.first().first < 8 * 60_000L) return null
        // Least-squares slope, per minute
        val t0 = window.first().first
        val xs = window.map { (it.first - t0) / 60_000.0 }; val ys = window.map { it.second }
        val mx = xs.average(); val my = ys.average()
        val den = xs.sumOf { (it - mx) * (it - mx) }
        if (den == 0.0) return null
        val slope = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / den
        val falling = slope <= -0.03
        val to4 = if (falling && last.second > 4.0) ((last.second - 4.0) / -slope).toInt() else null
        return Trend(last.second, slope, to4, falling, slope <= -0.1)
    }

    /** Your own plan, typed in from your diabetes team. Leanline only shows it back; it never invents amounts. */
    data class HypoPlan(val fast: String, val slow: String)

    /**
     * What Lemy says when sugar is dropping, or null if there's nothing to say. [carbsLast2h] is carbs you logged
     * in the last two hours, which may still be coming through.
     */
    fun fallingMessage(t: Trend, carbsLast2h: Double, plan: HypoPlan?): String? {
        if (!t.falling) return null
        val near = t.now < 5.0 || (t.minutesTo4 != null && t.minutesTo4 <= 30)
        if (!near && !t.fast) return null
        val rate = String.format(java.util.Locale.UK, "%.1f", abs(t.perMin) * 10)
        val sb = StringBuilder("Sugar ${String.format(java.util.Locale.UK, "%.1f", t.now)} and dropping about $rate mmol/L every 10 minutes")
        t.minutesTo4?.let { sb.append(if (it <= 2) " (it could reach 4.0 any minute)" else " (about $it min to 4.0 at this rate)") }
        sb.append(". ")
        if (carbsLast2h >= 10) sb.append("You logged ${carbsLast2h.toInt()} g carbs in the last 2 hours, which may still be coming through. ")
        if (plan != null && (plan.fast.isNotBlank() || plan.slow.isNotBlank())) {
            val which = if (t.fast || t.now < 4.5) plan.fast.ifBlank { plan.slow } else plan.slow.ifBlank { plan.fast }
            sb.append("Your plan says: ").append(which).append(".")
        } else sb.append("Follow the hypo plan from your diabetes team.")
        return sb.toString()
    }
}
