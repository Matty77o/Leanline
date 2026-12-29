package uk.matty77o.leanline.engine

import kotlin.math.max
import kotlin.math.min

/** Everything needed to model energy needs as weight changes. */
data class Metabolic(
    val sex: Sex,
    val ageYears: Int,
    val heightCm: Double,
    val activity: ActivityLevel,
    val typicalSteps: Int,
    val weeklyExerciseNetKcal: Double,
    val bodyFatPct: Double? = null,
    val strideM: Double? = null,
    val bodyFatMeasured: Boolean = false
) {
    fun body(weightKg: Double) = Body(sex, ageYears, heightCm, weightKg, bodyFatPct, strideM, bodyFatMeasured)

    /** Expenditure excluding the thermic effect of food. */
    fun nonTefExpenditure(weightKg: Double): Double {
        val b = body(weightKg)
        return Energy.resting(b) + Energy.bmrMifflin(b) * activity.nonStepNeatFraction +
            Energy.walkingNetKcal(typicalSteps, b) + weeklyExerciseNetKcal / 7.0
    }

    /** Maintenance intake: the intake whose own ~10% digestion cost closes the gap. */
    fun maintenance(weightKg: Double) = nonTefExpenditure(weightKg) / 0.9
}

data class Targets(
    val kcal: Double,
    val protein: Double,
    val fat: Double,
    val satFat: Double,
    val carbs: Double,
    val sugars: Double,
    val fibre: Double,
    val salt: Double,
    val maintenanceKcal: Double,
    val deficitKcal: Double,
    val plannedKgPerWeek: Double,
    val notes: List<String>,
    /** Drinks per day, ml (water, tea, coffee, milk all count). */
    val waterMl: Double = 0.0,
    val mode: HealthProfile.EnergyMode = HealthProfile.EnergyMode.LOSE
) {
    /** Energy implied by the macro targets (should equal kcal). */
    val reconciledKcal get() = 4 * protein + 9 * fat + 4 * carbs + 2 * fibre
    fun pct(gramsKcal: Double) = if (kcal > 0) gramsKcal / kcal * 100 else 0.0
}

data class Overrides(val kcal: Double? = null, val protein: Double? = null, val fat: Double? = null, val carbs: Double? = null)

object TargetCalculator {
    /**
     * @param observedTdee expenditure implied by your own intake and weight trend, if there's enough data.
     * @param observedDays number of days with intake logged behind [observedTdee].
     */
    fun compute(
        m: Metabolic,
        weightKg: Double,
        targetKg: Double,
        goalKgPerWeek: Double,
        observedTdee: Double? = null,
        observedDays: Int = 0,
        overrides: Overrides = Overrides(),
        /** Today's expenditure minus what the plan assumes for a typical day (more steps or a workout → positive). */
        activityAdjustKcal: Double = 0.0,
        /** Goals and health: decide deficit, surplus or maintenance, the protein level and fluids. */
        health: HealthProfile = HealthProfile(),
        /** Extra deficit after weight gain linked to a medicine (MedGain), still inside the caps below. */
        medicineKcal: Double = 0.0
    ): Targets {
        val notes = mutableListOf<String>()
        val mode = health.energyMode(weightKg, targetKg)
        var maint = m.maintenance(weightKg)
        if (observedTdee != null && observedDays >= 14) {
            val w = min(1.0, observedDays / 28.0) * 0.7
            notes += "Maintenance blends the formula (${fmt(maint, 0)} kcal) with what your own logs and weight trend show " +
                "(${fmt(observedTdee, 0)} kcal), ${fmt(w * 100, 0)}% weight on your data."
            maint = (1 - w) * maint + w * observedTdee
        }
        val b = m.body(weightKg)
        val fatKg = BodyComposition.fatMassKg(b)
        val rho = BodyComposition.energyDensity(fatKg)

        var deficit = when (mode) {
            HealthProfile.EnergyMode.LOSE -> goalKgPerWeek * rho / 7.0
            HealthProfile.EnergyMode.RECOMPOSITION -> {
                notes += "Fat loss while keeping muscle: a gentler deficit (at most 15% of maintenance) with higher protein."
                min(goalKgPerWeek * rho / 7.0, 0.15 * maint)
            }
            HealthProfile.EnergyMode.LEAN_GAIN -> {
                val surplus = (0.07 * maint).coerceIn(150.0, 300.0)
                notes += "Building muscle with a small surplus (+${fmt(surplus, 0)} kcal) to support training while limiting fat gain."
                -surplus
            }
            HealthProfile.EnergyMode.MAINTAIN_AFTER_LOSS -> {
                notes += if (weightKg <= targetKg && (HealthProfile.Goal.LOSE_WEIGHT in health.goals || HealthProfile.Goal.RECOMPOSITION in health.goals))
                    "You've reached your target, so there's no deficit any more: these are maintenance targets to help you keep it off."
                else "Keeping weight off: maintenance calories, no deficit. Small ups and downs on the scales are normal."
                0.0
            }
            HealthProfile.EnergyMode.MAINTAIN -> {
                notes += if (health.pregnancyRelated) "No calorie deficit during pregnancy, breastfeeding or with gestational diabetes. Follow your midwife or diabetes team's advice."
                else if (health.goals.isEmpty() && weightKg <= targetKg) "You're at or below your target, so targets are set for maintenance."
                else "Maintenance targets: balanced eating with no deficit."
                0.0
            }
        }

        if (medicineKcal > 0 && mode != HealthProfile.EnergyMode.LEAN_GAIN && !health.pregnancyRelated) {
            deficit += medicineKcal
            notes += "${fmt(medicineKcal, 0)} kcal a day less to counter weight gain since starting a medicine linked to it."
        }
        val maxDeficit = 0.25 * maint
        if (deficit > maxDeficit) {
            deficit = maxDeficit
            notes += "Deficit capped at 25% of maintenance to keep loss sustainable."
        }
        val floor = if (m.sex == Sex.MALE) 1500.0 else 1200.0
        if (maint - deficit < floor) {
            deficit = max(0.0, maint - floor)
            notes += "Calories kept at or above ${fmt(floor, 0)} kcal, the usual safe minimum without medical supervision."
        }
        var kcal = maint - deficit
        if (overrides.kcal != null) { kcal = overrides.kcal; notes += "Calorie target set manually (recommended: ${fmt(maint - deficit, 0)} kcal)." }
        else if (activityAdjustKcal != 0.0) {
            val before = kcal
            kcal = max(floor, kcal + activityAdjustKcal)
            notes += if (kcal >= before) "Today's allowance is increased by ${fmt(kcal - before, 0)} kcal based on your weekly day plan and/or activity above a typical day."
            else "Today's allowance is reduced by ${fmt(before - kcal, 0)} kcal based on your weekly rest-day plan and/or activity below a typical day."
        }

        // Protein by goal: higher when building or keeping muscle in a deficit (sports-nutrition range 1.6–2.2 g/kg),
        // moderate for maintenance and general health (UK reference intake is 0.75 g/kg; a little more helps fullness).
        // At high body weights, a reference weight (BMI 27) stops protein targets climbing unrealistically.
        val refKg = min(weightKg, 27.0 * (m.heightCm / 100) * (m.heightCm / 100))
        val perKg = when (mode) {
            HealthProfile.EnergyMode.RECOMPOSITION -> 2.0
            HealthProfile.EnergyMode.LEAN_GAIN -> 1.8
            HealthProfile.EnergyMode.LOSE -> if (HealthProfile.Goal.BUILD_MUSCLE in health.goals || HealthProfile.Goal.BUILD_STRENGTH in health.goals) 1.8 else 1.6
            else -> if (HealthProfile.Goal.BUILD_MUSCLE in health.goals || HealthProfile.Goal.BUILD_STRENGTH in health.goals) 1.8 else 1.2
        }
        val proteinKg = if (health.goals.isEmpty()) weightKg else refKg
        val protein = overrides.protein ?: min(perKg * proteinKg, (if (perKg >= 1.8) 0.40 else 0.35) * kcal / 4.0)
        val fat = overrides.fat ?: max(0.6 * weightKg, 0.30 * kcal / 9.0)
        val satFat = min(0.10 * kcal / 9.0, if (m.sex == Sex.MALE) 30.0 else 20.0)
        val fibre = 30.0
        val computedCarbs = max(0.0, (kcal - 4 * protein - 9 * fat - 2 * fibre) / 4.0)
        val carbs = overrides.carbs ?: computedCarbs
        if (computedCarbs <= 0.0) notes += "Protein and fat already use the whole calorie target - check your overrides."
        val sugars = min(90.0 * kcal / 2000.0, carbs)
        val planned = deficit * 7.0 / rho
        // Drinks: about 80% of the EFSA adequate total water intake (2.5 L men, 2.0 L women) comes from drinks,
        // with EFSA's extra for pregnancy (+300 ml) and breastfeeding (+700 ml).
        var water = if (m.sex == Sex.MALE) 2000.0 else 1600.0
        if (health.pregnant) water += 300.0
        if (health.breastfeeding) water += 700.0
        if (health.glucoseRelevant) notes += "Carbohydrate and sugar targets are general guides, not part of your diabetes care plan. Follow your diabetes team's advice for carbs and insulin."
        return Targets(kcal, protein, fat, satFat, carbs, sugars, fibre, 6.0, maint, deficit, planned, notes, water, mode)
    }

    /**
     * Applies a day-specific calorie change without moving the protein and fat anchors.
     * Carbohydrate absorbs the change so active/rest-day macro budgets reconcile to energy,
     * while a balanced weekly calorie plan also keeps weekly protein and fat totals stable.
     */
    fun withActivityAdjustment(base: Targets, requestedKcal: Double): Targets {
        if (!requestedKcal.isFinite() || requestedKcal == 0.0 || base.kcal <= 0.0) return base
        // Never create a negative carbohydrate target on a low-calorie rest day.
        val applied = requestedKcal.coerceAtLeast(-base.carbs.coerceAtLeast(0.0) * 4.0)
        if (kotlin.math.abs(applied) < 0.0001) return base
        val kcal = (base.kcal + applied).coerceAtLeast(0.0)
        val carbs = (base.carbs + applied / 4.0).coerceAtLeast(0.0)
        val satFat = if (base.satFat > 0.0) min(base.satFat, base.satFat * (kcal / base.kcal)) else 0.0
        val sugars = min(90.0 * kcal / 2000.0, carbs)
        val note = "Daily activity adjustment is allocated through carbohydrate; protein and fat targets stay steady across the weekly plan."
        return base.copy(kcal = kcal, carbs = carbs, satFat = satFat, sugars = sugars,
            notes = (base.notes + note).distinct())
    }

    /** Maintenance implied by real data: average intake plus the energy of tissue actually lost. */
    fun observedTdee(meanIntakeKcal: Double, trendLossKg: Double, days: Int, fatKg: Double): Double? {
        if (days < 7) return null
        return meanIntakeKcal + trendLossKg * BodyComposition.energyDensity(fatKg) / days
    }
}
