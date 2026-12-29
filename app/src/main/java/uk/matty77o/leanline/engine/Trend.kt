package uk.matty77o.leanline.engine

import kotlin.math.pow
import kotlin.math.sqrt

/** [weight] below 1 means a less reliable reading (e.g. taken after eating), which moves the trend less. */
data class WeighIn(val epochDay: Long, val kg: Double, val weight: Double = 1.0)
data class TrendPoint(val epochDay: Long, val actual: Double, val trend: Double)

/** Linear rate of change in kg/day with its standard error. */
data class Rate(val kgPerDay: Double, val seKgPerDay: Double, val n: Int, val spanDays: Long)

object Trend {
    /** One value per day (mean of that day's weigh-ins), oldest first. */
    fun daily(weighIns: List<WeighIn>): List<WeighIn> =
        weighIns.groupBy { it.epochDay }.map { (d, l) ->
            // Prefer the day's reliable readings when there are any.
            val use = l.filter { it.weight >= 1.0 }.ifEmpty { l }
            WeighIn(d, use.map { it.kg }.average(), use.maxOf { it.weight })
        }.sortedBy { it.epochDay }

    /**
     * Exponentially smoothed trend (10% per day). Gaps are handled by compounding the smoothing over the missing days,
     * so a week without weighing doesn't make the trend jump. For the first few weigh-ins it warms up as a running
     * average, so it isn't stuck on the very first reading, and less reliable readings count for half.
     */
    fun smooth(weighIns: List<WeighIn>, alpha: Double = 0.1): List<TrendPoint> {
        val d = daily(weighIns)
        if (d.isEmpty()) return emptyList()
        val out = ArrayList<TrendPoint>(d.size)
        var trend = d[0].kg
        var prevDay = d[0].epochDay
        for ((i, w) in d.withIndex()) {
            if (i > 0) {
                val gap = (w.epochDay - prevDay).coerceAtLeast(1)
                val a = maxOf(1 - (1 - alpha).pow(gap.toDouble()), 1.0 / (i + 1)) * w.weight.coerceIn(0.0, 1.0)
                trend += a * (w.kg - trend)
            }
            out += TrendPoint(w.epochDay, w.kg, trend)
            prevDay = w.epochDay
        }
        return out
    }

    /**
     * Least-squares slope of daily weights over the last [windowDays]. Less reliable readings (after eating, dressed)
     * count for less, the same way they do in the trend, so one weigh-in after a big dinner can't tilt the rate.
     */
    fun rate(weighIns: List<WeighIn>, windowDays: Int = 28): Rate? {
        val d = daily(weighIns)
        if (d.size < 3) return null
        val last = d.last().epochDay
        val pts = d.filter { it.epochDay > last - windowDays }
        if (pts.size < 3) return null
        val xs = pts.map { (it.epochDay - pts[0].epochDay).toDouble() }
        val ys = pts.map { it.kg }
        val ws = pts.map { it.weight.coerceIn(0.1, 1.0) }
        val sw = ws.sum()
        val mx = xs.indices.sumOf { ws[it] * xs[it] } / sw
        val my = xs.indices.sumOf { ws[it] * ys[it] } / sw
        val sxx = xs.indices.sumOf { ws[it] * (xs[it] - mx) * (xs[it] - mx) }
        if (sxx == 0.0) return null
        val slope = xs.indices.sumOf { ws[it] * (xs[it] - mx) * (ys[it] - my) } / sxx
        val intercept = my - slope * mx
        val resid = xs.indices.sumOf { val r = ys[it] - (intercept + slope * xs[it]); ws[it] * r * r }
        // Weighted standard error, scaled so equal weights give the ordinary formula.
        val se = sqrt(resid / sw * pts.size / (pts.size - 2) / (sxx / sw * pts.size))
        return Rate(slope, se, pts.size, pts.last().epochDay - pts.first().epochDay)
    }
}
