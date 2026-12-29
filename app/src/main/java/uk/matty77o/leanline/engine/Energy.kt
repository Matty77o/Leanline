package uk.matty77o.leanline.engine

import kotlin.math.max
import kotlin.math.pow

enum class Sex { MALE, FEMALE }

/** How a figure was obtained. Shown next to every component so estimates are never presented as measurements. */
enum class Basis(val label: String) {
    MEASURED("Measured"),
    ESTIMATED("Estimated"),
    INCLUDED("Already included in resting"),
    EXCLUDED("Not added (would double-count)")
}

/** Non-step everyday movement (standing, chores, fidgeting) as a fraction of BMR. Steps are counted separately. */
enum class ActivityLevel(val label: String, val nonStepNeatFraction: Double) {
    MOSTLY_SITTING("Mostly sitting", 0.10),
    MIXED("Mix of sitting and standing", 0.20),
    ON_FEET("On my feet most of the day", 0.30),
    MANUAL("Physical / manual work", 0.40)
}

enum class Intensity(val label: String) { LOW("Light"), MODERATE("Moderate"), VIGOROUS("Vigorous") }

/**
 * Metabolic equivalents from the Compendium of Physical Activities (approximate values for each intensity).
 * stepBased = the activity is normally picked up by the step counter, so its energy is counted via steps instead.
 */
enum class ExerciseType(val label: String, val metLow: Double, val metMid: Double, val metHigh: Double, val stepBased: Boolean) {
    WALKING("Walking", 2.8, 3.5, 5.0, true),
    RUNNING("Running", 7.0, 9.8, 12.8, true),
    HIKING("Hiking", 5.3, 6.0, 7.8, true),
    CYCLING("Cycling", 4.0, 6.8, 10.0, false),
    SWIMMING("Swimming", 5.8, 7.0, 9.8, false),
    WEIGHTS("Weight training", 3.5, 5.0, 6.0, false),
    HOME_WORKOUT("Home workout / HIIT", 3.8, 5.5, 8.0, false),
    GYM_CIRCUIT("Gym circuit", 4.3, 6.0, 8.0, false),
    ROWING("Rowing machine", 4.8, 7.0, 8.5, false),
    ELLIPTICAL("Elliptical", 4.6, 5.0, 7.0, false),
    FOOTBALL("Football", 7.0, 8.0, 10.0, false),
    DANCING("Dancing", 4.5, 5.5, 7.8, false),
    YOGA("Yoga / stretching", 2.3, 2.5, 3.0, false),
    OTHER("Other", 3.5, 5.0, 7.0, false);

    fun met(i: Intensity) = when (i) { Intensity.LOW -> metLow; Intensity.MODERATE -> metMid; Intensity.VIGOROUS -> metHigh }
}

data class Body(val sex: Sex, val ageYears: Int, val heightCm: Double, val weightKg: Double, val bodyFatPct: Double? = null, val strideM: Double? = null,
                /** True only when the body-fat % came from a proper measurement (DEXA, Bod Pod, callipers by a professional). */
                val bodyFatMeasured: Boolean = false)

object Energy {
    const val KJ_PER_KCAL = 4.184

    /** Mifflin-St Jeor resting energy (kcal/day). */
    fun bmrMifflin(b: Body): Double =
        10.0 * b.weightKg + 6.25 * b.heightCm - 5.0 * b.ageYears + if (b.sex == Sex.MALE) 5.0 else -161.0

    /** Katch-McArdle, used only when a body-fat % is available. */
    fun bmrKatch(leanKg: Double): Double = 370.0 + 21.6 * leanKg

    /** Resting energy. Breathing, heart, brain, organs and temperature upkeep are all inside this figure. */
    fun resting(b: Body): Double {
        val bf = b.bodyFatPct?.takeIf { b.bodyFatMeasured && it in 5.0..60.0 } ?: return bmrMifflin(b)
        // With a properly measured body fat, lean mass says more about resting energy than weight alone does.
        // Half Mifflin-St Jeor, half Katch-McArdle: both are validated, and averaging limits the effect of either one's error.
        return (bmrMifflin(b) + bmrKatch(b.weightKg * (1 - bf / 100.0))) / 2.0
    }

    fun strideMetres(sex: Sex, heightCm: Double) = heightCm / 100.0 * if (sex == Sex.MALE) 0.415 else 0.413

    fun stepsToKm(steps: Int, sex: Sex, heightCm: Double) = steps * strideMetres(sex, heightCm) / 1000.0

    /** Net (above resting) walking cost ≈ 0.5 kcal per kg per km. */
    fun stepsToKm(steps: Int, b: Body) = steps * (b.strideM ?: strideMetres(b.sex, b.heightCm)) / 1000.0
    fun walkingNetKcal(steps: Int, b: Body): Double = 0.5 * b.weightKg * stepsToKm(steps, b)

    /** Gross exercise energy from METs (1 MET ≈ 1 kcal/kg/h). */
    fun exerciseGrossKcal(met: Double, weightKg: Double, minutes: Double) = met * weightKg * minutes / 60.0

    /** Net exercise energy: gross minus the resting energy that would have been used anyway. */
    fun exerciseNetKcal(met: Double, weightKg: Double, minutes: Double) = max(0.0, met - 1.0) * weightKg * minutes / 60.0

    /** Keytel et al. (2005) heart-rate equation, gross kcal. Valid roughly for HR 90-150 during steady exercise. */
    fun keytelGrossKcal(b: Body, avgHr: Double, minutes: Double): Double {
        val kjPerMin = if (b.sex == Sex.MALE)
            -55.0969 + 0.6309 * avgHr + 0.1988 * b.weightKg + 0.2017 * b.ageYears
        else
            -20.4022 + 0.4472 * avgHr - 0.1263 * b.weightKg + 0.074 * b.ageYears
        return max(0.0, kjPerMin / KJ_PER_KCAL * minutes)
    }

    fun restingDuring(b: Body, minutes: Double) = resting(b) / 1440.0 * minutes

    /** Thermic effect of food from logged macros: protein ~25%, carbohydrate ~7.5%, fat ~2%, alcohol ~15% of their energy. */
    fun thermicEffect(proteinG: Double, carbsG: Double, fatG: Double, alcoholG: Double = 0.0): Double =
        proteinG * 4.0 * 0.25 + carbsG * 4.0 * 0.075 + fatG * 9.0 * 0.02 + alcoholG * 7.0 * 0.15

    /** Energy used while asleep: part of resting energy, never added on top. */
    fun sleepKcal(b: Body, hours: Double) = resting(b) / 24.0 * hours
}

data class ExerciseInput(
    val type: ExerciseType,
    val intensity: Intensity,
    val minutes: Double,
    val avgHr: Double? = null,
    val claimedKcal: Double? = null,
    val useClaimed: Boolean = false,
    /** True when the step counter already recorded this activity (walks, runs, hikes). */
    val countedInSteps: Boolean = type.stepBased,
    /** Fitness apps usually report ACTIVE calories (above resting); some show TOTAL. */
    val claimedIsActive: Boolean = true,
    /** Steps the step counter recorded during this session (already in the day's step calories). */
    val sessionSteps: Int? = null,
    /** Metres climbed (GPS), for walks and runs: the step calories assume flat ground. */
    val ascentM: Double? = null
)

data class ExerciseResult(
    val grossKcal: Double,
    val netKcal: Double,
    val method: String,
    val counted: Boolean,
    val check: ClaimCheck?,
    /** Calories taken off because the session's steps are already counted in the day's steps. */
    val stepOverlapKcal: Double = 0.0,
    /** Extra for climbing on a walk or run (its flat part is in the day's steps). */
    val climbKcal: Double = 0.0
)

enum class ClaimVerdict(val label: String) {
    PLAUSIBLE("Looks reasonable"), HIGH("Higher than expected"), LOW("Lower than expected")
}

data class ClaimCheck(val claimed: Double, val expectedLow: Double, val expectedHigh: Double, val verdict: ClaimVerdict, val active: Boolean) {
    /** Plain-English reasons, shown on the workout detail screen. */
    val reasons: List<String> get() = when (verdict) {
        ClaimVerdict.PLAUSIBLE -> listOf("The app's figure is within the range expected for this activity, duration and your weight.")
        ClaimVerdict.LOW -> listOf(
            "The effort may have been lighter than the intensity chosen. Try setting it to Light.",
            "The app may have paused recording, so its time is shorter than the session.",
            if (active) "Fitness apps count only calories above resting, which is lower than total burn." else "Check whether the app's figure is active or total calories.",
            "Watches often underestimate strength and gym work because your heart rate doesn't rise much."
        )
        ClaimVerdict.HIGH -> listOf(
            "The effort may have been harder than the intensity chosen. Try Vigorous.",
            if (active) "Check this is active calories. Total calories include resting energy and look bigger." else "Total calories include resting energy you'd burn anyway, so only the part above resting is added.",
            "Gym machines and some apps are known to overestimate, often by 20-40%.",
            "If the app's duration includes warm-up or rests, enter the same duration here."
        )
    }
}

object Exercise {
    /** Expected range for what an app would report: active (above resting) or total. */
    fun expectedRange(b: Body, e: ExerciseInput, active: Boolean, hrGross: Double?): Pair<Double, Double> {
        val rest = Energy.restingDuring(b, e.minutes)
        fun conv(gross: Double) = if (active) maxOf(0.0, gross - rest) else gross
        var low = conv(Energy.exerciseGrossKcal(e.type.metLow, b.weightKg, e.minutes)) * 0.75
        var high = conv(Energy.exerciseGrossKcal(e.type.metHigh, b.weightKg, e.minutes)) * 1.25
        if (hrGross != null) { low = minOf(low, conv(hrGross) * 0.75); high = maxOf(high, conv(hrGross) * 1.25) }
        return low to high
    }

    fun evaluate(b: Body, e: ExerciseInput): ExerciseResult {
        val hrGross = e.avgHr?.takeIf { it in 80.0..200.0 }?.let { Energy.keytelGrossKcal(b, it, e.minutes) }
        val metGross = Energy.exerciseGrossKcal(e.type.met(e.intensity), b.weightKg, e.minutes)
        val restDuring = Energy.restingDuring(b, e.minutes)
        val check = e.claimedKcal?.let { claimed ->
            val (low, high) = expectedRange(b, e, e.claimedIsActive, hrGross)
            // Compared as whole kcal, the way the range is shown, so "6 kcal, expected 1-6" never counts as too high
            val c = kotlin.math.round(claimed)
            val v = when { c > kotlin.math.round(high) -> ClaimVerdict.HIGH; c < kotlin.math.round(low) -> ClaimVerdict.LOW; else -> ClaimVerdict.PLAUSIBLE }
            ClaimCheck(claimed, low, high, v, e.claimedIsActive)
        }
        val (gross, method) = when {
            e.useClaimed && e.claimedKcal != null ->
                (if (e.claimedIsActive) e.claimedKcal + restDuring else e.claimedKcal) to "Your app's figure (you chose to use it)"
            hrGross != null -> hrGross to "Heart-rate estimate (Keytel equation)"
            else -> metGross to "MET estimate (${e.type.label}, ${e.intensity.label.lowercase()})"
        }
        val net0 = max(0.0, gross - restDuring)
        // Walks and runs live in the day's steps, which assume flat ground. A measured climb is the one part steps miss.
        if (e.countedInSteps) {
            val climb = Gait.climbNetKcal(e.ascentM ?: 0.0, b.weightKg, e.type == ExerciseType.RUNNING)
            if (climb >= 1) return ExerciseResult(gross, climb, "Flat walking is in your steps; the ${fmt(e.ascentM ?: 0.0, 0)} m of climbing adds this (ACSM uphill equation)",
                true, check, climbKcal = climb)
        }
        // A workout that isn't counted through steps can still put steps on the counter (football, HIIT, the elliptical).
        // Those steps' walking calories are already in the day's total, so take them off here: counted once, not twice.
        val overlap = if (!e.countedInSteps) (e.sessionSteps ?: 0).takeIf { it > 0 }?.let { minOf(net0, Energy.walkingNetKcal(it, b)) } ?: 0.0 else 0.0
        return ExerciseResult(gross, net0 - overlap, method, !e.countedInSteps, check, overlap)
    }
}

/** Walking/running energy from GPS speed (ACSM metabolic equations, level ground). */
object Gait {
    fun met(speedKmh: Double): Double {
        val mPerMin = speedKmh * 1000 / 60
        val vo2 = if (speedKmh >= 8.0) 0.2 * mPerMin + 3.5 else 0.1 * mPerMin + 3.5
        return vo2 / 3.5
    }
    /**
     * Net energy for climbing, from the ACSM vertical term: 1.8 ml O₂/kg per metre climbed walking, 0.9 running,
     * at about 5 kcal per litre of oxygen. Going downhill isn't credited (ACSM gives it no saving or cost on the level).
     */
    fun climbNetKcal(ascentM: Double, weightKg: Double, running: Boolean): Double =
        (if (running) 0.9 else 1.8) * ascentM.coerceAtLeast(0.0) * weightKg / 1000.0 * 5.0

    /**
     * Metres climbed from GPS heights. GPS height wobbles by several metres, so the heights are smoothed over five points
     * and a rise only counts once it passes 4 m, which stops standing still on flat ground from adding up "climbs".
     */
    fun ascent(altitudes: List<Double>): Double {
        if (altitudes.size < 5) return 0.0
        val smooth = altitudes.indices.map { i -> altitudes.subList(maxOf(0, i - 2), minOf(altitudes.size, i + 3)).average() }
        var gain = 0.0; var low = smooth[0]; var high = smooth[0]; var climbing = false
        for (h in smooth) {
            if (!climbing) {
                if (h < low) low = h
                if (h - low >= 4.0) { climbing = true; high = h }
            } else {
                if (h > high) high = h
                if (high - h >= 4.0) { gain += high - low; climbing = false; low = h }
            }
        }
        if (climbing) gain += high - low
        return gain
    }

    fun intensity(speedKmh: Double): Intensity = when { speedKmh < 4.0 -> Intensity.LOW; speedKmh < 6.0 -> Intensity.MODERATE; else -> Intensity.VIGOROUS }
}

data class DayInput(
    val body: Body,
    val activity: ActivityLevel,
    val steps: Int?,
    val typicalSteps: Int,
    val sleepHours: Double?,
    val exercises: List<ExerciseInput>,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val alcoholG: Double = 0.0
)

data class Component(val label: String, val kcal: Double, val basis: Basis, val note: String, val addsToTotal: Boolean = true)

data class EnergyBreakdown(val components: List<Component>, val total: Double) {
    fun kcalOf(label: String) = components.firstOrNull { it.label == label }?.kcal ?: 0.0
}

object Expenditure {
    const val RESTING = "Resting metabolism"
    const val SLEEP = "During sleep"
    const val STEPS = "Steps"
    const val NEAT_OTHER = "Other everyday movement"
    const val EXERCISE = "Exercise"
    const val TEF = "Digesting food (thermic effect)"

    /** Full-day energy expenditure with every component labelled and nothing counted twice. */
    fun day(d: DayInput): EnergyBreakdown {
        val b = d.body
        val list = mutableListOf<Component>()
        val rest = Energy.resting(b)
        list += Component(RESTING, rest, Basis.ESTIMATED, "Mifflin-St Jeor: covers breathing, heart, brain, organs and body temperature")
        d.sleepHours?.let {
            list += Component(SLEEP, Energy.sleepKcal(b, it), Basis.INCLUDED,
                "${fmt(it, 1)} h asleep at ~${fmt(rest / 24.0, 1)} kcal/h - part of resting, not added again", addsToTotal = false)
        }
        val steps = d.steps ?: d.typicalSteps
        list += Component(STEPS, Energy.walkingNetKcal(steps, b),
            if (d.steps != null) Basis.MEASURED else Basis.ESTIMATED,
            if (d.steps != null) "$steps steps, net of resting (~${fmt(Energy.stepsToKm(steps, b), 2)} km${if (b.strideM != null) ", your GPS-measured stride" else ""})"
            else "Using your typical $steps steps until today's are entered")
        list += Component(NEAT_OTHER, Energy.bmrMifflin(b) * d.activity.nonStepNeatFraction, Basis.ESTIMATED,
            "Standing, chores and general movement (${d.activity.label.lowercase()})")
        var exCounted = 0.0
        var exSkipped = 0.0
        for (e in d.exercises) {
            val r = Exercise.evaluate(b, e)
            if (r.counted) exCounted += r.netKcal else exSkipped += r.netKcal
        }
        if (d.exercises.isNotEmpty()) {
            list += Component(EXERCISE, exCounted, Basis.ESTIMATED, "Energy above resting during logged sessions")
            if (exSkipped > 0) list += Component("Walks/runs already in steps", exSkipped, Basis.EXCLUDED,
                "Picked up by the step counter, so not added again", addsToTotal = false)
        }
        list += Component(TEF, Energy.thermicEffect(d.proteinG, d.carbsG, d.fatG, d.alcoholG), Basis.ESTIMATED,
            "From what you've logged today: protein costs most to digest, fat least")
        val total = list.filter { it.addsToTotal }.sumOf { it.kcal }
        return EnergyBreakdown(list, total)
    }
}

fun fmt(v: Double, dp: Int = 2): String = String.format(java.util.Locale.UK, "%.${dp}f", v)
fun Double.pow2(e: Double) = this.pow(e)
