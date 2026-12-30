package uk.matty77o.leanline.engine

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * More of Lemy's on-device learning (see [Learn]): your own data, statistics on the phone, nothing sent anywhere.
 * Each one stays quiet until it has enough of your data, and only speaks up when the pattern is clear.
 */
object Learned {
    private fun median(v: List<Double>): Double { val s = v.sorted(); return if (s.isEmpty()) 0.0 else if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2 }
    private fun decay(age: Double, half: Double) = exp(-ln(2.0) * age.coerceAtLeast(0.0) / half)

    // ------------------------------------------------------------ 1. missed-log spotter
    data class DayLog(val epochDay: Long, val kcal: Double, val meals: Set<String>, val lastMinute: Int)
    data class Missed(val epochDay: Long, val missingMeals: List<String>, val kcal: Double, val usualKcal: Double) {
        val looksIncomplete get() = missingMeals.isNotEmpty() || kcal < usualKcal * 0.6
    }

    /**
     * What a normal logged day looks like for you (last 8 weeks): which meals you nearly always log (on 70%+ of days)
     * and your median calories. A finished day missing one of those meals, or under 60% of your usual calories, is
     * flagged as possibly incomplete. Needs 14 logged days.
     */
    fun missed(history: List<DayLog>, day: DayLog, dayFinished: Boolean, nowMinute: Int = 1440, mealEnds: Map<String, Int> = MEAL_ENDS): Missed? {
        val past = history.filter { it.epochDay < day.epochDay && it.epochDay >= day.epochDay - 56 && it.kcal > 0 }
        if (past.size < 14) return null
        val usualMeals = past.flatMap { it.meals }.groupingBy { it }.eachCount().filter { it.value >= past.size * 0.7 }.keys
        val usual = median(past.map { it.kcal })
        val due = usualMeals.filter { dayFinished || nowMinute > (mealEnds[it] ?: 1440) }
        val missing = due.filter { it !in day.meals }
        val m = Missed(day.epochDay, missing, day.kcal, usual)
        return if (dayFinished || missing.isNotEmpty()) m else null
    }
    val MEAL_ENDS = mapOf("BREAKFAST" to 11 * 60, "LUNCH" to 15 * 60, "DINNER" to 21 * 60 + 30, "SNACKS" to 24 * 60)

    /** Days that look incomplete: left out when learning your real calorie burn, so missed logs can't skew it. */
    fun incompleteDays(history: List<DayLog>): Set<Long> =
        history.mapNotNull { d -> missed(history, d, true)?.takeIf { it.looksIncomplete }?.epochDay }.toSet()

    // ------------------------------------------------------------ 2. weigh-in water effects
    data class WeighDay(val epochDay: Long, val residualKg: Double, val saltG: Double, val carbsG: Double, val lateKcal: Double, val weekend: Boolean)
    data class WaterModel(val perSaltG: Double, val perCarbs100g: Double, val perLate500: Double, val weekend: Double, val n: Int, val rmse: Double) {
        fun predict(saltDev: Double, carbsDev: Double, lateKcal: Double, weekend: Boolean) =
            perSaltG * saltDev + perCarbs100g * carbsDev / 100 + perLate500 * lateKcal / 500 + if (weekend) this.weekend else 0.0
    }

    /**
     * How your scale reading moves away from your trend after salty, carby or late-eating days (the day before the
     * weigh-in), learned with ridge regression. Salt and carbs are compared with your own average. Needs 20 weigh-ins.
     */
    fun waterModel(days: List<WeighDay>): WaterModel? {
        if (days.size < 20) return null
        val ms = days.map { it.saltG }.average(); val mc = days.map { it.carbsG }.average()
        val x = days.map { doubleArrayOf(it.saltG - ms, (it.carbsG - mc) / 100, it.lateKcal / 500, if (it.weekend) 1.0 else 0.0) }
        val y = days.map { it.residualKg }
        val w = ridge(x, y, 2.0) ?: return null
        val pred = x.map { r -> w[0] + (1..4).sumOf { w[it] * r[it - 1] } }
        val rmse = sqrt(pred.indices.sumOf { (pred[it] - y[it]).let { e -> e * e } } / y.size)
        return WaterModel(w[1], w[2], w[3], w[4], days.size, rmse)
    }

    /** Ridge regression with an intercept (not shrunk). Returns [intercept, w1..wp]. */
    fun ridge(x: List<DoubleArray>, y: List<Double>, lambda: Double): DoubleArray? {
        val p = x[0].size
        val mx = DoubleArray(p) { j -> x.sumOf { it[j] } / x.size }
        val my = y.average()
        val a = Array(p) { i -> DoubleArray(p) { j -> x.sumOf { (it[i] - mx[i]) * (it[j] - mx[j]) } + if (i == j) lambda else 0.0 } }
        val b = DoubleArray(p) { i -> x.indices.sumOf { (x[it][i] - mx[i]) * (y[it] - my) } }
        val w = Learn.solve(a, b) ?: return null
        return DoubleArray(p + 1).also { it[0] = my - (0 until p).sumOf { j -> w[j] * mx[j] }; for (j in 0 until p) it[j + 1] = w[j] }
    }

    // ------------------------------------------------------------ 3. goal date range
    data class RateRange(val low: Double, val mid: Double, val high: Double, val weeks: Int)

    /**
     * Bootstrap of your real weekly losses (up to 12 weeks of trend): resample the weeks 1,000 times and take the
     * 10th, 50th and 90th percentile of the average. Gives an honest "most likely, and the likely range". Needs 4 weeks.
     */
    fun rateRange(weeklyLossKg: List<Double>, seed: Long = 42): RateRange? {
        val w = weeklyLossKg.takeLast(12)
        if (w.size < 4) return null
        val rnd = java.util.Random(seed)
        val means = (0 until 1000).map { (w.indices).sumOf { _ -> w[rnd.nextInt(w.size)] } / w.size }.sorted()
        return RateRange(means[100], means[500], means[899], w.size)
    }

    // ------------------------------------------------------------ 4. step forecast
    data class StepForecast(val steps: Int, val basedOn: Int)

    /** Your usual steps for this day of the week: a recency-weighted median of the same weekday over the last 8 weeks. */
    fun stepForecast(history: Map<Long, Int>, day: Long): StepForecast? {
        val same = history.filter { (d, s) -> d < day && d >= day - 56 && (day - d) % 7 == 0L && s > 0 }
        if (same.size < 3) return null
        val med = Learn.weightedMedian(same.map { (d, s) -> s.toDouble() to decay((day - d).toDouble(), 21.0) })
        return StepForecast((Math.round(med / 100.0) * 100).toInt(), same.size)
    }

    data class WeatherDay(val maxC: Double, val rainHours: Double)
    data class WeatherSteps(val perRainHour: Double, val perDegreeBelow10: Double, val n: Int)

    /**
     * How the weather moves your steps away from your usual for that weekday: ridge regression of the difference on
     * hours of rain and how cold it was (degrees below 10 °C). Needs 21 days with steps and weather.
     */
    fun weatherSteps(history: Map<Long, Int>, weather: Map<Long, WeatherDay>, today: Long): WeatherSteps? {
        val rows = history.filter { (d, s) -> d < today && s > 0 && d in weather }.mapNotNull { (d, s) ->
            val base = stepForecast(history.filterKeys { it != d }, d)?.steps ?: return@mapNotNull null
            val w = weather.getValue(d)
            doubleArrayOf(w.rainHours, (10 - w.maxC).coerceAtLeast(0.0)) to (s - base).toDouble()
        }
        if (rows.size < 21) return null
        val r = ridge(rows.map { it.first }, rows.map { it.second }, 5.0) ?: return null
        return WeatherSteps(r[1], r[2], rows.size)
    }

    /** Your usual steps for the weekday, adjusted for the forecast when the weather pattern has been learned. */
    fun stepForecastWithWeather(history: Map<Long, Int>, weather: Map<Long, WeatherDay>, day: Long): Pair<StepForecast, Int>? {
        val base = stepForecast(history, day) ?: return null
        val model = weatherSteps(history, weather, day) ?: return base to 0
        val w = weather[day] ?: return base to 0
        val adj = (model.perRainHour * w.rainHours + model.perDegreeBelow10 * (10 - w.maxC).coerceAtLeast(0.0))
            .coerceIn(-base.steps * 0.6, base.steps * 0.4)
        val rounded = (Math.round(adj / 100.0) * 100).toInt()
        return base.copy(steps = (base.steps + rounded).coerceAtLeast(0)) to rounded
    }

    // ------------------------------------------------------------ 5. snack-risk times
    data class Eaten(val epochDay: Long, val minute: Int, val kcal: Double)
    data class Risk(val weekend: Boolean, val dayOfWeek: Int?, val fromHour: Int, val toHour: Int, val extraKcal: Double, val times: Int)

    /**
     * Windows of the week when you usually eat well beyond your normal for that time (3-hour windows, by weekday,
     * last 8 weeks): at least 4 of those days, 150+ kcal more than your typical for the same hours on other days.
     */
    fun snackRisks(eaten: List<Eaten>, today: Long): List<Risk> {
        val recent = eaten.filter { it.epochDay in (today - 56) until today }
        val days = recent.map { it.epochDay }.distinct()
        if (days.size < 21) return emptyList()
        val byDayWindow = recent.groupBy { it.epochDay to it.minute / 180 }.mapValues { (_, l) -> l.sumOf { it.kcal } }
        val out = mutableListOf<Risk>()
        for (win in 0 until 8) for (dow in 1..7) {
            val these = days.filter { java.time.LocalDate.ofEpochDay(it).dayOfWeek.value == dow }
            val others = days.filter { java.time.LocalDate.ofEpochDay(it).dayOfWeek.value != dow }
            if (these.size < 4) continue
            val a = these.map { byDayWindow[it to win] ?: 0.0 }
            val b = others.map { byDayWindow[it to win] ?: 0.0 }
            val extra = median(a) - median(b)
            val often = a.count { it - median(b) >= 150 }
            if (extra >= 150 && often >= 4 && often >= these.size / 2) out += Risk(dow >= 6, dow, win * 3, win * 3 + 3, extra, often)
        }
        return out.sortedByDescending { it.extraKcal }.take(3)
    }

    // ------------------------------------------------------------ 6. sleep and hunger
    data class SleepLink(val shortNightHours: Double, val extraKcal: Double, val r: Double, val n: Int)

    /**
     * Do short nights lead to eating more the next day, for you? Correlation over at least 14 nights with a complete day
     * of food after; only reported when it's clear (r ≤ −0.3) and short nights add 100+ kcal.
     */
    fun sleepLink(pairs: List<Pair<Double, Double>>): SleepLink? {
        if (pairs.size < 14) return null
        val xs = pairs.map { it.first }; val ys = pairs.map { it.second }
        val mx = xs.average(); val my = ys.average()
        val sxy = pairs.sumOf { (x, y) -> (x - mx) * (y - my) }
        val sxx = xs.sumOf { (it - mx) * (it - mx) }; val syy = ys.sumOf { (it - my) * (it - my) }
        if (sxx <= 0 || syy <= 0) return null
        val r = sxy / sqrt(sxx * syy)
        val cut = median(xs)
        val short = pairs.filter { it.first < cut }.map { it.second }; val long = pairs.filter { it.first >= cut }.map { it.second }
        if (short.size < 5 || long.size < 5) return null
        val extra = short.average() - long.average()
        return if (r <= -0.3 && extra >= 100) SleepLink(cut, extra, r, pairs.size) else null
    }

    // ------------------------------------------------------------ 7. smarter search
    /** Reorders search results: foods you picked before for these words come first (recent picks count more). */
    fun <T> rerank(results: List<T>, idOf: (T) -> Long, query: String, picks: Map<String, Map<Long, Double>>): List<T> {
        val words = query.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }
        if (words.isEmpty() || picks.isEmpty()) return results
        fun score(id: Long) = words.sumOf { w -> picks.entries.filter { it.key.startsWith(w) || w.startsWith(it.key) }.sumOf { it.value[id] ?: 0.0 } }
        return results.withIndex().sortedWith(compareByDescending<IndexedValue<T>> { score(idOf(it.value)) }.thenBy { it.index }).map { it.value }
    }

    // ------------------------------------------------------------ 9. shopping predictor
    data class RunOut(val name: String, val daysLeft: Double, val perDay: Double)

    /** How long what's left will last at the rate you've been using it (last 4 weeks of logs). */
    fun runOut(name: String, gramsLeft: Double?, usedGrams: List<Pair<Long, Double>>, today: Long): RunOut? {
        val left = gramsLeft ?: return null
        val used = usedGrams.filter { it.first in (today - 28) until today }
        if (used.map { it.first }.distinct().size < 3) return null
        val first = used.minOf { it.first }
        val span = (today - first).coerceIn(7, 28)
        val perDay = used.sumOf { it.second } / span
        if (perDay <= 0) return null
        return RunOut(name, left / perDay, perDay)
    }
}
