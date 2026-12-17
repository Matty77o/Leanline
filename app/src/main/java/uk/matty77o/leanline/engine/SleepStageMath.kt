package uk.matty77o.leanline.engine

import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

data class SleepStageTotals(
    val deepMinutes: Int,
    val remMinutes: Int,
    val lightMinutes: Int,
    val awakeMinutes: Int
)

/** Merge overlapping intervals before summing so two apps reporting the same sleep do not inflate stage totals. */
object SleepStageMath {
    fun unionMinutes(intervals: List<Pair<Instant, Instant>>): Int {
        val valid = intervals.filter { it.second.isAfter(it.first) }.sortedBy { it.first }
        if (valid.isEmpty()) return 0
        var start = valid.first().first
        var end = valid.first().second
        var total = 0L
        for ((nextStart, nextEnd) in valid.drop(1)) {
            if (!nextStart.isAfter(end)) {
                if (nextEnd.isAfter(end)) end = nextEnd
            } else {
                total += Duration.between(start, end).toMinutes()
                start = nextStart
                end = nextEnd
            }
        }
        total += Duration.between(start, end).toMinutes()
        return total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /** Keep the reported stage breakdown within the merged session duration. */
    fun bounded(
        deep: List<Pair<Instant, Instant>>,
        rem: List<Pair<Instant, Instant>>,
        light: List<Pair<Instant, Instant>>,
        awake: List<Pair<Instant, Instant>>,
        sessionMinutes: Int
    ): SleepStageTotals {
        val raw = listOf(unionMinutes(deep), unionMinutes(rem), unionMinutes(light), unionMinutes(awake))
        val sum = raw.sum()
        if (sum <= sessionMinutes || sum == 0 || sessionMinutes <= 0) {
            return SleepStageTotals(raw[0], raw[1], raw[2], raw[3])
        }
        val factor = sessionMinutes.toDouble() / sum
        val scaled = raw.map { (it * factor).roundToInt() }
        return SleepStageTotals(scaled[0], scaled[1], scaled[2], scaled[3])
    }
}
