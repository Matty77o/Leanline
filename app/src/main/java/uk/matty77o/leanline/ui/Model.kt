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
    minutes, avgHr, claimedKcal, useClaimed, countedInSteps, claimedType != "TOTAL", sessionSteps, ascentM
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
    val glucose: GlucoseSummary?,
    val maxBorrowKcal: Double = 0.0,   // most you can still borrow from tomorrow today
    val borrowedToday: Double = 0.0,   // borrowed from tomorrow today
    val repayingToday: Double = 0.0,   // borrowed yesterday, taken off today
    /** Scales, like for like: first vs latest weigh-in before noon not flagged as after eating. (change kg, first day, latest day) */
    val scaleChange: Triple<Double, Long, Long>? = null,
    /** Real loss on the scales: starting weight minus your latest normal weigh-in (not one flagged as after eating). */
    val actualLostKg: Double = 0.0,
    /** After a holiday season: lower food and more moving until it's burned off. */
    val feastRecovery: uk.matty77o.leanline.engine.FeastDays.Recovery? = null,
    /** Your real calorie burn, learned on the phone from your diary and weight trend (null until there's enough). */
    val realBurn: uk.matty77o.leanline.engine.Learn.Burn? = null,
    /** The formula's maintenance, for comparing with [realBurn]. */
    val formulaMaintenance: Double = 0.0,
    /** Goal date likely range from your real weekly losses (days from today: early, most likely, late), when there's enough. */
    val goalRange: GoalRange? = null
) {
    /** Your weight as the scales say it (latest clean, else latest normal weigh-in). This is what's shown as "your weight". */
    val nowKg get() = profile.startWeightKg - actualLostKg
}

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

data class GoalRange(val earlyDays: Int?, val likelyDays: Int?, val lateDays: Int?, val weeks: Int, val kgPerWeek: Double)

object Calc {
    fun metabolic(p: ProfileEntity, weeklyEx: Double, bodyFat: Double?, strideM: Double? = null, bodyFatMeasured: Boolean = false) =
        Metabolic(p.sexEnum(), Dates.age(p.birthYear), p.heightCm, p.activityEnum(), p.typicalSteps, weeklyEx, bodyFat, strideM, bodyFatMeasured)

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
        strideM: Double? = null,
        takeaway: List<uk.matty77o.leanline.engine.TakeawayPlan.Plan> = emptyList(),
        borrows: List<uk.matty77o.leanline.engine.CalorieBorrow.Borrow> = emptyList(),
        /** True during the 48 hours after a seizure: no calorie deficit, and logging is optional. */
        seizurePause: Boolean = false,
        /** Days touched by a seizure pause: they never feed the weekly balance. */
        pauseDays: Set<Long> = emptySet(),
        /** Treats (+) and forfeits (−) from rewards, by day. The safe minimum still applies. */
        rewardKcal: Map<Long, Double> = emptyMap(),
        /** Calories by day for the last 9 weeks, for learning your real calorie burn. */
        intake63: Map<Long, Double> = emptyMap()
    ): DashboardModel {
        // Later-in-the-day readings count at their empty-stomach equivalent, so a big lunch doesn't look like a gain.
        val weighIns = weights.map { WeighIn(it.epochDay, it.morningKg ?: it.kg, uk.matty77o.leanline.engine.WeighContext.decode(it.context).trendWeight(it.morningKg != null)) }.ifEmpty { listOf(WeighIn(p.startEpochDay, p.startWeightKg)) }
        val trend = Trend.smooth(weighIns)
        val latest = trend.last()
        // A measured body fat only counts for resting energy while it's recent (90 days) and you've said it was measured properly.
        val measuredBf = uk.matty77o.leanline.ui.BodyFatPrefs.measured &&
            weights.lastOrNull { it.bodyFatPct != null }?.let { it.epochDay >= today - 90 } == true
        val bodyFat = weights.lastOrNull { it.bodyFatPct != null }?.bodyFatPct

        // Exercise for planning: real logged average if there's any in the last 4 weeks, otherwise what was given at setup.
        val bodyNow = metabolic(p, 0.0, bodyFat, strideM, measuredBf).body(latest.trend)
        val loggedWeekly = exercises28.map { Exercise.evaluate(bodyNow, it.toInput()) }.filter { it.counted }.sumOf { it.netKcal } / 4.0
        val (weeklyEx, exSource) = if (exercises28.isNotEmpty()) loggedWeekly to "your logged sessions (last 4 weeks)"
        else p.weeklyExerciseKcal to "your setup estimate"
        val m = metabolic(p, weeklyEx, bodyFat, strideM, measuredBf)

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
        // Better still: a Kalman filter over up to 9 weeks of complete days (see Learn.realBurn). When it has enough data it
        // replaces the simple 4-week figure: weekly windows that don't overlap, and gappy weeks count less.
        val formulaMaint = m.maintenance(latest.trend)
        val realBurn = runCatching {
            val full63 = intake63.filterKeys { it < today && it !in pauseDays && !uk.matty77o.leanline.engine.FeastDays.isFeast(it) }.filterValues { it >= 800 }
            val first = full63.keys.minOrNull()
            if (first == null || trend.size < 2) null else {
                // Trend weight on any day: straight line between the weigh-in days either side.
                fun trendOn(d: Long): Double? {
                    val after = trend.firstOrNull { it.epochDay >= d } ?: return null
                    val before = trend.lastOrNull { it.epochDay <= d } ?: return null
                    if (after.epochDay == before.epochDay) return before.trend
                    if (after.epochDay - before.epochDay > 14) return null // too long without weighing
                    return before.trend + (after.trend - before.trend) * (d - before.epochDay) / (after.epochDay - before.epochDay)
                }
                val days = (maxOf(first, today - 63)..today).toList()
                uk.matty77o.leanline.engine.Learn.realBurn(formulaMaint, full63, days.mapNotNull { d -> trendOn(d)?.let { d to it } }.toMap(),
                    BodyComposition.energyDensity(BodyComposition.fatMassKg(m.body(latest.trend))), days.first(), today)
            }
        }.getOrNull()
        val observedDays = if (realBurn != null) realBurn.days else fullDays.size
        if (realBurn != null) observed = realBurn.kcal
        val overrides = Overrides(p.overrideKcal, p.overrideProtein, p.overrideFat, p.overrideCarbs)
        val health = p.healthProfile()
        // Under-18s: no deficit at all. Eating-disorder history: no faster than the gentle pace, no borrowing,
        // no calorie penalties and no feast burn-off. See Safeguards.
        val minor = uk.matty77o.leanline.engine.Safeguards.isMinor(p.birthYear)
        val guarded = minor || health.eatingDisorderHistory
        val pace = uk.matty77o.leanline.engine.Safeguards.pace(p.goalKgPerWeek, minor, health.eatingDisorderHistory)
        val borrowsSafe = if (guarded) emptyList() else borrows
        val rewardSafe = if (guarded) rewardKcal.filterValues { it > 0 } else rewardKcal
        // Weight going up after starting a medicine linked to gain: a little less food (where safe) and more activity.
        val medGain = uk.matty77o.leanline.engine.MedGain.assess(uk.matty77o.leanline.engine.MedWeight.entries(health.medications) +
            uk.matty77o.leanline.engine.MedWeight.entries(health.type1.insulinTypes) + uk.matty77o.leanline.engine.MedWeight.entries(health.type2.otherMeds),
            trend, pace, today, health, p.usesInsulin)
        val baseTargets = TargetCalculator.compute(m, latest.trend, p.targetWeightKg, pace, observed, observedDays, overrides, health = health,
            medicineKcal = medGain?.extraKcal ?: 0.0)
        // Going over is only balanced across the week if the person chose that, and only while losing weight.
        // Muscle gain and maintenance are never cut back; leftover allowance is only passed on while losing weight.
        val deficitMode = baseTargets.mode == uk.matty77o.leanline.engine.HealthProfile.EnergyMode.LOSE ||
            baseTargets.mode == uk.matty77o.leanline.engine.HealthProfile.EnergyMode.RECOMPOSITION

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
        // Feast days (Christmas, Hogmanay, Easter, Eid, Burns Night…): calories are blocked off. See FeastDays.
        val feast = uk.matty77o.leanline.engine.FeastDays.on(today)
        val isChristmasExcused = feast != null
        val eatenByDay = allLogs.groupBy { it.epochDay }.mapValues { (_, e) -> e.sumOf { it.kcal } }
        // Never with a history of eating disorders (no hard cuts), when maintaining (pregnancy) or with a fixed target.
        val shareFeast = uk.matty77o.leanline.engine.FeastDays.recoveryOn && !guarded && p.overrideKcal == null && deficitMode
        // After a holiday season: food at the safe minimum and more moving until the (assumed) extra is burned off.
        fun feastRecovery(d: Long) = if (shareFeast && d !in pauseDays)
            uk.matty77o.leanline.engine.FeastDays.recoveryKcal(d, eatenByDay, baseTargets.kcal, minimumKcal, p.insulin()) else 0.0
        val recovery = if (shareFeast && today !in pauseDays)
            uk.matty77o.leanline.engine.FeastDays.recovery(today, eatenByDay, baseTargets.kcal, minimumKcal, p.insulin()) else null
        val weeklyAdjustment = if (p.overrideKcal == null && !isChristmasExcused) uk.matty77o.leanline.engine.WeeklyPlan.adjustment(
            plannedActiveDays, p.activeDayBonusKcal, java.time.LocalDate.ofEpochDay(today).dayOfWeek.value,
            baseTargets.kcal, minimumKcal
        ) else 0.0
        // On a planned active day the plan already expects extra activity, so measured activity only adds
        // what goes beyond the planned bonus (never both). Rest days keep their planned reduction, but
        // unplanned activity still earns its measured bonus.
        val takeawayToday = (if (p.overrideKcal == null) uk.matty77o.leanline.engine.TakeawayPlan.adjustment(today, takeaway, baseTargets.kcal) else 0.0) +
            uk.matty77o.leanline.engine.CalorieBorrow.adjustment(today, borrowsSafe) + (rewardSafe[today] ?: 0.0)
        val combinedAdjustment = (if (weeklyAdjustment > 0) maxOf(bonus, weeklyAdjustment) else bonus + weeklyAdjustment) + takeawayToday
        val activityTargets = if (kotlin.math.abs(combinedAdjustment) > 0.5)
            TargetCalculator.withActivityAdjustment(baseTargets, combinedAdjustment)
        else baseTargets

        // Rolling balance for THIS week only (Monday to yesterday). Each past day is compared with what that
        // day allowed (typical-day budget + weekly plan + logged workouts), so eating more on an active day
        // isn't treated as overeating. Only reasonably complete logged days count; unlogged days are unknown.
        // Calories only: the change goes through carbohydrate so the macros still add up to the calorie target.
        val todayDate = java.time.LocalDate.ofEpochDay(today)
        val monday = todayDate.with(java.time.DayOfWeek.MONDAY).toEpochDay()
        val bodyForEx = m.body(latest.trend)
        val rollingKcal = allLogs.filter { it.epochDay >= maxOf(monday, p.startEpochDay) && it.epochDay < today && !uk.matty77o.leanline.engine.FeastDays.isFeast(it.epochDay) && it.epochDay !in pauseDays }
            .groupBy { it.epochDay }.mapValues { (_, e) -> e.sumOf { it.kcal } }
            .filterValues { it >= 800.0 }
            .entries.sumOf { (d, eaten) ->
                val plan = if (p.overrideKcal == null) uk.matty77o.leanline.engine.WeeklyPlan.adjustment(plannedActiveDays, p.activeDayBonusKcal,
                    java.time.LocalDate.ofEpochDay(d).dayOfWeek.value, baseTargets.kcal, minimumKcal) else 0.0
                val workouts = exercises28.filter { it.epochDay == d }.map { uk.matty77o.leanline.engine.Exercise.evaluate(bodyForEx, it.toInput()) }
                    .filter { it.counted }.sumOf { it.netKcal } / 0.9
                val allowed = baseTargets.kcal + (if (plan > 0) maxOf(plan, workouts) else plan + workouts) +
                    (if (p.overrideKcal == null) uk.matty77o.leanline.engine.TakeawayPlan.adjustment(d, takeaway, baseTargets.kcal) else 0.0) +
                    uk.matty77o.leanline.engine.CalorieBorrow.adjustment(d, borrowsSafe) + (rewardSafe[d] ?: 0.0) - feastRecovery(d)
                allowed - eaten
            }
        // Feast days never reduce their own target or feed the rolling balance. What was eaten above a normal
        // day is shared over the week after (at most 10% a day); see FeastDays.recoveryKcal.
        val recoveryToday = feastRecovery(today)
        val daysRemaining = 8 - todayDate.dayOfWeek.value
        val rollingShare = (if (p.overrideKcal == null && !isChristmasExcused && deficitMode && !guarded) RollingNutritionPlan.dailyAdjustment(
            RollingNutritionPlan.Amounts(kcal = rollingKcal),
            daysRemaining, RollingNutritionPlan.Amounts(kcal = activityTargets.kcal)
        ).kcal else 0.0).let { if (it < 0 && !health.balanceOverspend) 0.0 else it }
        val finalKcal = (activityTargets.kcal + rollingShare - recoveryToday).coerceAtLeast(minimumKcal)
        val applied = finalKcal - activityTargets.kcal
        val targetsBeforePause = if (kotlin.math.abs(applied) < 0.5) activityTargets else {
            val carbs = (activityTargets.carbs + applied / 4.0).coerceAtLeast(0.0)
            activityTargets.copy(kcal = finalKcal, carbs = carbs, sugars = minOf(90.0 * finalKcal / 2000.0, carbs),
                notes = (activityTargets.notes + listOfNotNull(
                    if (rollingShare > 0.5) "+${f0(rollingShare)} kcal today from food allowance left over earlier this week (spread over the $daysRemaining day(s) left; resets each Monday)."
                    else if (rollingShare < -0.5) "−${f0(-rollingShare)} kcal today to balance going over earlier this week (spread over the $daysRemaining day(s) left, at most 10% a day; resets each Monday)."
                    else null,
                    recovery?.let { r -> "Burning off ${r.feastNames.joinToString(" and ")}: day ${r.dayNo} of ${r.days}. Food is down by ${f0(r.cutKcal)} kcal " +
                        (if (p.insulin()) "(kept small because you use insulin) " else "(to the safe minimum, never below) ") +
                        "and the Move goals are higher to burn about ${f0(r.extraBurnKcal)} kcal more a day." })).distinct())
        }.let { t -> if (feast == null) t else t.copy(notes = (t.notes + "${feast.emoji} ${feast.name}: calories are blocked off today. Your target isn't cut, nothing counts against your week, and there are no forfeits.").distinct()) }

        // After a seizure: no deficit until the 48-hour pause ends. The target goes up to maintenance (plus today's
        // activity), never down, and nothing eaten now is balanced out later.
        val targets = if (!seizurePause) targetsBeforePause else {
            val maintain = baseTargets.maintenanceKcal + bonus
            val up = (maintain - targetsBeforePause.kcal).coerceAtLeast(0.0)
            val carbs = targetsBeforePause.carbs + up / 4.0
            targetsBeforePause.copy(kcal = targetsBeforePause.kcal + up, carbs = carbs, deficitKcal = 0.0,
                sugars = maxOf(targetsBeforePause.sugars, minOf(90.0 * (targetsBeforePause.kcal + up) / 2000.0, carbs)),
                notes = (targetsBeforePause.notes + "No calorie deficit for 48 hours after a seizure: today's target is your maintenance. Logging is optional, and nothing eaten now is balanced out later.").distinct())
        }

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
        // Likely range for the goal date: bootstrap of your real weekly losses over up to 12 weeks (Learned.rateRange).
        val goalRange = runCatching {
            if (trend.size < 2) null else {
                fun on(d: Long): Double? {
                    val a = trend.lastOrNull { it.epochDay <= d } ?: return null; val b = trend.firstOrNull { it.epochDay >= d } ?: return null
                    return if (a.epochDay == b.epochDay) a.trend else if (b.epochDay - a.epochDay > 14) null
                    else a.trend + (b.trend - a.trend) * (d - a.epochDay) / (b.epochDay - a.epochDay)
                }
                val last = trend.last().epochDay
                val weekly = (12 downTo 1).mapNotNull { k -> val x = on(last - 7L * k); val y = on(last - 7L * (k - 1)); if (x != null && y != null) x - y else null }
                uk.matty77o.leanline.engine.Learned.rateRange(weekly)?.let { r ->
                    fun days(rate: Double) = if (rate <= 0.01) null else Predictor.simulate(m, latest.trend, p.targetWeightKg, rate, "").daysToTarget
                    GoalRange(days(r.high), days(r.mid), days(r.low), r.weeks, r.mid)
                }
            }
        }.getOrNull()

        val lost = p.startWeightKg - latest.trend
        val totalToLose = (p.startWeightKg - p.targetWeightKg).coerceAtLeast(0.01)
        val alerts = mutableListOf<String>()
        medGain?.let { alerts += it.message }
        if (prediction.weeklyLossKg > 1.0) alerts += "You're losing over 1 kg a week. Check you're eating enough, especially protein."
        val prot7 = logs28.filter { it.epochDay >= today - 7 && it.epochDay < today }.groupBy { it.epochDay }
        if (prot7.size >= 5 && prot7.values.map { d -> d.sumOf { it.protein } }.average() < targets.protein * 0.75)
            alerts += "Protein has averaged under 75% of target this week."
        val medGainNames = p.healthProfile().let { hp -> uk.matty77o.leanline.engine.MedWeight.summary(uk.matty77o.leanline.engine.MedWeight.offline(
            uk.matty77o.leanline.engine.MedWeight.allNames(hp, p.usesInsulin)).filter { it.effect == uk.matty77o.leanline.engine.MedWeight.Effect.GAIN }) }
        uk.matty77o.leanline.engine.Plateau.check(Trend.rate(weighIns), targets.plannedKgPerWeek, medGainNames.takeIf { medGain == null })?.let { alerts += it }
        if (prot7.size >= 5 && prot7.values.map { d -> d.sumOf { it.sugars } }.average() > targets.sugars * 1.2)
            alerts += "Sugars have been consistently above target this week."
        if (prot7.size >= 5 && prot7.values.map { d -> d.sumOf { it.satFat } }.average() > targets.satFat * 1.2)
            alerts += "Saturated fat has been consistently above target this week."

        val mornings = weights.filter { uk.matty77o.leanline.engine.WeighContext.decode(it.context).let { c -> c.clean || (it.morningKg == null && c.emptyStomach != false && it.minuteOfDay < 12 * 60) } }.sortedWith(compareBy({ it.epochDay }, { it.minuteOfDay }))
        val scaleChange = if (mornings.size >= 2 && mornings.last().epochDay > mornings.first().epochDay)
            Triple(mornings.first().kg - mornings.last().kg, mornings.first().epochDay, mornings.last().epochDay) else null
        return DashboardModel(
            p, latest.actual, latest.trend, trend, WeightAnalysis.explain(p.startWeightKg, trend, m),
            lost, (latest.trend - p.targetWeightKg).coerceAtLeast(0.0), (lost / totalToLose).coerceIn(0.0, 1.0),
            targets, eaten, exp, eaten.kcal - exp.total, meals, prediction, m, day, exSource, fullDays.size, alerts,
            baseTargets.kcal, targets.kcal - baseTargets.kcal, active,
            Glucose.summary(glucose, java.time.LocalDate.ofEpochDay(today).atStartOfDay(Dates.zone).toInstant().toEpochMilli(), System.currentTimeMillis()),
            if (guarded) 0.0 else uk.matty77o.leanline.engine.CalorieBorrow.maxToday(today, borrows,
                baseTargets.kcal + (if (p.overrideKcal == null) uk.matty77o.leanline.engine.WeeklyPlan.adjustment(plannedActiveDays, p.activeDayBonusKcal,
                    java.time.LocalDate.ofEpochDay(today + 1).dayOfWeek.value, baseTargets.kcal, minimumKcal) else 0.0) +
                    (if (p.overrideKcal == null) uk.matty77o.leanline.engine.TakeawayPlan.adjustment(today + 1, takeaway, baseTargets.kcal) else 0.0),
                minimumKcal),
            borrows.filter { it.day == today }.sumOf { it.kcal },
            borrows.filter { it.day + 1 == today }.sumOf { it.kcal },
            scaleChange = scaleChange,
            feastRecovery = recovery,
            realBurn = realBurn, formulaMaintenance = formulaMaint, goalRange = goalRange,
            // Your latest clean weigh-in if you've done one in the last 4 days, else your latest normal one.
            actualLostKg = p.startWeightKg - (weights.filter { uk.matty77o.leanline.engine.WeighContext.decode(it.context).clean && it.epochDay >= today - 3 }.maxWithOrNull(compareBy({ it.epochDay }, { it.minuteOfDay }))?.kg
                ?: weights.filter { it.morningKg == null && uk.matty77o.leanline.engine.WeighContext.decode(it.context).emptyStomach != false }.maxWithOrNull(compareBy({ it.epochDay }, { it.minuteOfDay }))?.kg
                ?: weights.maxWithOrNull(compareBy({ it.epochDay }, { it.minuteOfDay }))?.let { it.morningKg ?: it.kg } ?: p.startWeightKg)
        )
    }
}
