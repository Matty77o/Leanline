package uk.matty77o.leanline.engine

import kotlin.math.abs
import kotlin.math.sqrt

/** Everything that went in and out of the body between two weigh-ins. Unknowns stay null. */
data class BalanceInputs(
    val hours: Double,
    val drinksMl: Double,
    val foodGrams: Double,
    val urineMlRecorded: Double?,       // only what was actually measured
    val urineVisits: Int,
    val stoolGramsEstimated: Double?,   // from S/M/L, an estimate
    val sweatMlEstimated: Double,
    val carbsG: Double,
    val usualCarbsG: Double,
    val saltG: Double,
    val usualSaltG: Double,
    val energyBalanceKcal: Double,      // intake - expenditure over the period (negative = deficit)
    val fatKg: Double,
    /** Food and drink still in the body at each weigh-in (from the empty-stomach estimate), kg. Null = unknown. */
    val transitStartKg: Double? = null,
    val transitEndKg: Double? = null
)

data class Factor(val label: String, val kg: Double?, val note: String, val kind: String)   // kind: fat / water / gut / unknown

object ScaleChange {
    const val SALT_G_PER_KG_WATER = 9.0          // isotonic retention: ~9 g salt holds ~1 L of water
    const val GLYCOGEN_WATER_RATIO = 3.0         // ~3 g water stored with each g of glycogen

    /** Explains a change on the scales with labelled estimates. Never claims precision it doesn't have. */
    fun explain(deltaScaleKg: Double, i: BalanceInputs): List<Factor> {
        // Over more than a day, adding up everything eaten and passed gives huge, meaningless numbers (kilos in, kilos out).
        // Compare the two weigh-ins instead: fat/lean change, carb and salt water, and what was still in your stomach each time.
        if (i.hours > 24) return explainBetween(deltaScaleKg, i)
        val out = mutableListOf<Factor>()
        val tissueKg = i.energyBalanceKcal / BodyComposition.energyDensity(i.fatKg)
        out += Factor("Tissue from energy balance", tissueKg,
            "${fmt(i.energyBalanceKcal, 0)} kcal ${if (i.energyBalanceKcal < 0) "deficit" else "surplus"} ÷ ${fmt(BodyComposition.energyDensity(i.fatKg), 0)} kcal/kg. The only part that's fat (and lean) change", "fat")
        val carbDiff = i.carbsG - i.usualCarbsG
        if (abs(carbDiff) > 40) {
            val glyKg = (carbDiff * 0.5 * (1 + GLYCOGEN_WATER_RATIO) / 1000.0).coerceIn(-1.5, 1.5)
            out += Factor(if (carbDiff > 0) "More carbs than usual (glycogen + water)" else "Fewer carbs than usual (glycogen + water)", glyKg,
                "${fmt(carbDiff, 0)} g carbs vs your usual. Roughly half may be stored as glycogen, each gram with ~3 g water. Temporary", "water")
        }
        val saltDiff = i.saltG - i.usualSaltG
        if (abs(saltDiff) > 1.5) out += Factor(if (saltDiff > 0) "Saltier than usual" else "Less salt than usual", (saltDiff / SALT_G_PER_KG_WATER).coerceIn(-1.0, 1.0),
            "${fmt(saltDiff, 1)} g salt vs usual. The body holds ~1 L water per ~9 g extra salt for a day or two. Upper estimate", "water")
        out += Factor("Food and drink taken in", (i.foodGrams + i.drinksMl) / 1000.0, "Weighs something until it's used or passed. Not fat", "gut")
        val urine = i.urineMlRecorded
        val urineKg = urine?.let { -it / 1000.0 } ?: if (i.urineVisits > 0) -i.urineVisits * TemporaryWeight.TYPICAL_URINE_ML / 1000.0 else null
        out += Factor("Wee", urineKg,
            if (urine != null) "Measured volumes logged (${i.urineVisits} visits)" else if (i.urineVisits > 0) "${i.urineVisits} visits at a typical 250 ml each (estimate)" else "None logged", "gut")
        out += Factor("Bowel movements", i.stoolGramsEstimated?.let { -it / 1000.0 }, if (i.stoolGramsEstimated != null) "Estimated from the sizes you logged" else "None logged", "gut")
        if (i.sweatMlEstimated > 50) out += Factor("Sweat during workouts", -i.sweatMlEstimated / 1000.0, "Estimate from workout intensity and time. Returns when you drink", "water")
        out += Factor("Breathing and skin", -i.hours * TemporaryWeight.INSENSIBLE_G_PER_HOUR / 1000.0,
            "Water vapour and CO₂ you breathe out, plus water through the skin: about 0.8 kg a day", "water")
        val known = out.mapNotNull { it.kg }.sum()
        out += Factor("Not accounted for", deltaScaleKg - known,
            "Unrecorded drinks or toilet visits, water shifts and scale noise", "unknown")
        return out
    }

    private fun explainBetween(deltaScaleKg: Double, i: BalanceInputs): List<Factor> {
        val out = mutableListOf<Factor>()
        val density = BodyComposition.energyDensity(i.fatKg)
        out += Factor("Fat and lean tissue", i.energyBalanceKcal / density,
            "${fmt(abs(i.energyBalanceKcal), 0)} kcal ${if (i.energyBalanceKcal < 0) "deficit" else "surplus"} over ${fmt(i.hours / 24, 1)} days ÷ ${fmt(density, 0)} kcal/kg. The only real change", "fat")
        val carbDiff = i.carbsG - i.usualCarbsG
        if (abs(carbDiff) > 40) out += Factor(if (carbDiff > 0) "More carbs than usual (stored with water)" else "Fewer carbs than usual (less stored water)",
            (carbDiff * 0.5 * (1 + GLYCOGEN_WATER_RATIO) / 1000.0).coerceIn(-1.5, 1.5), "Temporary", "water")
        val saltDiff = i.saltG - i.usualSaltG
        if (abs(saltDiff) > 1.5) out += Factor(if (saltDiff > 0) "Saltier than usual" else "Less salt than usual",
            (saltDiff / SALT_G_PER_KG_WATER).coerceIn(-1.0, 1.0), "Holds a bit of water for a day or two. Temporary", "water")
        val s = i.transitStartKg; val e = i.transitEndKg
        if (s != null && e != null && abs(e - s) >= 0.05) out += Factor("Food and drink still in you",
            e - s, "About ${fmt(e, 2)} kg in your stomach at this weigh-in vs ${fmt(s, 2)} kg at the last one. Not fat", "gut")
        val known = out.mapNotNull { it.kg }.sum()
        out += Factor("Water and scale noise", deltaScaleKg - known,
            "Normal day-to-day water swings (up to about 1 kg) and scale variation. Not fat", "unknown")
        return out
    }
}

object Sweat {
    /** Typical sweat rates (L/h) for everyday exercise in cool UK conditions; hard training in heat can be far more. */
    fun estimateMl(minutes: Double, intensity: Intensity): Double = minutes / 60.0 * when (intensity) {
        Intensity.LOW -> 200.0; Intensity.MODERATE -> 400.0; Intensity.VIGOROUS -> 800.0
    }
}

/** One day for reports. Null where nothing was recorded. */
data class DaySummary(
    val epochDay: Long,
    val kcalIn: Double?,
    val kcalOut: Double,
    val protein: Double, val fat: Double, val satFat: Double, val carbs: Double, val sugars: Double, val fibre: Double, val salt: Double,
    val waterMl: Int,
    val eveningDrinksMl: Int,
    val steps: Int?,
    val sleepH: Double?,
    val exerciseKcal: Double,
    val urineVisits: Int,
    val bowelVisits: Int,
    val nightVisits: Int,
    val urineMl: Int?,
    val trendKg: Double?
)

data class PeriodSummary(
    val days: Int,
    val loggedDays: Int,
    val avgIn: Double?,
    val avgOut: Double,
    val avgBalance: Double?,
    val avgProtein: Double?, val avgFat: Double?, val avgCarbs: Double?, val avgSugars: Double?, val avgSatFat: Double?, val avgFibre: Double?, val avgSalt: Double?,
    val avgWater: Double,
    val avgSteps: Double?,
    val avgSleep: Double?,
    val exerciseKcal: Double,
    val avgUrine: Double, val avgBowel: Double, val avgNight: Double,
    val avgUrineMl: Double?,
    val trendChangeKg: Double?
)

object Reports {
    private fun <T> List<T>.avgOf(f: (T) -> Double?): Double? = mapNotNull(f).takeIf { it.isNotEmpty() }?.average()

    fun summarise(days: List<DaySummary>): PeriodSummary {
        val logged = days.filter { (it.kcalIn ?: 0.0) >= 800 }      // complete-looking days only, so a forgotten day doesn't skew averages
        val trends = days.mapNotNull { d -> d.trendKg?.let { d.epochDay to it } }.sortedBy { it.first }
        return PeriodSummary(
            days.size, logged.size,
            logged.avgOf { it.kcalIn }, days.map { it.kcalOut }.average().takeIf { days.isNotEmpty() } ?: 0.0,
            logged.avgOf { d -> d.kcalIn?.let { it - d.kcalOut } },
            logged.avgOf { it.protein }, logged.avgOf { it.fat }, logged.avgOf { it.carbs }, logged.avgOf { it.sugars },
            logged.avgOf { it.satFat }, logged.avgOf { it.fibre }, logged.avgOf { it.salt },
            days.map { it.waterMl.toDouble() }.average().takeIf { days.isNotEmpty() } ?: 0.0,
            days.avgOf { it.steps?.toDouble() }, days.avgOf { it.sleepH },
            days.sumOf { it.exerciseKcal },
            days.map { it.urineVisits.toDouble() }.average().takeIf { days.isNotEmpty() } ?: 0.0,
            days.map { it.bowelVisits.toDouble() }.average().takeIf { days.isNotEmpty() } ?: 0.0,
            days.map { it.nightVisits.toDouble() }.average().takeIf { days.isNotEmpty() } ?: 0.0,
            days.avgOf { it.urineMl?.toDouble() },
            if (trends.size >= 2) trends.last().second - trends.first().second else null
        )
    }

    fun pearson(xs: List<Double>, ys: List<Double>): Double? {
        if (xs.size != ys.size || xs.size < 7) return null
        val mx = xs.average(); val my = ys.average()
        val sxy = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) }
        val sxx = xs.sumOf { (it - mx) * (it - mx) }; val syy = ys.sumOf { (it - my) * (it - my) }
        if (sxx == 0.0 || syy == 0.0) return null
        return sxy / sqrt(sxx * syy)
    }

    fun describeCorrelation(r: Double): String = when {
        abs(r) < 0.2 -> "no clear link"
        abs(r) < 0.4 -> if (r > 0) "a weak tendency to go up together" else "a weak tendency to move in opposite directions"
        abs(r) < 0.7 -> if (r > 0) "a moderate tendency to go up together" else "a moderate tendency to move in opposite directions"
        else -> if (r > 0) "a strong tendency to go up together" else "a strong tendency to move in opposite directions"
    }

    /** Plain-English weekly summary. Only states what the data supports. */
    fun weeklySummary(now: PeriodSummary, prev: PeriodSummary?, targetKcal: Double, targetProtein: Double): List<String> {
        val out = mutableListOf<String>()
        if (now.loggedDays == 0) return listOf("No complete days of food logging this period, so intake can't be summarised.")
        now.avgIn?.let { out += "You averaged ${fmt(it, 0)} kcal a day on ${now.loggedDays} fully logged day${if (now.loggedDays == 1) "" else "s"} (budget ${fmt(targetKcal, 0)})." }
        now.avgBalance?.let { out += if (it < 0) "Estimated average deficit: ${fmt(-it, 0)} kcal/day." else "Estimated average surplus: ${fmt(it, 0)} kcal/day." }
        now.trendChangeKg?.let { out += "Trend weight ${if (it <= 0) "fell" else "rose"} ${fmt(abs(it), 2)} kg." }
        now.avgProtein?.let { if (it < targetProtein * 0.8) out += "Protein averaged ${fmt(it, 0)} g, under your ${fmt(targetProtein, 0)} g target." else out += "Protein on track (${fmt(it, 0)} g a day)." }
        now.avgSteps?.let { s -> out += "Steps averaged ${fmt(s, 0)}" + (prev?.avgSteps?.let { p -> " (${if (s >= p) "up" else "down"} from ${fmt(p, 0)})" } ?: "") + "." }
        now.avgSleep?.let { out += "Sleep averaged ${fmt(it, 1)} h." }
        prev?.avgIn?.let { p -> now.avgIn?.let { n -> out += "Intake ${if (n <= p) "down" else "up"} ${fmt(abs(n - p), 0)} kcal/day vs the previous period." } }
        return out
    }
}

object Plateau {
    /** A plateau is ≥3 weeks of flat trend while the plan expects real loss. */
    fun check(rate: Rate?, plannedKgPerWeek: Double, medNote: String? = null): String? {
        if (rate == null || rate.spanDays < 21 || rate.n < 10) return null
        val weekly = -rate.kgPerDay * 7
        if (plannedKgPerWeek >= 0.25 && weekly < 0.1)
            return "Your trend has been flat for 3+ weeks (${fmt(weekly, 2)} kg/week) though the plan expects ${fmt(plannedKgPerWeek, 2)}. " +
                "Common causes: food not logged (drinks, oils, snacks), portions estimated rather than weighed, workouts overestimated, or water retention from new exercise. " +
                "Leanline's adaptive maintenance will adjust once more data is in." +
                (medNote?.let { " Medicines can play a part too: $it. Don't change a medicine without talking to your GP." } ?: "")
        return null
    }
}

object Milestones {
    /** Each whole kg below the start (on the trend), with the first day it was reached. */
    fun reached(startKg: Double, trend: List<TrendPoint>): List<Pair<Int, Long>> {
        val out = mutableListOf<Pair<Int, Long>>()
        var next = 1
        for (p in trend.sortedBy { it.epochDay }) {
            while (startKg - p.trend >= next) { out += next to p.epochDay; next++ }
        }
        return out
    }
}
