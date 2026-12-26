package uk.matty77o.leanline.engine

import java.util.Locale
import kotlin.math.abs

/**
 * Lemy's comments on glucose, from the current reading, the trend arrow (or the slope of recent readings) and what
 * was eaten recently. Information and everyday food/activity habits only: Leanline never suggests insulin doses,
 * corrections or other treatment. For lows and long highs it points to the person's own plan from their diabetes team.
 */
object GlucoseCoach {
    data class Meal(val name: String, val carbs: Double, val minutesAgo: Int, val mealLabel: String)
    enum class Kind(val cooldownMin: Int, val urgent: Boolean, val notify: Boolean) {
        LOW(15, true, true), FALLING(20, true, true), HIGH_LONG(180, false, true), HIGH_AFTER_MEAL(90, false, true),
        RISING_NO_FOOD(120, false, true), BACK_IN_RANGE(180, false, false), STEADY_AFTER_MEAL(240, false, true), STEADY(0, false, false), RISING(0, false, false)
    }
    data class Advice(val kind: Kind, val title: String, val text: String)

    private fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)
    private fun arrowChar(d: String?) = when (d) {
        "DoubleUp" -> "⇈"; "SingleUp" -> "↑"; "FortyFiveUp" -> "↗"; "Flat" -> "→"; "FortyFiveDown" -> "↘"; "SingleDown" -> "↓"; "DoubleDown" -> "⇊"; else -> "" }

    /** mmol/L per minute from the arrow when there is one (CGM convention), otherwise from the slope of readings. */
    fun rate(arrow: String?, slope: Double?): Double? = when (arrow) {
        "DoubleUp" -> 0.17; "SingleUp" -> 0.11; "FortyFiveUp" -> 0.06; "Flat" -> 0.0
        "FortyFiveDown" -> -0.06; "SingleDown" -> -0.11; "DoubleDown" -> -0.17; else -> slope
    }

    private fun ago(m: Int) = when { m < 60 -> "$m min"; m < 90 -> "an hour"; else -> "${m / 60}h ${m % 60}min".replace(" 0min", "") }

    /**
     * [readings] are (epoch ms, mmol/L), any order, ideally the last 3 hours. [arrow] is the latest reading's direction
     * (Nightscout or CamAPS FX), or null. [meals] are things logged in the last 4 hours.
     */
    fun assess(readings: List<Pair<Long, Double>>, arrow: String?, meals: List<Meal>, plan: GlucoseWatch.HypoPlan?, nowMs: Long): Advice? {
        val r = readings.sortedBy { it.first }
        val last = r.lastOrNull() ?: return null
        if (nowMs - last.first > 20 * 60_000L) return null          // stale: say nothing rather than something wrong
        val g = last.second
        val t = GlucoseWatch.trend(r)
        val perMin = rate(arrow, t?.perMin) ?: 0.0
        val arr = arrowChar(arrow).let { if (it.isEmpty()) "" else " $it" }
        val now = "${f1(g)}$arr"
        val carbMeals = meals.filter { it.carbs >= 15 && it.minutesAgo in 0..180 }
        val lastMeal = carbMeals.minByOrNull { it.minutesAgo }
        fun planText(fast: Boolean) = plan?.let { p -> (if (fast) p.fast.ifBlank { p.slow } else p.slow.ifBlank { p.fast }).takeIf { it.isNotBlank() } }
            ?.let { "Your plan says: $it." } ?: "Follow the hypo plan from your diabetes team."

        // 1. Low
        if (g < 3.9) return Advice(Kind.LOW, "${uk.matty77o.leanline.lemy.LemyName.value}: you're low ($now)",
            "Sugar is ${f1(g)} mmol/L$arr. ${planText(true)} I'll keep watching.")
        // 2. Falling towards a low (existing rule, with the arrow taken into account)
        val falling = t?.let { it.copy(perMin = minOf(it.perMin, perMin), falling = it.falling || perMin <= -0.06, fast = it.fast || perMin <= -0.11,
            minutesTo4 = if (perMin < -0.02 && g > 4) ((g - 4) / -minOf(it.perMin, perMin)).toInt() else it.minutesTo4) }
            ?: if (perMin <= -0.06) GlucoseWatch.Trend(g, perMin, if (g > 4) ((g - 4) / -perMin).toInt() else 0, true, perMin <= -0.11) else null
        falling?.let { ft -> GlucoseWatch.fallingMessage(ft, meals.filter { it.minutesAgo <= 120 }.sumOf { it.carbs }, plan)?.let { return Advice(Kind.FALLING, "${uk.matty77o.leanline.lemy.LemyName.value}: sugar's dropping ($now)", it) } }
        // 3. High for a long time
        val last2h = r.filter { last.first - it.first <= 120 * 60_000L }
        if (g > 13.9 && last2h.size >= 6 && last2h.all { it.second > 13.9 } && last.first - last2h.first().first >= 100 * 60_000L)
            return Advice(Kind.HIGH_LONG, "${uk.matty77o.leanline.lemy.LemyName.value}: high for 2 hours ($now)",
                "Sugar has been over 13.9 mmol/L for about 2 hours. Follow the plan from your diabetes team for high glucose, and drink some water. Ask them if you're unsure.")
        // 4. High and rising after a meal
        if (g > 10 && perMin > 0.02 && lastMeal != null && lastMeal.minutesAgo <= 150)
            return Advice(Kind.HIGH_AFTER_MEAL, "${uk.matty77o.leanline.lemy.LemyName.value}: rising after ${lastMeal.mealLabel.lowercase()} ($now)",
                "${f1(g)} and rising, ${ago(lastMeal.minutesAgo)} after ${lastMeal.name} (${lastMeal.carbs.toInt()} g carbs across that ${lastMeal.mealLabel.lowercase().removeSuffix("s")}). Rises after carb-heavy meals are common. " +
                    "Next time, eating the veg or protein first, or a short walk after eating, can soften the rise. If it keeps climbing, follow your diabetes team's plan for highs.")
        // 5. Rising fast with nothing logged
        if (perMin >= 0.1 && g > 7 && meals.none { it.minutesAgo <= 120 })
            return Advice(Kind.RISING_NO_FOOD, "${uk.matty77o.leanline.lemy.LemyName.value}: rising quickly ($now)",
                "Sugar is rising quickly and there's no food logged in the last 2 hours. Did you have something? Log it and I'll learn how it affects you.")
        // 6. Back in range after a high
        val hadHigh = r.any { last.first - it.first <= 60 * 60_000L && it.second > 10.5 }
        if (g in 4.0..10.0 && abs(perMin) < 0.06 && hadHigh)
            return Advice(Kind.BACK_IN_RANGE, "Back in range ($now)", "Back down to ${f1(g)} and steady. Nice.")
        // 7. Steady after a meal: praise, and remember what worked
        val mealTwoHours = carbMeals.firstOrNull { it.minutesAgo in 100..170 }
        if (mealTwoHours != null && g in 4.0..8.5 && abs(perMin) < 0.06)
            return Advice(Kind.STEADY_AFTER_MEAL, "${uk.matty77o.leanline.lemy.LemyName.value}: nice and steady ($now)",
                "${f1(g)} and steady about 2 hours after ${mealTwoHours.name} (${mealTwoHours.carbs.toInt()} g carbs). That meal seems to suit you.")
        if (perMin > 0.06) return Advice(Kind.RISING, "Rising ($now)", if (lastMeal != null) "Rising ${ago(lastMeal.minutesAgo)} after ${lastMeal.name}. I'll keep an eye on it." else "On the way up. I'll keep an eye on it.")
        if (g in 4.0..10.0) return Advice(Kind.STEADY, "In range ($now)", if (abs(perMin) < 0.03) "Steady in range. Nothing to flag." else "In range. I'll keep an eye on it.")
        return Advice(Kind.STEADY, "Above range ($now)", "Above your range but not climbing fast. I'll keep watching.")
    }
}
