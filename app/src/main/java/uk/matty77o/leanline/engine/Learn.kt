package uk.matty77o.leanline.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Lemy's on-device learning. Plain statistics trained on your own diary, on the phone: no AI model, no server, nothing
 * sent anywhere. Every model needs a minimum of your own data before it says anything, and says how sure it is.
 */
object Learn {
    private val LN2 = ln(2.0)
    private fun decay(ageDays: Double, halfLife: Double) = exp(-LN2 * ageDays.coerceAtLeast(0.0) / halfLife)

    // ---------------------------------------------------------------- 1. what you'll eat next
    data class Eat(val key: String, val epochDay: Long, val minute: Int, val meal: String)

    /**
     * Ranks foods by how likely you are to have them now: a naive-Bayes style score over your history with recent days
     * counting more (2-week half-life, and a boost for what you've had in the last few days). Each past log adds to its food's score, more when it was the same meal, a
     * similar time of day, the same kind of day (weekday or weekend), or right after what you've just had.
     */
    fun nextFoods(history: List<Eat>, nowDay: Long, nowMinute: Int, meal: String, justHad: Set<String> = emptySet(), limit: Int = 8): List<Pair<String, Double>> {
        if (history.isEmpty()) return emptyList()
        val weekend = { d: Long -> java.time.LocalDate.ofEpochDay(d).dayOfWeek.value >= 6 }
        val nowWeekend = weekend(nowDay)
        // What tends to follow what (same day, same meal, later in it).
        val byDayMeal = history.groupBy { it.epochDay to it.meal }
        val follows = HashMap<Pair<String, String>, Int>()
        byDayMeal.values.forEach { items ->
            val s = items.sortedBy { it.minute }
            for (i in s.indices) for (j in i + 1 until s.size) follows.merge(s[i].key to s[j].key, 1, Int::plus)
        }
        val score = HashMap<String, Double>()
        history.forEach { e ->
            val age = (nowDay - e.epochDay).toDouble()
            if (age < 0) return@forEach
            var w = decay(age, 14.0)
            if (e.meal == meal) w *= 3.0
            val dm = abs(e.minute - nowMinute).let { minOf(it, 1440 - it) }
            w *= 1.0 + 1.5 * exp(-(dm / 60.0) * (dm / 60.0) / 2.0) // within about an hour counts most
            if (weekend(e.epochDay) == nowWeekend) w *= 1.4
            score.merge(e.key, w, Double::plus)
        }
        // A new habit takes over quickly: foods you've had in the last few days get a boost (1-week half-life).
        history.groupBy { it.key }.forEach { (k, e) ->
            val since = (nowDay - e.maxOf { it.epochDay }).toDouble()
            score.computeIfPresent(k) { _, v -> v * (1.0 + 2.0 * decay(since, 7.0)) }
        }
        justHad.forEach { had -> follows.forEach { (pair, n) -> if (pair.first == had) score.computeIfPresent(pair.second) { _, v -> v * (1.0 + 0.5 * n) } } }
        justHad.forEach { score.remove(it) } // you've just had it
        val total = score.values.sum().takeIf { it > 0 } ?: return emptyList()
        return score.entries.sortedByDescending { it.value }.take(limit).map { it.key to it.value / total }
    }

    // ---------------------------------------------------------------- 2. your usual portion
    data class Portion(val grams: Double, val times: Int, val spreadPct: Double)

    /**
     * Your usual amount of a food: a weighted median (recent and same-meal logs count more), which ignores the odd
     * one-off. Needs at least 2 logs.
     */
    fun usualPortion(amounts: List<Triple<Double, Long, String>>, nowDay: Long, meal: String?): Portion? {
        val ok = amounts.filter { it.first > 0 }
        if (ok.size < 2) return null
        val w = ok.map { (g, d, m) -> g to decay((nowDay - d).toDouble(), 45.0) * (if (meal != null && m == meal) 2.0 else 1.0) }
        val med = weightedMedian(w)
        val mad = weightedMedian(w.map { abs(it.first - med) to it.second })
        return Portion(roundNice(med), ok.size, if (med > 0) 100 * 1.4826 * mad / med else 0.0)
    }

    fun weightedMedian(v: List<Pair<Double, Double>>): Double {
        val s = v.sortedBy { it.first }
        val half = s.sumOf { it.second } / 2
        var acc = 0.0
        for ((x, w) in s) { acc += w; if (acc >= half) return x }
        return s.last().first
    }

    /** Portions people actually measure: whole grams under 20, 5 g steps under 200, 10 g steps above. */
    fun roundNice(g: Double): Double = when {
        g < 20 -> kotlin.math.round(g)
        g < 200 -> kotlin.math.round(g / 5) * 5
        else -> kotlin.math.round(g / 10) * 10
    }

    // ---------------------------------------------------------------- 3. your real calorie burn
    data class Burn(val kcal: Double, val sd: Double, val days: Int)

    /**
     * Your real maintenance calories, from what you ate and what your weight trend did: a Kalman filter that starts from
     * the formula's estimate and updates with each 7-day window of fully logged days. Windows with gaps or very few
     * logged days count less, so one messy week can't swing it.
     *
     * @param intake kcal by day (only complete days, at least 800 kcal)
     * @param trend smoothed weight by day
     * @param kcalPerKg energy in a kilo of the tissue you're losing or gaining
     */
    fun realBurn(formula: Double, intake: Map<Long, Double>, trend: Map<Long, Double>, kcalPerKg: Double, fromDay: Long, toDay: Long): Burn? {
        var mean = formula
        var variance = 300.0 * 300.0 // the formula is usually within about 300 kcal
        var used = 0
        var d = fromDay
        while (d + 7 <= toDay) {
            val days = (d until d + 7).filter { it in intake }
            val a = trend[d]; val b = trend[d + 7]
            if (days.size >= 4 && a != null && b != null) {
                val eaten = days.map { intake.getValue(it) }.average()
                val obs = eaten + (a - b) * kcalPerKg / 7.0
                // Noise: logging misses (fewer logged days → more), plus weight-trend noise over a week (~0.15 kg).
                val r = (250.0 * 250.0) * (7.0 / days.size) + (0.15 * kcalPerKg / 7.0).let { it * it }
                val k = variance / (variance + r)
                mean += k * (obs - mean)
                variance *= (1 - k)
                variance += 40.0 * 40.0 // maintenance drifts slowly as weight changes
                used += days.size
            }
            d += 7 // windows don't overlap, so no day is counted twice
        }
        if (used < 14) return null
        return Burn(mean, sqrt(variance), used)
    }

    // ---------------------------------------------------------------- 4. glucose and food patterns
    data class Meal(val carbs: Double, val sugars: Double, val fibre: Double, val fat: Double, val protein: Double, val minute: Int, val rise: Double,
                    /** Minutes of walking or exercise starting within 2 hours after the meal. */
                    val activeMinAfter: Double = 0.0,
                    /** Sleep the night before, when known. */
                    val sleepHours: Double? = null)

    class GlucoseModel(private val w: DoubleArray, private val mu: DoubleArray, private val sd: DoubleArray, val meals: Int, val rmse: Double) {
        /** How much the rise changes per unit of feature [j] (0 carbs … 7 active minutes, 8 sleep hours), in mmol/L. */
        fun perUnit(j: Int) = w[j + 1] / sd[j]
        /** Change in the rise from a 15-minute walk after eating (negative = lower), or null with too few walks to tell. */
        var walkMeals = 0
        val walk15: Double? get() = if (walkMeals >= 5) perUnit(7) * 15 else null
        /** Change in the rise after an hour less sleep. */
        var sleepMeals = 0
        val sleepHourLess: Double? get() = if (sleepMeals >= 10) -perUnit(8) else null

        fun predict(carbs: Double, sugars: Double, fibre: Double, fat: Double, protein: Double, minute: Int, activeMinAfter: Double = 0.0, sleepHours: Double? = null): Double {
            val x = features(carbs, sugars, fibre, fat, protein, minute, activeMinAfter, sleepHours ?: mu[8])
            var y = w[0]
            for (i in x.indices) y += w[i + 1] * (x[i] - mu[i]) / sd[i]
            return y.coerceAtLeast(0.0)
        }
    }

    private fun features(carbs: Double, sugars: Double, fibre: Double, fat: Double, protein: Double, minute: Int, active: Double, sleep: Double): DoubleArray {
        val h = minute / 60.0
        return doubleArrayOf(carbs, sugars, fibre, fat, protein,
            if (h < 11) 1.0 else 0.0, // morning: many people rise more after breakfast
            if (h >= 21 || h < 4) 1.0 else 0.0,
            active.coerceIn(0.0, 90.0), sleep.coerceIn(3.0, 11.0))
    }

    /**
     * Ridge regression of your glucose rise (peak in the 2 hours after minus the reading when you ate) on what was in the
     * meal and the time of day. Needs at least 12 meals with CGM data. Information only: never insulin or treatment advice.
     */
    fun glucoseModel(meals: List<Meal>, lambda: Double = 3.0): GlucoseModel? {
        if (meals.size < 12) return null
        val sleepKnown = meals.mapNotNull { it.sleepHours }
        val sleepMean = if (sleepKnown.isEmpty()) 7.0 else sleepKnown.average()
        val X = meals.map { features(it.carbs, it.sugars, it.fibre, it.fat, it.protein, it.minute, it.activeMinAfter, it.sleepHours ?: sleepMean) }
        val y = meals.map { it.rise }
        val p = X[0].size
        val mu = DoubleArray(p) { j -> X.sumOf { it[j] } / X.size }
        val sd = DoubleArray(p) { j -> sqrt(X.sumOf { (it[j] - mu[j]).let { d -> d * d } } / X.size).takeIf { it > 1e-9 } ?: 1.0 }
        val Z = X.map { r -> DoubleArray(p) { j -> (r[j] - mu[j]) / sd[j] } }
        val yMean = y.average()
        // (ZᵀZ + λI) w = Zᵀ(y − ȳ)
        val A = Array(p) { i -> DoubleArray(p) { j -> Z.sumOf { it[i] * it[j] } + if (i == j) lambda else 0.0 } }
        val bv = DoubleArray(p) { i -> Z.indices.sumOf { Z[it][i] * (y[it] - yMean) } }
        val wv = solve(A, bv) ?: return null
        val w = DoubleArray(p + 1).also { it[0] = yMean; for (i in 0 until p) it[i + 1] = wv[i] }
        val m = GlucoseModel(w, mu, sd, meals.size, 0.0)
        val rmse = sqrt(meals.sumOf { val e = m.predict(it.carbs, it.sugars, it.fibre, it.fat, it.protein, it.minute, it.activeMinAfter, it.sleepHours) - it.rise; e * e } / meals.size)
        return GlucoseModel(w, mu, sd, meals.size, rmse).also { g ->
            g.walkMeals = meals.count { it.activeMinAfter >= 10 }
            g.sleepMeals = sleepKnown.size
        }
    }

    /** Gaussian elimination with partial pivoting. */
    fun solve(a0: Array<DoubleArray>, b0: DoubleArray): DoubleArray? {
        val n = b0.size
        val a = Array(n) { a0[it].copyOf() }; val b = b0.copyOf()
        for (c in 0 until n) {
            val piv = (c until n).maxByOrNull { abs(a[it][c]) } ?: return null
            if (abs(a[piv][c]) < 1e-12) return null
            val t = a[c]; a[c] = a[piv]; a[piv] = t
            val tb = b[c]; b[c] = b[piv]; b[piv] = tb
            for (r in c + 1 until n) {
                val f = a[r][c] / a[c][c]
                for (k in c until n) a[r][k] -= f * a[c][k]
                b[r] -= f * b[c]
            }
        }
        val x = DoubleArray(n)
        for (r in n - 1 downTo 0) x[r] = (b[r] - (r + 1 until n).sumOf { a[r][it] * x[it] }) / a[r][r]
        return x
    }
}
