package uk.matty77o.leanline.engine

import kotlin.math.pow
import kotlin.math.sqrt

data class WeighIn(val epochDay: Long, val kg: Double)
data class TrendPoint(val epochDay: Long, val actual: Double, val trend: Double)

/** Linear rate of change in kg/day with its standard error. */
data class Rate(val kgPerDay: Double, val seKgPerDay: Double, val n: Int, val spanDays: Long)

object Trend {
    /** One value per day (mean of that day's weigh-ins), oldest first. */
    fun daily(weighIns: List<WeighIn>): List<WeighIn> =
        weighIns.groupBy { it.epochDay }.map { (d, l) -> WeighIn(d, l.map { it.kg }.average()) }.sortedBy { it.epochDay }

    /**
     * Exponentially smoothed trend (10 % per day). Gaps are handled by compounding the smoothing over the missing days,
     * so a week without weighing doesn't make the trend jump.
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
                val a = 1 - (1 - alpha).pow(gap.toDouble())
                trend += a * (w.kg - trend)
            }
            out += TrendPoint(w.epochDay, w.kg, trend)
            prevDay = w.epochDay
        }
        return out
    }

    /** Ordinary least-squares slope of daily weights over the last [windowDays]. */
    fun rate(weighIns: List<WeighIn>, windowDays: Int = 28): Rate? {
        val d = daily(weighIns)
        if (d.size < 3) return null
        val last = d.last().epochDay
        val pts = d.filter { it.epochDay > last - windowDays }
        if (pts.size < 3) return null
        val xs = pts.map { (it.epochDay - pts[0].epochDay).toDouble() }
        val ys = pts.map { it.kg }
        val mx = xs.average(); val my = ys.average()
        val sxx = xs.sumOf { (it - mx) * (it - mx) }
        if (sxx == 0.0) return null
        val slope = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / sxx
        val intercept = my - slope * mx
        val resid = xs.indices.sumOf { val r = ys[it] - (intercept + slope * xs[it]); r * r }
        val se = if (pts.size > 2) sqrt(resid / (pts.size - 2) / sxx) else 0.0
        return Rate(slope, se, pts.size, pts.last().epochDay - pts.first().epochDay)
    }
}
