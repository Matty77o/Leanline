package uk.matty77o.leanline.ui

import uk.matty77o.leanline.data.DayEntity
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.ExerciseEntity
import uk.matty77o.leanline.data.FoodLogEntity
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
    minutes, avgHr, claimedKcal, useClaimed, countedInSteps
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
    val alerts: List<String>
)

object Calc {
    fun metabolic(p: ProfileEntity, weeklyEx: Double, bodyFat: Double?) =
        Metabolic(p.sexEnum(), Dates.age(p.birthYear), p.heightCm, p.activityEnum(), p.typicalSteps, weeklyEx, bodyFat)

    fun dashboard(
        p: ProfileEntity,
        weights: List<WeightEntity>,
        todayLogs: List<FoodLogEntity>,
        day: DayEntity?,
        todayExercises: List<ExerciseEntity>,
        logs28: List<FoodLogEntity>,
        exercises28: List<ExerciseEntity>,
        today: Long
    ): DashboardModel {
        val weighIns = weights.map { WeighIn(it.epochDay, it.kg) }.ifEmpty { listOf(WeighIn(p.startEpochDay, p.startWeightKg)) }
        val trend = Trend.smooth(weighIns)
        val latest = trend.last()
        val bodyFat = weights.lastOrNull { it.bodyFatPct != null }?.bodyFatPct

        // Exercise for planning: real logged average if there's any in the last 4 weeks, otherwise what was given at setup.
        val bodyNow = metabolic(p, 0.0, bodyFat).body(latest.trend)
        val loggedWeekly = exercises28.map { Exercise.evaluate(bodyNow, it.toInput()) }.filter { it.counted }.sumOf { it.netKcal } / 4.0
        val (weeklyEx, exSource) = if (exercises28.isNotEmpty()) loggedWeekly to "your logged sessions (last 4 weeks)"
        else p.weeklyExerciseKcal to "your setup estimate"
        val m = metabolic(p, weeklyEx, bodyFat)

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
        val targets = TargetCalculator.compute(m, latest.trend, p.targetWeightKg, p.goalKgPerWeek, observed, fullDays.size,
            Overrides(p.overrideKcal, p.overrideProtein, p.overrideFat, p.overrideCarbs))

        val eaten = Nutrients.sum(todayLogs.map { it.nutrients() })
        val exp = Expenditure.day(DayInput(m.body(latest.trend), m.activity, day?.steps, p.typicalSteps, day?.sleepHours,
            todayExercises.map { it.toInput() }, eaten.protein, eaten.carbs, eaten.fat, eaten.alcohol))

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
        if (prot7.size >= 5 && prot7.values.map { d -> d.sumOf { it.satFat } }.average() > targets.satFat * 1.2)
            alerts += "Saturated fat has been consistently above target this week."

        return DashboardModel(
            p, latest.actual, latest.trend, trend, WeightAnalysis.explain(p.startWeightKg, trend, m),
            lost, (latest.trend - p.targetWeightKg).coerceAtLeast(0.0), (lost / totalToLose).coerceIn(0.0, 1.0),
            targets, eaten, exp, eaten.kcal - exp.total, meals, prediction, m, day, exSource, fullDays.size, alerts
        )
    }
}
