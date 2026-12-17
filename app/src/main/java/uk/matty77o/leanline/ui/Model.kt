package uk.matty77o.leanline.ui

import uk.matty77o.leanline.data.DayEntity
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.data.FoodLogEntity
import uk.matty77o.leanline.data.GlucoseEntity
import uk.matty77o.leanline.data.ProfileEntity
import uk.matty77o.leanline.data.WeightEntity
import uk.matty77o.leanline.engine.ActivityLevel
import uk.matty77o.leanline.engine.BodyComposition
import uk.matty77o.leanline.engine.DayInput
import uk.matty77o.leanline.engine.EnergyBreakdown
import uk.matty77o.leanline.engine.Exercise
import uk.matty77o.leanline.engine.ExerciseInput
import uk.matty77o.leanline.engine.ExerciseType
import uk.matty77o.leanline.engine.Expenditure
import uk.matty77o.leanline.engine.Intensity
import uk.matty77o.leanline.engine.MacroSet
import uk.matty77o.leanline.engine.Meal
import uk.matty77o.leanline.engine.MealBudget
import uk.matty77o.leanline.engine.MealPlanner
import uk.matty77o.leanline.engine.Metabolic
import uk.matty77o.leanline.engine.Nutrients
import uk.matty77o.leanline.engine.Overrides
import uk.matty77o.leanline.engine.RollingNutritionPlan
import uk.matty77o.leanline.engine.Prediction
import uk.matty77o.leanline.engine.Predictor
import uk.matty77o.leanline.engine.Sex
import uk.matty77o.leanline.engine.TargetCalculator
import uk.matty77o.leanline.engine.Targets
import uk.matty77o.leanline.engine.Trend
import uk.matty77o.leanline.engine.TrendPoint
import uk.matty77o.leanline.engine.WeighIn
import uk.matty77o.leanline.engine.WeightAnalysis
import uk.matty77o.leanline.engine.WeightMeaning

fun ProfileEntity.sexEnum() = runCatching { Sex.valueOf(sex) }.getOrDefault(Sex.MALE)
fun ProfileEntity.activityEnum() = runCatching { ActivityLevel.valueOf(activity) }.getOrDefault(ActivityLevel.MOSTLY_SITTING)
fun ProfileEntity.shares(): Map<Meal, Double> {
    val p = mealShares.split(',').mapNotNull { it.trim().toDoubleOrNull() }
    return if (p.size == 4) Meal.entries.zip(p).toMap() else Meal.entries.associateWith { it.defaultShare }
}

fun ExerciseEntity.toInput() = ExerciseInput(
    runCatching { ExerciseType.valueOf(type) }.getOrDefault(ExerciseType.OTHER),
    runCatching { Intensity.valueOf(intensity) }.getOrDefault(Intensity.MODERATE),
    minutes, avgHr, claimedKcal, useClaimed, countedInSteps, claimedType != "TOTAL"
)

data class DashboardModel(
    val profile: ProfileEntity,
    val latestKg: Double,
    val trendKg: Double,
    val trend: List<TrendPoint>,
    val meaning: WeightMeaning?,
    val lostKg: Double,
    val remainingKg: Double,
    val journeyPct: Double,
    val targets: Targets,
    val eaten: Nutrients,
    val expenditure: EnergyBreakdown,
    val balanceKcal: Double,          // eaten - expenditure; negative = deficit
    val meals: List<MealBudget>,
    val prediction: Prediction,
    val metabolic: Metabolic,
    val day: DayEntity?,
    val weeklyExerciseSource: String,
    val loggedDays28: Int,
    val alerts: List<String>,
    val baseKcal: Double,              // plan for a typical day
    val activityBonusKcal: Double,     // added today because you're more active than typical
    val activeKcal: Double,            // steps + exercise + other movement (above resting)
    val glucose: GlucoseSummary?
)

data class GlucoseSummary(val latest: GlucoseEntity, val minutesAgo: Long, val avgToday: Double?, val tirPct: Double?, val today: List<GlucoseEntity>)

object Glucose {
    const val LOW = 3.9; const val HIGH = 10.0
    fun arrow(dir: String?) = when (dir) {
        "DoubleUp" -> "⇈"; "SingleUp" -> "↑"; "FortyFiveUp" -> "↗"; "Flat" -> "→"
        "FortyFiveDown" -> "↘"; "SingleDown" -> "↓"; "DoubleDown" -> "⇊"; else -> ""
    }
    fun summary(all: List<GlucoseEntity>, todayStartMs: Long, now: Long): GlucoseSummary? {
        val latest = all.maxByOrNull { it.epochMs } ?: return null
        val today = all.filter { it.epochMs >= todayStartMs }.sortedBy { it.epochMs }
        val tir = if (today.size >= 6) today.count { it.mmol in LOW..HIGH } * 100.0 / today.size else null
        return GlucoseSummary(latest, (now - latest.epochMs) / 60000, today.map { it.mmol }.average().takeIf { today.isNotEmpty() }, tir, today)
    }
    /** Reading nearest to [ms] within ±[windowMin] minutes. */
    fun near(all: List<GlucoseEntity>, ms: Long, windowMin: Long = 20): GlucoseEntity? =
        all.filter { kotlin.math.abs(it.epochMs - ms) <= windowMin * 60000 }.minByOrNull { kotlin.math.abs(it.epochMs - ms) }

    /** Most recent CGM value in the ten minutes before an individually logged snack. */
    fun beforeSnack(all: List<GlucoseEntity>, snackMs: Long): GlucoseEntity? =
        all.filter { it.epochMs in (snackMs - 10 * 60_000L)..snackMs }.maxByOrNull { it.epochMs }

    /** CGM value in the 10–25 minute window after a snack, centred on a 15-minute follow-up. */
    fun afterSnack(all: List<GlucoseEntity>, snackMs: Long): GlucoseEntity? {
        val start = snackMs + 10 * 60_000L
        val target = snackMs + 15 * 60_000L
        val end = snackMs + 25 * 60_000L
        return all.filter { it.epochMs in start..end }.minByOrNull { kotlin.math.abs(it.epochMs - target) }
    }
}

object Calc {
    fun metabolic(p: ProfileEntity, weeklyEx: Double, bodyFat: Double?, strideM: Double? = null) =
        Metabolic(p.sexEnum(), Dates.age(p.birthYear), p.heightCm, p.activityEnum(), p.typicalSteps, weeklyEx, bodyFat, strideM)

    fun dashboard(
        p: ProfileEntity,
        weights: List<WeightEntity>,
        todayLogs: List<FoodLogEntity>,
        day: DayEntity?,
        todayExercises: List<ExerciseEntity>,
        logs28: List<FoodLogEntity>,
        allLogs: List<FoodLogEntity>,
        exercises28: List<ExerciseEntity>,
        today: Long,
        glucose: List<GlucoseEntity> = emptyList(),
        strideM: Double? = null
    ): DashboardModel {
        val weighIns = weights.map { WeighIn(it.epochDay, it.kg) }.ifEmpty { listOf(WeighIn(p.startEpochDay, p.startWeightKg)) }
        val trend = Trend.smooth(weighIns)
        val latest = trend.last()
        val bodyFat = weights.lastOrNull { it.bodyFatPct != null }?.bodyFatPct

        // Exercise for planning: real logged average if there's any in the last 4 weeks, otherwise what was given at setup.
        val bodyNow = metabolic(p, 0.0, bodyFat, strideM).body(latest.trend)
        val loggedWeekly = exercises28.map { Exercise.evaluate(bodyNow, it.toInput()) }.filter { it.counted }.sumOf { it.netKcal } / 4.0
        val (weeklyEx, exSource) = if (exercises28.isNotEmpty()) loggedWeekly to "your logged sessions (last 4 weeks)"
        else p.weeklyExerciseKcal to "your setup estimate"
        val m = metabolic(p, weeklyEx, bodyFat, strideM)

        // Adaptive maintenance from the last 28 days: only days with a realistic amount logged count as complete days.
        val byDay = logs28.groupBy { it.epochDay }.mapValues { (_, l) -> l.sumOf { it.kcal } }.filterKeys { it < today }
        val fullDays = byDay.filterValues { it >= 800 }
        val trend28 = trend.filter { it.epochDay >= today - 28 }
        var observed: Double? = null
        if (fullDays.size >= 7 && trend28.size >= 2) {
            val span = (trend28.last().epochDay - trend28.first().epochDay).toInt().coerceAtLeast(1)
            observed = TargetCalculator.observedTdee(fullDays.values.average(), trend28.first().trend - trend28.last().trend, span,
                BodyComposition.fatMassKg(m.body(latest.trend)))
        }
        val overrides = Overrides(p.overrideKcal, p.overrideProtein, p.overrideFat, p.overrideCarbs)
        val baseTargets = TargetCalculator.compute(m, latest.trend, p.targetWeightKg, p.goalKgPerWeek, observed, fullDays.size, overrides)

        val eaten = Nutrients.sum(todayLogs.map { it.nutrients() })
        val exp = Expenditure.day(DayInput(m.body(latest.trend), m.activity, day?.steps, p.typicalSteps, day?.sleepHours,
            todayExercises.map { it.toInput() }, eaten.protein, eaten.carbs, eaten.fat, eaten.alcohol))

        // Budget follows today's real activity. The plan already assumes a typical day (typical steps + average exercise),
        // so only activity ABOVE that is added: nothing is counted twice. It never drops during the day just because
        // the step count is still low in the morning.
        val nonTefToday = exp.total - exp.kcalOf(Expenditure.TEF)
        val hasActivity = day?.steps != null || todayExercises.isNotEmpty()
        val bonus = if (hasActivity && p.overrideKcal == null) ((nonTefToday - m.nonTefExpenditure(latest.trend)) / 0.9).coerceAtLeast(0.0) else 0.0
        val active = exp.kcalOf(Expenditure.STEPS) + exp.kcalOf(Expenditure.EXERCISE) + exp.kcalOf(Expenditure.NEAT_OTHER)
        val plannedActiveDays = p.activeDaysOfWeek.split(',').mapNotNull { it.toIntOrNull() }.toSet()
        val minimumKcal = if (p.sex == "MALE") 1500.0 else 1200.0
        val weeklyAdjustment = if (p.overrideKcal == null) uk.matty77o.leanline.engine.WeeklyPlan.adjustment(
            plannedActiveDays, p.activeDayBonusKcal, java.time.LocalDate.ofEpochDay(today).dayOfWeek.value,
            baseTargets.kcal, minimumKcal
        ) else 0.0
        val combinedAdjustment = bonus + weeklyAdjustment
        val activityTargets = if (kotlin.math.abs(combinedAdjustment) > 0.5)
            TargetCalculator.withActivityAdjustment(baseTargets, combinedAdjustment)
        else baseTargets

        // Only reasonably complete logged days contribute; days with no food entries are unknown,
        // not zero-intake days. The signed balance persists across week boundaries.
        val rollingDays = allLogs.filter { it.epochDay >= p.startEpochDay && it.epochDay < today }
            .groupBy { it.epochDay }.mapValues { (_, entries) -> Nutrients.sum(entries.map { it.nutrients() }) }
            .filterValues { it.kcal >= 800.0 }
        val rollingBalance = RollingNutritionPlan.outstandingBalance(rollingDays.values.map { eatenDay ->
            RollingNutritionPlan.Amounts(
                kcal = baseTargets.kcal - eatenDay.kcal,
                carbs = baseTargets.carbs - eatenDay.carbs,
                protein = baseTargets.protein - eatenDay.protein,
                fat = baseTargets.fat - eatenDay.fat,
                fibre = baseTargets.fibre - eatenDay.fibre
            )
        })
        val daysRemaining = 8 - java.time.LocalDate.ofEpochDay(today).dayOfWeek.value
        val rollingShare = RollingNutritionPlan.dailyAdjustment(
            rollingBalance, daysRemaining,
            RollingNutritionPlan.Amounts(activityTargets.kcal, activityTargets.carbs, activityTargets.protein, activityTargets.fat, activityTargets.fibre)
        )
        val targets = activityTargets.copy(
            kcal = (activityTargets.kcal + rollingShare.kcal).coerceAtLeast(minimumKcal),
            carbs = (activityTargets.carbs + rollingShare.carbs + rollingShare.kcal / 4.0).coerceAtLeast(activityTargets.carbs * 0.90),
            protein = (activityTargets.protein + rollingShare.protein).coerceAtLeast(activityTargets.protein * 0.90),
            fat = (activityTargets.fat + rollingShare.fat).coerceAtLeast(activityTargets.fat * 0.90),
            fibre = (activityTargets.fibre + rollingShare.fibre).coerceAtLeast(activityTargets.fibre * 0.90),
            notes = (activityTargets.notes + "Rolling nutrition balance is spread over the $daysRemaining remaining day(s) of this week; any unadjusted amount carries forward.").distinct()
        )

        val eatenByMeal = Meal.entries.associateWith { meal ->
            MacroSet.of(Nutrients.sum(todayLogs.filter { it.meal == meal.name }.map { it.nutrients() }))
        }
        val meals = MealPlanner.allocate(MacroSet.of(targets), p.shares(), eatenByMeal)

        // Prediction: from real intake if 7+ complete days in the last 2 weeks, else from the target.
        val recent = fullDays.filterKeys { it >= today - 14 }
        val rho = BodyComposition.energyDensity(BodyComposition.fatMassKg(m.body(latest.trend)))
        val (planned, basis) = if (recent.size >= 7) {
            (m.maintenance(latest.trend) - recent.values.average()) * 7 / rho to "your average logged intake (${recent.size} days)"
        } else targets.plannedKgPerWeek to "your calorie target"
        val prediction = Predictor.predict(m, latest.trend, p.targetWeightKg, Trend.rate(weighIns), planned, basis)

        val lost = p.startWeightKg - latest.trend
        val totalToLose = (p.startWeightKg - p.targetWeightKg).coerceAtLeast(0.01)
        val alerts = mutableListOf<String>()
        if (prediction.weeklyLossKg > 1.0) alerts += "You're losing over 1 kg a week. Check you're eating enough, especially protein."
        val prot7 = logs28.filter { it.epochDay >= today - 7 && it.epochDay < today }.groupBy { it.epochDay }
        if (prot7.size >= 5 && prot7.values.map { d -> d.sumOf { it.protein } }.average() < targets.protein * 0.75)
            alerts += "Protein has averaged under 75 % of target this week."
        uk.matty77o.leanline.engine.Plateau.check(Trend.rate(weighIns), targets.plannedKgPerWeek)?.let { alerts += it }
        if (prot7.size >= 5 && prot7.values.map { d -> d.sumOf { it.sugars } }.average() > targets.sugars * 1.2)
            alerts += "Sugars have been consistently above target this week."
        if (prot7.size >= 5 && prot7.values.map { d -> d.sumOf { it.satFat } }.average() > targets.satFat * 1.2)
            alerts += "Saturated fat has been consistently above target this week."

        return DashboardModel(
            p, latest.actual, latest.trend, trend, WeightAnalysis.explain(p.startWeightKg, trend, m),
            lost, (latest.trend - p.targetWeightKg).coerceAtLeast(0.0), (lost / totalToLose).coerceIn(0.0, 1.0),
            targets, eaten, exp, eaten.kcal - exp.total, meals, prediction, m, day, exSource, fullDays.size, alerts,
            baseTargets.kcal, targets.kcal - baseTargets.kcal, active,
            Glucose.summary(glucose, java.time.LocalDate.ofEpochDay(today).atStartOfDay(Dates.zone).toInstant().toEpochMilli(), System.currentTimeMillis())
        )
    }
}
