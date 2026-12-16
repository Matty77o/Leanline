package uk.matty77o.leanline.engine

import kotlin.math.max

data class Scenario(val label: String, val startKgPerWeek: Double, val daysToTarget: Int?, val curve: List<Pair<Int, Double>>)

data class Prediction(
    val central: Scenario,
    val conservative: Scenario,
    val best: Scenario,
    val basis: String,
    val explanation: List<String>
) {
    val weeklyLossKg get() = central.startKgPerWeek
    val monthlyLossKg get() = central.startKgPerWeek * 30.44 / 7.0
}

object Predictor {
    const val MAX_DAYS = 3 * 365

    /**
     * Dynamic projection. The intake that produces [startKgPerWeek] today is held fixed; each simulated day expenditure is
     * recalculated for the new, lower weight (so the deficit shrinks), and each kg lost costs less energy as body fat falls
     * (Forbes/Hall partition). That's why loss slows over time - there's no fixed 7,700 kcal/kg.
     */
    fun simulate(m: Metabolic, startKg: Double, targetKg: Double, startKgPerWeek: Double, label: String): Scenario {
        val curve = ArrayList<Pair<Int, Double>>()
        curve += 0 to startKg
        if (startKg <= targetKg) return Scenario(label, startKgPerWeek, 0, curve)
        if (startKgPerWeek <= 0.0) return Scenario(label, startKgPerWeek, null, curve)
        var w = startKg
        var fat = BodyComposition.fatMassKg(m.body(startKg))
        val rho0 = BodyComposition.energyDensity(fat)
        val tef = 0.1
        // intake I such that (nonTef(w0) + tef*I) - I = deficit0  →  I = (nonTef - deficit0) / (1 - tef)
        val deficit0 = startKgPerWeek / 7.0 * rho0
        val intake = (m.nonTefExpenditure(startKg) - deficit0) / (1 - tef)
        for (day in 1..MAX_DAYS) {
            val deficit = m.nonTefExpenditure(w) + tef * intake - intake
            if (deficit <= 0.5) break   // plateau: intake now equals needs at this weight
            val rho = BodyComposition.energyDensity(fat)
            val dw = deficit / rho
            fat -= dw * BodyComposition.fatFractionOfLoss(fat)
            w -= dw
            if (day % 7 == 0) curve += day to w
            if (w <= targetKg) { curve += day to w; return Scenario(label, startKgPerWeek, day, curve) }
        }
        return Scenario(label, startKgPerWeek, null, curve)
    }

    /**
     * @param rate observed weight trend; used once there are ≥10 weigh-ins over ≥14 days.
     * @param plannedKgPerWeek from the current calorie target or average logged intake.
     */
    fun predict(m: Metabolic, currentTrendKg: Double, targetKg: Double, rate: Rate?, plannedKgPerWeek: Double, plannedBasis: String): Prediction {
        val why = mutableListOf<String>()
        val useObserved = rate != null && rate.n >= 10 && rate.spanDays >= 14
        val central: Double; val low: Double; val high: Double; val basis: String
        if (useObserved) {
            val r = rate!!
            central = -r.kgPerDay * 7
            val half = 1.645 * r.seKgPerDay * 7
            low = max(0.0, central - half); high = central + half
            basis = "Your actual weight trend (${r.n} weigh-ins over ${r.spanDays} days)"
            why += "Using your real rate of ${fmt(central, 2)} kg/week, with a 90 % range of ${fmt(low, 2)}-${fmt(high, 2)} kg/week."
            if (plannedKgPerWeek > 0 && central < plannedKgPerWeek * 0.6)
                why += "You're losing more slowly than your calorie plan predicts (${fmt(plannedKgPerWeek, 2)} kg/week). Common reasons: under-logged food, overestimated exercise, or water retention masking fat loss."
        } else {
            central = plannedKgPerWeek; low = plannedKgPerWeek * 0.7; high = plannedKgPerWeek * 1.15
            basis = plannedBasis
            why += "Not enough weigh-ins yet for a trend (need ~10 over 2 weeks), so this uses $plannedBasis."
        }
        why += "Loss slows as you get lighter: you need less energy, and each kg lost contains less fat."
        if (central > 1.0) why += "More than 1 kg/week can mean water and glycogen loss, or a deficit that's too aggressive. The app flags it for review."
        return Prediction(
            simulate(m, currentTrendKg, targetKg, central, "Expected"),
            simulate(m, currentTrendKg, targetKg, low, "Conservative"),
            simulate(m, currentTrendKg, targetKg, high, "Best case"),
            basis, why
        )
    }
}
