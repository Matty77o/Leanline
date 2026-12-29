package uk.matty77o.leanline.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.engine.SeizureEvent
import java.io.File
import java.util.Locale
import kotlin.math.sqrt

/** Everything the report shows, worked out from your own records. Pure numbers, no advice. */
data class ReportData(
    val fromDay: Long, val toDay: Long,
    val weights: List<Pair<Long, Double>>,           // scale readings in the period
    val trend: List<Pair<Long, Double>>,             // smoothed trend in the period
    val loggedDays: Int, val avgKcal: Double?, val avgCarbs: Double?, val avgProtein: Double?, val avgFat: Double?,
    val avgSugars: Double?, val avgFibre: Double?, val targetKcal: Double,
    val avgSteps: Double?, val stepDays: Int, val exerciseSessions: Int, val exerciseMinutes: Double, val avgSleep: Double?,
    val glucose: GlucoseStats?,
    val meals: List<MealRow>,
    val patientName: String? = null,
    val ageYears: Int? = null,
    val sex: String? = null,
    val heightCm: Double? = null,
    val goalKg: Double? = null,
    val usesInsulin: Boolean = false,
    val generatedDay: Long = Dates.today(),
    // Bladder, bowel and fluids
    val toilet: List<ToiletVisit> = emptyList(),
    val avgFluidMl: Double? = null, val avgEveningFluidMl: Double? = null, val fluidDays: Int = 0,
    // Sleep detail
    val sleepNights: Int = 0, val avgBedMin: Int? = null, val avgWakeMin: Int? = null, val avgInterruptions: Double? = null,
    val avgDeepMin: Double? = null, val avgRemMin: Double? = null,
    // Body measurements
    val waistCm: Double? = null, val waistDay: Long? = null,
    // Day by day, nutrition detail and exercise
    val daily: List<DailyRow> = emptyList(),
    val avgSalt: Double? = null, val avgSatFat: Double? = null,
    val firstMealMin: Int? = null, val lastMealMin: Int? = null, val lateEnergyPct: Double? = null,
    val exerciseTypes: List<Triple<String, Int, Double>> = emptyList(),   // type, sessions, minutes
    val moods: List<MoodRow> = emptyList(),
    /** Goals and health answers (null for reports from before 2.5). */
    val health: uk.matty77o.leanline.engine.HealthProfile? = null,
    /** High-sugar snacks logged while glucose was under 3.9 (type 1 and type 2 diabetes only). */
    val hypos: uk.matty77o.leanline.engine.HypoTreatment.Summary? = null,
    val modeLabel: String? = null,
    val targetProtein: Double? = null,
    val targetFibre: Double? = null,
    val targetWaterMl: Double? = null,
    val strengthSessions: Int = 0,
    val strengthSets: Map<String, Int> = emptyMap(),
    /** Exercise, best estimated 1RM this period, best before the period (if logged). */
    val strengthProgress: List<Triple<String, Double, Double?>> = emptyList(),
    val previous: PeriodSummary? = null,
    /** Patient-entered events; not medically verified diagnoses. */
    val seizureEvents: List<SeizureEvent> = emptyList(),
    /** Every recorded seizure (not just this period), for the month-by-month trend. */
    val seizureHistory: List<SeizureEvent> = emptyList(),
    /** Seizure start time → what glucose (and recorded insulin) showed when it started. Diabetes only. */
    val seizureGlucose: Map<Long, String> = emptyMap(),
    /** Seizure start time → glucose category when it started (every seizure in the history; missing = not checked). */
    val seizureFinding: Map<Long, uk.matty77o.leanline.engine.SeizureGlucose.Finding> = emptyMap()
)

/** The same measures for the period before, for comparison. */
data class PeriodSummary(val loggedDays: Int, val avgKcal: Double?, val avgProtein: Double?, val avgFibre: Double?, val avgCarbs: Double?,
                         val avgSteps: Double?, val exerciseSessions: Int, val weightChange: Double?, val tirPct: Double?)

/** A mood check-in: how the person said they felt, what Lemy suggested, whether they agreed and whether it was done. */
data class MoodRow(val epochMs: Long, val slot: String, val mood: String, val suggestion: String, val promised: Boolean, val done: Boolean?)

/** Mood check-ins summarised for the report. */
data class MoodStats(val total: Int, val days: Int, val counts: Map<String, Int>, val bySlot: Map<String, Map<String, Int>>,
                     val agreed: Int, val done: Int, val declined: Int) {
    val lowCount get() = LOW_MOODS.sumOf { counts[it] ?: 0 }
    val lowPct get() = if (total == 0) 0.0 else lowCount * 100.0 / total
    companion object {
        val ORDER = listOf("GREAT", "GOOD", "OKAY", "BORED", "TIRED", "LOW", "STRESSED", "ANXIOUS", "ANGRY")
        val LOW_MOODS = setOf("LOW", "STRESSED", "ANXIOUS")
        fun label(m: String) = when (m) { "ANGRY" -> "Annoyed"; else -> m.lowercase().replaceFirstChar { it.uppercase() } }
    }
}

/** One day for the day-by-day charts and table. Null = not recorded. */
data class DailyRow(val day: Long, val kcal: Double?, val steps: Int?, val sleepH: Double?, val fluidMl: Int?, val weightKg: Double?,
                    val glucoseMean: Double?, val tirPct: Double?)

/** One toilet visit as logged (the report doesn't depend on the database). */
data class ToiletVisit(val day: Long, val minute: Int, val urine: Boolean, val bowel: Boolean, val urineMl: Int?, val colour: Int?,
                       val urgency: Int?, val overnight: Boolean, val bristol: Int?, val size: String?, val straining: Boolean?)

/** Bladder and bowel summary over the days the toilet log was used. */
data class ToiletStats(
    val days: Int, val urinePerDay: Double, val nightPerNight: Double, val voids: Int,
    val measuredVoids: Int, val avgVoidMl: Double?, val maxVoidMl: Int?, val urgencyRecorded: Int, val someUrgencyPct: Double?, val urgentPct: Double?,
    val colours: IntArray, val stools: Int, val stoolsPerDay: Double, val bristol: IntArray, val strainingRecorded: Int, val strainingPct: Double?,
    val sizes: Map<String, Int>
) {
    val colourRecorded get() = colours.sum()
    val darkColourPct get() = if (colourRecorded == 0) null else (colours.drop(3).sum() * 100.0 / colourRecorded)
    val bristolRecorded get() = bristol.sum()
    fun bristolPct(range: IntRange) = if (bristolRecorded == 0) null else range.sumOf { bristol[it - 1] } * 100.0 / bristolRecorded
}

/** Hour-of-day glucose spread for the 24-hour profile (AGP style). */
data class HourBand(val hour: Int, val p5: Double, val p25: Double, val p50: Double, val p75: Double, val p95: Double)

data class GlucoseStats(val readings: Int, val avg: Double, val inRangePct: Double, val belowPct: Double, val veryLowPct: Double,
                        val abovePct: Double, val veryHighPct: Double, val lowEpisodes: Int,
                        val sd: Double = 0.0, val activePct: Double? = null, val profile: List<HourBand> = emptyList(),
                        /** Episodes of 15 minutes or more: below 3.0, above 10.0, above 13.9. */
                        val veryLowEpisodes: Int = 0, val highEpisodes: Int = 0, val veryHighEpisodes: Int = 0) {
    /** Coefficient of variation, %. */
    val cv get() = if (avg > 0) sd / avg * 100 else 0.0
    /** Glucose Management Indicator (Bergenstal 2018): GMI % = 3.31 + 0.02392 × mean glucose in mg/dL. */
    val gmiPct get() = 3.31 + 0.02392 * (avg * 18.018)
    /** GMI in mmol/mol (IFCC). */
    val gmiMmolMol get() = (gmiPct - 2.15) * 10.929
}

data class MealRow(val day: Long, val meal: String, val foods: String, val kcal: Double, val carbs: Double, val before: Double, val after: Double)

object DoctorReport {
    fun toiletStats(v: List<ToiletVisit>): ToiletStats? {
        if (v.isEmpty()) return null
        val days = v.map { it.day }.toSet().size
        val urine = v.filter { it.urine }
        val measured = urine.mapNotNull { it.urineMl }
        val urg = urine.mapNotNull { it.urgency }
        val colours = IntArray(8); urine.mapNotNull { it.colour }.forEach { c -> colours[(c - 1).coerceIn(0, 7)]++ }
        val stools = v.filter { it.bowel }
        val bristol = IntArray(7); stools.mapNotNull { it.bristol }.forEach { b -> bristol[(b - 1).coerceIn(0, 6)]++ }
        val strain = stools.mapNotNull { it.straining }
        return ToiletStats(days, urine.size.toDouble() / days, urine.count { it.overnight }.toDouble() / days, urine.size,
            measured.size, measured.takeIf { it.isNotEmpty() }?.average(), measured.maxOrNull(), urg.size,
            urg.takeIf { it.isNotEmpty() }?.let { it.count { u -> u >= 1 } * 100.0 / it.size }, urg.takeIf { it.isNotEmpty() }?.let { it.count { u -> u >= 2 } * 100.0 / it.size },
            colours, stools.size, stools.size.toDouble() / days, bristol, strain.size, strain.takeIf { it.isNotEmpty() }?.let { it.count { s -> s } * 100.0 / it.size },
            stools.mapNotNull { it.size }.groupingBy { it }.eachCount())
    }

    fun moodStats(rows: List<MoodRow>, zone: java.time.ZoneId = Dates.zone): MoodStats? {
        if (rows.isEmpty()) return null
        return MoodStats(rows.size, rows.map { java.time.Instant.ofEpochMilli(it.epochMs).atZone(zone).toLocalDate() }.toSet().size,
            rows.groupingBy { it.mood }.eachCount(), rows.groupBy { it.slot }.mapValues { (_, l) -> l.groupingBy { it.mood }.eachCount() },
            rows.count { it.promised }, rows.count { it.promised && it.done == true }, rows.count { !it.promised })
    }

    /** NHS adult BMI categories. */
    fun bmiCategory(bmi: Double) = when {
        bmi < 18.5 -> "underweight"; bmi < 25 -> "healthy weight"; bmi < 30 -> "overweight"; bmi < 40 -> "obese"; else -> "severely obese"
    }

    /**
     * Factual flags where the person's own numbers sit outside common reference values, for the clinician to look at.
     * Worded as observations, never as a diagnosis or advice.
     */
    fun observations(d0: ReportData): List<String> {
        val d = personalise(d0)
        val out = mutableListOf<String>()
        fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)
        fun f0(v: Double) = String.format(Locale.UK, "%,.0f", v)
        val g = d.glucose
        if (g != null) {
            if (g.inRangePct < 70) out += "Time in range ${f0(g.inRangePct)}% (consensus target >70%)."
            if (g.belowPct >= 4) out += "Time below 3.9 mmol/L ${uk.matty77o.leanline.ui.d1(g.belowPct)}% (target <4%); ${g.lowEpisodes} low episodes."
            else if (g.lowEpisodes > 0) out += "${g.lowEpisodes} low glucose episode${if (g.lowEpisodes == 1) "" else "s"} (below 3.9 mmol/L for 15 minutes or more)."
            if (g.veryLowPct >= 1) out += "Time below 3.0 mmol/L ${uk.matty77o.leanline.ui.d1(g.veryLowPct)}% (target <1%)."
            if (g.abovePct >= 25) out += "Time above 10.0 mmol/L ${f0(g.abovePct)}% (target <25%)."
            if (g.cv > 36) out += "Glucose variability (CV) ${f0(g.cv)}% (target 36% or less)."
            d.meals.filter { it.after - it.before >= 3 }.takeIf { it.size >= 2 }?.let { out += "${it.size} meals followed by a rise of 3 mmol/L or more within about 2 hours." }
        }
        d.hypos?.takeIf { it.count > 0 }?.let { h ->
            out += "${h.count} hypo treatment${if (h.count == 1) "" else "s"} logged on ${h.daysWithTreatment} day${if (h.daysWithTreatment == 1) "" else "s"} (up to ${h.maxPerDay} in a day)."
            if (h.repeated > 0) out += "${h.repeated} repeat low${if (h.repeated == 1) "" else "s"} within 2 hours of recovering from a treated hypo."
            if (h.rebounds > 0) out += "${h.rebounds} treated hypo${if (h.rebounds == 1) "" else "s"} followed by glucose above 10.0 mmol/L within 3 hours."
        }
        val t = toiletStats(d.toilet)
        if (t != null) {
            if (t.nightPerNight >= 2) out += "Night-time urination ${f1(t.nightPerNight)} times a night on average (2 or more is commonly considered significant)."
            else if (t.nightPerNight >= 1) out += "Night-time urination ${f1(t.nightPerNight)} times a night on average."
            if (t.urinePerDay > 8) out += "Urination ${f1(t.urinePerDay)} times a day on average (typical adult range about 4–7)."
            t.urgentPct?.let { if (it >= 20) out += "Urgency recorded on ${f0(it)}% of urine visits." }
            t.darkColourPct?.let { if (it >= 40) out += "Urine colour 4 or darker on the colour chart for ${f0(it)}% of recorded visits." }
            t.avgVoidMl?.let { if (t.measuredVoids >= 3 && it < 150) out += "Measured voided volume averaged ${f0(it)} ml (${t.measuredVoids} measured)." }
            if (t.days >= 7 && t.stools * 7.0 / t.days < 3) out += "Bowel movements ${f1(t.stools * 7.0 / t.days)} a week on average (fewer than 3 a week)."
            if (t.stoolsPerDay > 3) out += "Bowel movements ${f1(t.stoolsPerDay)} a day on average (more than 3 a day)."
            t.bristolPct(1..2)?.let { if (t.bristolRecorded >= 3 && it >= 25) out += "Bristol stool types 1–2 (hard) in ${f0(it)}% of recorded stools." }
            t.bristolPct(6..7)?.let { if (t.bristolRecorded >= 3 && it >= 25) out += "Bristol stool types 6–7 (loose or liquid) in ${f0(it)}% of recorded stools." }
            t.strainingPct?.let { if (t.strainingRecorded >= 3 && it >= 25) out += "Straining recorded on ${f0(it)}% of bowel movements." }
        }
        moodStats(d.moods)?.let { ms ->
            if (ms.total >= 5 && ms.lowPct >= 30) out += "Low, stressed or anxious mood reported at ${f0(ms.lowPct)}% of mood check-ins (${ms.lowCount} of ${ms.total})."
        }
        d.avgFluidMl?.let { if (d.fluidDays >= 3 && it < 1500) out += "Logged fluid intake averaged ${f1(it / 1000)} L a day (NHS guide about 1.5–2 L)." }
        d.avgSleep?.let { if (it < 7) out += "Sleep averaged ${uk.matty77o.leanline.engine.Hm.of(it, true)} a night (NHS guide for adults 7–9 hours)." }
        d.avgFibre?.let { if (d.loggedDays >= 5 && it < 20) out += "Fibre averaged ${f0(it)} g a day (UK guideline 30 g)." }
        d.avgKcal?.let { if (d.loggedDays >= 5 && it > d.targetKcal * 1.1) out += "Logged energy intake averaged ${f0(it)} kcal a day, above the planned ${f0(d.targetKcal)} kcal." }
        if (d.trend.size >= 2) {
            val ch = d.trend.last().second - d.trend.first().second
            val wk = ((d.trend.last().first - d.trend.first().first).coerceAtLeast(1)) / 7.0
            if (ch > 0.5) out += "Trend weight rose ${f1(ch)} kg over the period."
            else if (ch / wk < -1.0) out += "Trend weight fell ${f1(-ch)} kg (${f1(-ch / wk)} kg a week), faster than 1 kg a week."
        }
        val bmiNow = d.heightCm?.takeIf { it > 50 }?.let { h -> d.trend.lastOrNull()?.second?.let { it / ((h / 100) * (h / 100)) } }
        if (d.waistCm != null && d.heightCm != null) {
            val whtr = d.waistCm / d.heightCm
            if (whtr >= 0.5) out += "Waist-to-height ratio ${String.format(Locale.UK, "%.2f", whtr)} (NICE: 0.5 or above indicates increased health risk)."
        } else if (bmiNow != null && bmiNow >= 30) out += "BMI ${f1(bmiNow)} kg/m² (${bmiCategory(bmiNow)})."
        return out
    }

    /** Lemy's one-page summary: what's going well, what to work on, habit suggestions and questions for the clinician. */
    data class LemySummary(val headline: String, val keyNumbers: List<Pair<String, String>>, val goingWell: List<String>,
                           val workOn: List<String>, val suggestions: List<String>, val questions: List<String>)

    /**
     * Built only from the numbers in [d]. Everyday habits only: no diagnosis, medication, insulin or treatment advice,
     * and anything outside reference values becomes a question for the clinician rather than a conclusion.
     */
    fun lemySummary(d0: ReportData): LemySummary {
        val d = personalise(d0)
        val goals = d.health?.goals.orEmpty()
        val maintaining = uk.matty77o.leanline.engine.HealthProfile.Goal.MAINTAIN in goals || uk.matty77o.leanline.engine.HealthProfile.Goal.MAINTAIN_AFTER_LOSS in goals
        val gaining = (uk.matty77o.leanline.engine.HealthProfile.Goal.BUILD_MUSCLE in goals || uk.matty77o.leanline.engine.HealthProfile.Goal.BUILD_STRENGTH in goals) && d.health?.muscleMode == uk.matty77o.leanline.engine.HealthProfile.MuscleMode.LEAN_SURPLUS
        val muscle = uk.matty77o.leanline.engine.HealthProfile.Goal.BUILD_MUSCLE in goals || uk.matty77o.leanline.engine.HealthProfile.Goal.BUILD_STRENGTH in goals || uk.matty77o.leanline.engine.HealthProfile.Goal.RECOMPOSITION in goals
        fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)
        fun f0(v: Double) = String.format(Locale.UK, "%,.0f", v)
        val good = mutableListOf<String>(); val work = mutableListOf<String>(); val tips = mutableListOf<String>(); val ask = mutableListOf<String>()
        val keys = mutableListOf<Pair<String, String>>()
        val days = (d.toDay - d.fromDay + 1).toInt().coerceAtLeast(1)

        // Weight
        var weightLine: String? = null
        if (d.trend.size >= 2) {
            val ch = d.trend.last().second - d.trend.first().second
            val wk = ((d.trend.last().first - d.trend.first().first).coerceAtLeast(1)) / 7.0
            keys += "Trend weight change" to "${if (ch <= 0) "−" else "+"}${f1(kotlin.math.abs(ch))} kg"
            when {
                maintaining && kotlin.math.abs(ch) <= 1.0 -> good += "Weight held steady (${if (ch >= 0) "+" else "−"}${f1(kotlin.math.abs(ch))} kg), which is the goal while maintaining."
                maintaining && ch > 1.0 -> { work += "Weight up ${f1(ch)} kg while aiming to maintain."; tips += "Check portions and snacks over the last fortnight; small changes add up." }
                maintaining -> { work += "Still losing (${f1(-ch)} kg) while aiming to maintain."; tips += "Add about 100–150 kcal a day so weight settles." }
                gaining && ch > 0.1 -> good += "Weight up ${f1(ch)} kg, in line with building muscle with a small surplus."
                ch / wk < -1.0 -> { work += "Weight is coming off quicker than 1 kg a week (${f1(-ch / wk)} kg a week). Steady is easier to keep."; ask += "Is my rate of weight loss right for me?" }
                ch < -0.3 -> { good += "Trend weight down ${f1(-ch)} kg (${f1(-ch / wk)} kg a week): a steady, sustainable pace."; weightLine = "down ${f1(-ch)} kg" }
                ch > 0.5 -> { work += "Trend weight up ${f1(ch)} kg over the period."; tips += "Log everything for two weeks, drinks and bites included, to see where the extra comes from." }
                else -> work += "Weight has held roughly steady (${if (ch >= 0) "+" else "−"}${f1(kotlin.math.abs(ch))} kg)."
            }
        }
        if (d.weights.size >= days / 7 * 3 && d.weights.size >= 4) good += "Weighed in regularly (${d.weights.size} times), which makes the trend reliable."
        else if (d.weights.size < 3) tips += "Weigh in 3 or more mornings a week, after the toilet and before breakfast, for a clearer trend."

        // Food
        d.avgKcal?.let { k ->
            keys += "Average intake" to "${f0(k)} kcal"
            if (d.loggedDays >= days * 0.7) good += "Food logged on ${d.loggedDays} of $days days. Consistent logging is one of the strongest habits for weight loss."
            else { work += "Food logged on ${d.loggedDays} of $days days."; tips += "Aim to log food on at least 5 days a week, even rough entries." }
            if (d.loggedDays >= 5 && k > d.targetKcal * 1.1) { work += "Intake averaged ${f0(k)} kcal, above the planned ${f0(d.targetKcal)} kcal."; tips += "Plan snacks ahead and keep lighter options in, so the plan is the easy choice." }
            else if (d.loggedDays >= 5 && k <= d.targetKcal * 1.05) good += "Intake stayed close to the plan (${f0(k)} vs ${f0(d.targetKcal)} kcal)."
        }
        d.avgFibre?.let { if (d.loggedDays >= 5) { if (it < 20) { work += "Fibre averaged ${f0(it)} g a day (UK guide 30 g)."; tips += "Add a portion of veg, beans, lentils or wholegrains to two meals a day to raise fibre." } else if (it >= 25) good += "Good fibre intake (${f0(it)} g a day)." } }
        d.avgSugars?.let { if (d.loggedDays >= 5 && it > 90) { work += "Total sugars averaged ${f0(it)} g a day."; tips += "Swap one sugary snack or drink a day for a lower-sugar option from the cupboard." } }
        d.lateEnergyPct?.let { if (it >= 25) { work += "${f0(it)}% of energy was eaten after 20:00."; tips += "Try to finish the main evening meal earlier and keep late snacks small." } }

        // Activity
        d.avgSteps?.let { s ->
            keys += "Average steps" to f0(s)
            if (s >= 8000) good += "Active days: ${f0(s)} steps on average." else { work += "Steps averaged ${f0(s)} a day."
                tips += "Add a 10-minute walk after one or two meals a day" + if (d.glucose != null) "; it helps both steps and after-meal glucose." else "." }
        }
        if (d.exerciseSessions >= days / 7 * 2 && d.exerciseSessions > 0) good += "${d.exerciseSessions} exercise sessions logged (${f0(d.exerciseMinutes)} minutes)."
        else tips += "Build towards 150 minutes of moderate activity a week (NHS guide), plus strength work twice a week."

        // Glucose
        d.glucose?.let { g ->
            keys += "Time in range" to "${f0(g.inRangePct)}%"
            if (g.inRangePct >= 70) good += "Glucose in range ${f0(g.inRangePct)}% of the time (consensus target over 70%)."
            else work += "Glucose in range ${f0(g.inRangePct)}% of the time (consensus target over 70%)."
            if (g.belowPct >= 4 || g.lowEpisodes >= 3) { work += "${g.lowEpisodes} low glucose episodes in the period."; ask += "I had ${g.lowEpisodes} lows in this period. Can we look at why and whether my hypo plan needs changing?" }
            if (g.abovePct >= 25) ask += "My glucose was above 10.0 for ${f0(g.abovePct)}% of the time. What would you suggest?"
            d.hypos?.takeIf { it.count > 0 }?.let { h ->
                work += "${h.count} hypo treatments logged (${f1(h.perDay)} a day on average, up to ${h.maxPerDay} in one day)."
                if (h.repeated > 0) ask += "I had ${h.repeated} repeat lows within 2 hours of treating one. Can we look at why?"
                if (h.rebounds > 0) ask += "After ${h.rebounds} of my hypo treatments I went above 10.0 within 3 hours. Is my treatment amount right for me?"
            }
            val spikes = d.meals.filter { it.after - it.before >= 3 }
            if (spikes.size >= 2) { tips += "Meals that pushed glucose up most: ${spikes.map { it.foods.split(',').first().trim() }.distinct().take(3).joinToString(", ")}. Try smaller portions, or pairing them with protein or fibre."; ask += "Some meals raise my glucose by 3 mmol/L or more. Is there anything I should change?" }
        }

        // Sleep
        d.avgSleep?.let { h ->
            keys += "Average sleep" to uk.matty77o.leanline.engine.Hm.of(h)
            if (h >= 7) good += "Sleep averaged ${uk.matty77o.leanline.engine.Hm.of(h, true)} (NHS guide 7–9 hours)." else { work += "Sleep averaged ${uk.matty77o.leanline.engine.Hm.of(h, true)} (NHS guide 7–9 hours)."; tips += "Keep the same bed and wake time every day, weekends too, and bring them earlier 15 minutes at a time." }
        }
        d.avgBedMin?.let { b -> val m = ((b % 1440) + 1440) % 1440; if (m in 60..360) tips += "Bedtime has been after 01:00 on average; screens off 30 minutes before bed helps the body wind down." }

        // Fluids, bladder, bowel
        d.avgFluidMl?.let { if (d.fluidDays >= 3) { if (it < 1500) { work += "Logged drinks averaged ${f1(it / 1000)} L a day."; tips += "Keep a water bottle in sight and have a glass with each meal (NHS guide 6–8 glasses a day)." } else good += "Drinking well: ${f1(it / 1000)} L a day logged." } }
        d.avgEveningFluidMl?.let { e -> toiletStats(d.toilet)?.let { t -> if (t.nightPerNight >= 1 && e > 500) tips += "Front-load drinks earlier in the day and cut down in the 2 hours before bed." } }
        toiletStats(d.toilet)?.let { t ->
            if (t.nightPerNight >= 2) ask += "I get up to wee about ${f1(t.nightPerNight)} times a night. Is that worth looking into?"
            if (t.urinePerDay > 8) ask += "I'm weeing about ${f1(t.urinePerDay)} times a day. Is that something to check?"
            t.bristolPct(1..2)?.let { if (t.bristolRecorded >= 3 && it >= 25) { tips += "More fibre and fluids can help with harder stools."; ask += "My stools are often hard (Bristol 1–2). What would help?" } }
            t.bristolPct(6..7)?.let { if (t.bristolRecorded >= 3 && it >= 25) ask += "My stools are often loose (Bristol 6–7). Should this be looked into?" }
        }
        moodStats(d.moods)?.let { ms ->
            keys.add(minOf(keys.size, 4), "Mood check-ins" to "${ms.total}")
            if (ms.agreed > 0) {
                val pct = ms.done * 100.0 / ms.agreed
                if (pct >= 60) good += "Did ${ms.done} of ${ms.agreed} activities agreed at mood check-ins." else work += "Did ${ms.done} of ${ms.agreed} activities agreed at mood check-ins."
            }
            if (ms.declined >= 3 && ms.declined > ms.agreed) tips += "When a check-in suggests a walk, try saying yes to the smallest version: even 5 minutes counts."
            if (ms.total >= 5 && ms.lowPct >= 30) {
                work += "Felt low, stressed or anxious at ${ms.lowCount} of ${ms.total} check-ins."
                ask += "I've felt low, stressed or anxious at ${ms.lowCount} of ${ms.total} mood check-ins. Can we talk about how I've been feeling?"
            } else if (ms.total >= 5) good += "Mostly positive moods (${f0(100 - ms.lowPct)}% of check-ins not low, stressed or anxious)."
        }
        if (d.waistCm != null && d.heightCm != null && d.waistCm / d.heightCm >= 0.5) ask += "My waist is half my height or more. What does that mean for my health risk?"
        if (muscle) {
            d.targetProtein?.let { tp -> d.avgProtein?.let { ap ->
                if (ap < tp * 0.85) { work += "Protein averaged ${f0(ap)} g a day against a ${f0(tp)} g target for building muscle."; tips += "Add a protein food to each meal and snack." }
                else good += "Protein on target for building muscle (${f0(ap)} g a day)."
            } }
            if (d.strengthSessions >= days / 7 * 2 && d.strengthSessions > 0) good += "${d.strengthSessions} strength sessions logged."
            else tips += "Aim for at least 2–3 strength sessions a week, and log your sets so progress shows."
            d.strengthProgress.firstOrNull { it.third != null && it.second > it.third!! }?.let { (ex, now, before) -> good += "Getting stronger: $ex up from ${f1(before!!)} to ${f1(now)} kg (estimated 1RM)." }
        }
        if (d.usesInsulin) ask += "Do my food and activity changes mean my insulin needs reviewing?"
        else if (d.health?.diabetes == uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE2 && d.health?.type2?.dietAndExerciseOnly != true)
            ask += "Do my food, weight and activity changes mean my diabetes medicines need reviewing?"
        if (d.health?.diabetes == uk.matty77o.leanline.engine.HealthProfile.Diabetes.PREDIABETES) ask += "When should my HbA1c next be checked?"
        if (ask.isEmpty()) ask += "Is there anything in these numbers you'd like me to keep an eye on?"
        if (tips.isEmpty()) tips += "Keep doing what you're doing: log food, move every day and keep regular sleep."

        val headline = when {
            good.size >= work.size + 2 -> "A strong period${weightLine?.let { ", $it" } ?: ""}. Most habits are on track; a couple of small tweaks below."
            work.size > good.size + 1 -> "Some good foundations and a few clear things to work on. Small, steady changes are the plan."
            else -> "A mixed period with real progress${weightLine?.let { " ($it)" } ?: ""}. Here's what's working and what to try next."
        }
        return LemySummary(headline, keys, good.take(6), work.take(6), tips.distinct().take(6), ask.distinct().take(5))
    }

    /** Wraps text to lines no wider than [width]. */
    private fun wrap(text: String, width: Float, paint: Paint): List<String> {
        val out = mutableListOf<String>(); var line = ""
        text.split(' ').forEach { w ->
            val t = if (line.isEmpty()) w else "$line $w"
            if (paint.measureText(t) <= width || line.isEmpty()) line = t else { out += line; line = w }
        }
        if (line.isNotEmpty()) out += line
        return out
    }

    /** Lemy the leopard cub's face, drawn with shapes so it prints sharply. */
    private fun drawLemyHead(c: Canvas, cx: Float, cy: Float, r: Float) {
        val fur = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(236, 168, 72) }
        val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(70, 45, 25) }
        val pale = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(252, 236, 210) }
        c.drawCircle(cx - r * 0.72f, cy - r * 0.72f, r * 0.34f, fur); c.drawCircle(cx + r * 0.72f, cy - r * 0.72f, r * 0.34f, fur)
        c.drawCircle(cx - r * 0.72f, cy - r * 0.72f, r * 0.16f, dark); c.drawCircle(cx + r * 0.72f, cy - r * 0.72f, r * 0.16f, dark)
        c.drawCircle(cx, cy, r, fur)
        c.drawOval(RectF(cx - r * 0.5f, cy + r * 0.05f, cx + r * 0.5f, cy + r * 0.78f), pale)
        listOf(-0.55f to -0.45f, 0.55f to -0.45f, -0.8f to 0.1f, 0.8f to 0.1f, 0f to -0.72f, -0.3f to -0.78f, 0.3f to -0.78f).forEach { (dx, dy) -> c.drawCircle(cx + dx * r, cy + dy * r, r * 0.08f, dark) }
        c.drawCircle(cx - r * 0.36f, cy - r * 0.12f, r * 0.12f, dark); c.drawCircle(cx + r * 0.36f, cy - r * 0.12f, r * 0.12f, dark)
        c.drawCircle(cx - r * 0.32f, cy - r * 0.16f, r * 0.04f, pale); c.drawCircle(cx + r * 0.4f, cy - r * 0.16f, r * 0.04f, pale)
        val nose = Path().apply { moveTo(cx - r * 0.13f, cy + r * 0.18f); lineTo(cx + r * 0.13f, cy + r * 0.18f); lineTo(cx, cy + r * 0.32f); close() }
        c.drawPath(nose, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(200, 90, 90) })
        c.drawArc(RectF(cx - r * 0.22f, cy + r * 0.22f, cx, cy + r * 0.48f), 0f, 180f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(70, 45, 25); style = Paint.Style.STROKE; strokeWidth = r * 0.05f })
        c.drawArc(RectF(cx, cy + r * 0.22f, cx + r * 0.22f, cy + r * 0.48f), 0f, 180f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(70, 45, 25); style = Paint.Style.STROKE; strokeWidth = r * 0.05f })
    }

    /** Standard CGM ranges: 3.9–10.0 mmol/L in range, below 3.0 very low, above 13.9 very high. */
    fun glucoseStats(values: List<Pair<Long, Double>>, days: Int? = null, zone: java.time.ZoneId = Dates.zone): GlucoseStats? {
        if (values.size < 12) return null
        val v = values.sortedBy { it.first }
        val n = v.size.toDouble()
        fun pct(f: (Double) -> Boolean) = v.count { f(it.second) } * 100.0 / n
        // A low episode: readings under 3.9 for 15 minutes or more, counted once until back above 3.9.
        var episodes = 0; var lowSince: Long? = null; var counted = false
        v.forEach { (ms, mmol) ->
            if (mmol < 3.9) {
                if (lowSince == null) { lowSince = ms; counted = false }
                if (!counted && ms - lowSince!! >= 15 * 60_000L) { episodes++; counted = true }
            } else lowSince = null
        }
        // Same rule for the other ranges: 15 minutes or more counts once until it's back.
        fun runs(inside: (Double) -> Boolean): Int {
            var n2 = 0; var since: Long? = null; var done = false
            v.forEach { (ms, mmol) ->
                if (inside(mmol)) { if (since == null) { since = ms; done = false }; if (!done && ms - since!! >= 15 * 60_000L) { n2++; done = true } }
                else since = null
            }
            return n2
        }
        val mean = v.map { it.second }.average()
        val sd = sqrt(v.sumOf { (it.second - mean) * (it.second - mean) } / n)
        // CGM active: readings against one every 5 minutes for the period.
        val active = days?.let { (n / (it * 288.0) * 100).coerceAtMost(100.0) }
        val byHour = v.groupBy { java.time.Instant.ofEpochMilli(it.first).atZone(zone).hour }
        fun q(s: List<Double>, p: Double): Double { val i = (p * (s.size - 1)); val lo = i.toInt(); val hi = minOf(lo + 1, s.size - 1); return s[lo] + (s[hi] - s[lo]) * (i - lo) }
        val profile = (0..23).mapNotNull { h ->
            val s = byHour[h]?.map { it.second }?.sorted()?.takeIf { it.size >= 3 } ?: return@mapNotNull null
            HourBand(h, q(s, 0.05), q(s, 0.25), q(s, 0.5), q(s, 0.75), q(s, 0.95))
        }
        return GlucoseStats(v.size, mean, pct { it in 3.9..10.0 }, pct { it < 3.9 }, pct { it < 3.0 },
            pct { it > 10.0 }, pct { it > 13.9 }, episodes, sd, active, profile,
            runs { it < 3.0 }, runs { it > 10.0 }, runs { it > 13.9 })
    }

    private fun f0(v: Double) = String.format(Locale.UK, "%,.0f", v)
    private fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)

    // ---- palette: clinical navy, calm greys, standard CGM range colours ----
    private val NAVY = Color.rgb(11, 37, 69)
    private val BLUE = Color.rgb(30, 96, 200)
    private val INK = Color.rgb(28, 32, 38)
    private val MUTED = Color.rgb(104, 112, 122)
    private val LINE = Color.rgb(222, 226, 232)
    private val PANEL = Color.rgb(245, 247, 250)
    private val GREEN = Color.rgb(46, 160, 90)
    private val AMBER = Color.rgb(240, 170, 40)
    private val ORANGE = Color.rgb(226, 110, 40)
    private val RED = Color.rgb(214, 54, 54)
    private val DARKRED = Color.rgb(140, 20, 30)

    /** Draws the report as an A4 PDF and returns the file. */
    fun write(dir: File, name: String?, d: ReportData): File {
        val doc = PdfDocument()
        var page: PdfDocument.Page? = null
        render(d.copy(patientName = name ?: d.patientName), { n ->
            page?.let { doc.finishPage(it) }
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, n).create())
            page!!.canvas
        })
        page?.let { doc.finishPage(it) }
        dir.mkdirs()
        val stamp = java.time.LocalDateTime.now(Dates.zone).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HHmm"))
        val out = File(dir, "Lemy report ${Dates.uk(d.fromDay).replace('/', '-')} to ${Dates.uk(d.toDay).replace('/', '-')} (made $stamp).pdf")
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return out
    }

    const val W = 595; const val H = 842
    private const val M = 36f

    /** Draws every page. [newPage] is given the page number and returns the canvas to draw on (A4 in points). */
    /** Glucose sections appear only for diabetes, prediabetes or a glucose goal (or older reports with insulin and CGM data). */
    fun showsGlucose(d: ReportData): Boolean = d.health?.let {
        it.glucoseRelevant || (it.diabetes == uk.matty77o.leanline.engine.HealthProfile.Diabetes.NOT_SET && (d.usesInsulin || d.glucose != null))
    } ?: true

    /** Drops glucose data for people it isn't relevant to, so no page, tile or observation mentions it. */
    fun personalise(d: ReportData): ReportData = if (showsGlucose(d)) d else
        d.copy(glucose = null, meals = emptyList(), hypos = null, daily = d.daily.map { it.copy(glucoseMean = null, tirPct = null) })

    fun render(d0: ReportData, newPage: (Int) -> Canvas): Int {
        val d = personalise(d0)
        val p = Paints()
        var pageNo = 0
        lateinit var c: Canvas
        var y = 0f
        val days = (d.toDay - d.fromDay + 1).toInt()
        val period = "${Dates.uk(d.fromDay)} – ${Dates.uk(d.toDay)} ($days days)"

        var pageTitle = "Patient-generated health summary"
        fun startPage() {
            pageNo++
            c = newPage(pageNo)
            c.drawColor(Color.WHITE)
            // Header band
            c.drawRect(0f, 0f, W.toFloat(), 62f, p.fill(NAVY))
            drawLogo(c, M, 13f, 36f)
            c.drawText("LEMY", M + 46f, 24f, p.text(8.5f, Color.rgb(150, 180, 230), bold = true, spacing = 0.18f))
            c.drawText(pageTitle, M + 46f, 46f, p.text(16f, Color.WHITE, bold = true))
            p.right(c, period, W - M, 26f, p.text(9f, Color.rgb(210, 222, 240)))
            p.right(c, "Generated ${Dates.uk(d.generatedDay)}", W - M, 42f, p.text(8.5f, Color.rgb(170, 190, 220)))
            c.drawRect(0f, 62f, W.toFloat(), 65f, p.fill(BLUE))
            // Footer
            c.drawLine(M, H - 40f, W - M, H - 40f, p.stroke(LINE, 0.8f))
            c.drawText("DISCLAIMER  Patient-generated data recorded in the Lemy app by the patient and connected devices. Not a clinical record and not",
                M, H - 29f, p.text(6.6f, MUTED))
            c.drawText("verified by a clinician. Calories and some values are estimates. No diagnosis, treatment, medication or insulin advice is given or implied.",
                M, H - 20f, p.text(6.6f, MUTED))
            p.right(c, "Page $pageNo", W - M, H - 20f, p.text(7.5f, MUTED, bold = true))
            y = 84f
        }
        fun section(title: String) {
            // Never leave a heading at the foot of a page with nothing under it.
            if (y + 90f > H - 56f) startPage()
            y += 10f
            c.drawRect(M, y - 9f, M + 3f, y + 3f, p.fill(BLUE))
            c.drawText(title.uppercase(Locale.UK), M + 9f, y + 1f, p.text(9.5f, NAVY, bold = true, spacing = 0.08f))
            y += 14f
        }

        // ======================= PAGE 1 =======================
        startPage()
        // Patient panel
        val bmi = { kg: Double -> d.heightCm?.takeIf { it > 50 }?.let { kg / ((it / 100) * (it / 100)) } }
        val startKg = d.trend.firstOrNull()?.second ?: d.weights.firstOrNull()?.second
        val endKg = d.trend.lastOrNull()?.second ?: d.weights.lastOrNull()?.second
        c.drawRoundRect(RectF(M, y, W - M, y + 66f), 6f, 6f, p.fill(PANEL))
        c.drawRoundRect(RectF(M, y, W - M, y + 66f), 6f, 6f, p.stroke(LINE, 0.8f))
        val cells = listOf(
            "Patient" to (d.patientName?.takeIf { it.isNotBlank() } ?: "Not stated"),
            "Age / sex" to listOfNotNull(d.ageYears?.let { "$it y" }, d.sex?.lowercase()?.replaceFirstChar { it.uppercase() }).joinToString(" · ").ifBlank { "-" },
            "Height" to (d.heightCm?.let { "${f0(it)} cm" } ?: "-"),
            (if (d.health != null && d.health.diabetes != uk.matty77o.leanline.engine.HealthProfile.Diabetes.NOT_SET) "Diabetes" to d.health.diabetes.label.removeSuffix(" diabetes")
                else "Insulin" to (if (d.usesInsulin) "Yes" else "No")),
            "Weight (trend)" to (endKg?.let { "${f1(it)} kg" } ?: "-"),
            "BMI" to (endKg?.let(bmi)?.let { "${f1(it)} kg/m²" } ?: "-"),
            "Goal weight" to (d.goalKg?.let { "${f1(it)} kg" } ?: "-"),
            "Food logged" to "${d.loggedDays} of $days days")
        cells.forEachIndexed { i, (k, v) ->
            val col = i % 4; val row = i / 4
            val x = M + 12f + col * ((W - 2 * M - 24f) / 4)
            val yy = y + 20f + row * 28f
            c.drawText(k.uppercase(Locale.UK), x, yy - 3f, p.text(7.2f, MUTED, bold = true, spacing = 0.06f))
            c.drawText(p.fit(v, (W - 2 * M - 24f) / 4 - 10f, p.text(10f, INK, bold = true)), x, yy + 9f, p.text(10f, INK, bold = true))
        }
        y += 80f
        d.health?.goals?.takeIf { it.isNotEmpty() }?.let { gs ->
            c.drawText(p.fit("Goals (patient-selected): " + gs.joinToString(", ") { it.label } + (d.modeLabel?.let { " · targets set for: $it" } ?: ""), W - 2 * M, p.text(8.4f, NAVY, bold = true)),
                M, y - 4f, p.text(8.4f, NAVY, bold = true))
            y += 10f
        }

        // Headline tiles
        val tileW = (W - 2 * M - 3 * 8f) / 4
        val weeks = d.trend.takeIf { it.size >= 2 }?.let { ((it.last().first - it.first().first).coerceAtLeast(1)) / 7.0 }
        val change = if (d.trend.size >= 2) d.trend.last().second - d.trend.first().second else null
        val g = d.glucose
        val tiles = listOf(
            Triple("Weight change", change?.let { (if (it > 0) "+" else "") + f1(it) + " kg" } ?: "-", change?.let { "${f1(it / weeks!!)} kg/week on trend" } ?: "not enough weigh-ins"),
            Triple("Energy intake", d.avgKcal?.let { f0(it) } ?: "-", d.avgKcal?.let { "kcal/day · plan ${f0(d.targetKcal)}" } ?: "no complete days"),
            if (showsGlucose(d)) Triple("Time in range", g?.let { "${f0(it.inRangePct)}%" } ?: "-", g?.let { "3.9–10.0 mmol/L · target >70%" } ?: "no CGM data")
            else Triple("Protein", d.avgProtein?.let { "${f0(it)} g" } ?: "-", d.targetProtein?.let { "per day · target ${f0(it)} g" } ?: "per day"),
            if (showsGlucose(d)) Triple("GMI", g?.let { "${uk.matty77o.leanline.ui.d1(it.gmiPct)}%" } ?: "-", g?.let { "${f0(it.gmiMmolMol)} mmol/mol · mean ${uk.matty77o.leanline.ui.d1(it.avg)}" } ?: "no CGM data")
            else if (d.strengthSessions > 0 || d.health?.goals?.any { it.name.startsWith("BUILD") } == true) Triple("Strength sessions", "${d.strengthSessions}", "logged in this period")
            else Triple("Steps", d.avgSteps?.let { f0(it) } ?: "-", "per day on ${d.stepDays} days"))
        tiles.forEachIndexed { i, (k, v, s) ->
            val x = M + i * (tileW + 8f)
            c.drawRoundRect(RectF(x, y, x + tileW, y + 62f), 6f, 6f, p.stroke(LINE, 0.9f))
            c.drawRect(x, y + 6f, x + 2.5f, y + 56f, p.fill(if (i == 2 && g != null) (if (g.inRangePct >= 70) GREEN else AMBER) else BLUE))
            c.drawText(k.uppercase(Locale.UK), x + 10f, y + 15f, p.text(7.2f, MUTED, bold = true, spacing = 0.06f))
            c.drawText(v, x + 10f, y + 38f, p.text(18f, NAVY, bold = true))
            c.drawText(p.fit(s, tileW - 14f, p.text(7.5f, MUTED)), x + 10f, y + 52f, p.text(7.5f, MUTED))
        }
        y += 76f

        // Observations for discussion
        val obs = observations(d)
        section("Observations for discussion")
        val boxTop = y - 2f
        val obsPaint = p.text(8.6f, INK)
        val lines = if (obs.isEmpty()) listOf("Nothing outside the common reference values used in this report.") else obs.take(12)
        val boxH = 12f + lines.size * 13.5f
        c.drawRoundRect(RectF(M, boxTop, W - M, boxTop + boxH), 5f, 5f, p.fill(Color.rgb(255, 248, 235)))
        c.drawRoundRect(RectF(M, boxTop, W - M, boxTop + boxH), 5f, 5f, p.stroke(Color.rgb(245, 214, 160), 0.8f))
        lines.forEachIndexed { i, l ->
            val ly = boxTop + 15f + i * 13.5f
            c.drawCircle(M + 10f, ly - 3f, 2.2f, p.fill(if (obs.isEmpty()) GREEN else AMBER))
            c.drawText(p.fit(l, W - 2 * M - 26f, obsPaint), M + 18f, ly, obsPaint)
        }
        y = boxTop + boxH + 6f
        c.drawText("Factual comparisons with common reference values (NHS, NICE, international CGM consensus). Not a diagnosis.", M, y + 4f, p.text(7f, MUTED))
        y += 8f

        // Weight chart
        section("Weight")
        if (d.trend.size >= 2 || d.weights.size >= 2) {
            val left = M + 30f; val top = y; val w = W - M - left; val h = 150f
            val all = d.weights.map { it.second } + d.trend.map { it.second } + listOfNotNull(d.goalKg?.takeIf { goal -> (d.weights + d.trend).any { kotlin.math.abs(it.second - goal) < 3 } })
            val lo = kotlin.math.floor(all.min() - 0.5); val hi = kotlin.math.ceil(all.max() + 0.5)
            val span = (d.toDay - d.fromDay).coerceAtLeast(1).toFloat()
            fun px(day: Long) = left + (day - d.fromDay) / span * w
            fun py(kg: Double) = top + h - ((kg - lo) / (hi - lo)).toFloat() * h
            // grid
            val steps = 5
            for (i in 0..steps) {
                val kg = lo + (hi - lo) * i / steps
                val yy = py(kg)
                c.drawLine(left, yy, left + w, yy, p.stroke(LINE, 0.6f))
                p.right(c, f1(kg), left - 5f, yy + 3f, p.text(7.4f, MUTED))
            }
            listOf(d.fromDay, (d.fromDay + d.toDay) / 2, d.toDay).forEach { day ->
                val x = px(day); c.drawLine(x, top + h, x, top + h + 3f, p.stroke(MUTED, 0.6f))
                p.center(c, Dates.uk(day), x, top + h + 12f, p.text(7.4f, MUTED))
            }
            d.goalKg?.takeIf { it in lo..hi }?.let { goal ->
                c.drawLine(left, py(goal), left + w, py(goal), p.stroke(GREEN, 1f).apply { pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f) })
                c.drawText("Goal ${f1(goal)} kg", left + 4f, py(goal) - 3f, p.text(7f, GREEN, bold = true))
            }
            val dot = p.fill(Color.rgb(150, 182, 235))
            d.weights.forEach { c.drawCircle(px(it.first), py(it.second), 2.3f, dot) }
            if (d.trend.size >= 2) {
                val area = Path(); val line = Path()
                d.trend.forEachIndexed { i, (day, kg) -> if (i == 0) { line.moveTo(px(day), py(kg)); area.moveTo(px(day), top + h); area.lineTo(px(day), py(kg)) } else { line.lineTo(px(day), py(kg)); area.lineTo(px(day), py(kg)) } }
                area.lineTo(px(d.trend.last().first), top + h); area.close()
                c.drawPath(area, p.fill(Color.argb(28, 30, 96, 200)))
                c.drawPath(line, p.stroke(BLUE, 2f))
            }
            c.drawLine(left, top + h, left + w, top + h, p.stroke(MUTED, 0.8f))
            y += h + 22f
            c.drawCircle(M + 4f, y - 3f, 2.3f, dot); c.drawText("Scale readings", M + 10f, y, p.text(7.5f, MUTED))
            c.drawLine(M + 80f, y - 3f, M + 96f, y - 3f, p.stroke(BLUE, 2f)); c.drawText("Smoothed trend (less affected by day-to-day water changes)", M + 100f, y, p.text(7.5f, MUTED))
            y += 8f
            startKg?.let { s -> endKg?.let { e ->
                y += 6f
                c.drawText("Start ${f1(s)} kg${bmi(s)?.let { " (BMI ${f1(it)})" } ?: ""}  →  end ${f1(e)} kg${bmi(e)?.let { " (BMI ${f1(it)})" } ?: ""}  ·  ${d.weights.size} weigh-ins",
                    M, y, p.text(8.5f, INK)); y += 6f
            } }
        } else { c.drawText("Not enough weigh-ins in this period.", M, y, p.text(9f, MUTED)); y += 14f }

        // ======================= PAGE 2: Lemy's one-page summary =======================
        run {
            pageTitle = "${uk.matty77o.leanline.lemy.LemyName.value}'s summary and suggestions"
            startPage()
            val s = lemySummary(d)
            // Lemy and his headline
            drawLemyHead(c, M + 26f, y + 26f, 24f)
            val head = p.text(12.5f, NAVY, bold = true)
            var hy = y + 16f
            wrap(s.headline, W - 2 * M - 70f, head).forEach { c.drawText(it, M + 62f, hy, head); hy += 16f }
            c.drawText("${uk.matty77o.leanline.lemy.LemyName.value} is the app's coach. ${uk.matty77o.leanline.lemy.LemyP.They} ${uk.matty77o.leanline.lemy.LemyP.v("sum", "sums")} up the numbers in this report and ${uk.matty77o.leanline.lemy.LemyP.v("suggest", "suggests")} everyday habits only.", M + 62f, hy + 2f, p.text(7.6f, MUTED))
            y = maxOf(y + 62f, hy + 14f)
            // Key numbers strip
            val keys = s.keyNumbers.take(5)
            if (keys.isNotEmpty()) {
                val kw = (W - 2 * M) / keys.size
                keys.forEachIndexed { i, (label, value) ->
                    val x = M + i * kw
                    c.drawRoundRect(RectF(x + 2f, y, x + kw - 2f, y + 44f), 6f, 6f, p.fill(PANEL))
                    p.center(c, p.fit(value, kw - 10f, p.text(13f, NAVY, bold = true)), x + kw / 2, y + 21f, p.text(13f, NAVY, bold = true))
                    p.center(c, p.fit(label, kw - 10f, p.text(7.2f, MUTED)), x + kw / 2, y + 35f, p.text(7.2f, MUTED))
                }
                y += 56f
            }
            fun box(title: String, items: List<String>, tint: Int, bg: Int, x: Float, width: Float, top: Float, maxBottom: Float): Float {
                val tp = p.text(8.4f, INK)
                var yy = top + 31f
                val lines = items.ifEmpty { listOf("Nothing to add from this period.") }.map { wrap(it, width - 26f, tp) }
                val needed = 38f + lines.sumOf { it.size * 11.5 + 4.0 }.toFloat()
                val bottom = minOf(maxBottom, top + needed)
                c.drawRoundRect(RectF(x, top, x + width, bottom), 6f, 6f, p.fill(bg))
                c.drawRect(x, top, x + width, top + 16f, p.fill(tint))
                c.drawText(title.uppercase(Locale.UK), x + 8f, top + 11.5f, p.text(8f, Color.WHITE, bold = true, spacing = 0.06f))
                for (ls in lines) {
                    if (yy + ls.size * 11.5f > bottom - 4f) break
                    c.drawCircle(x + 10f, yy - 3f, 2.1f, p.fill(tint))
                    ls.forEach { l -> c.drawText(l, x + 18f, yy, tp); yy += 11.5f }
                    yy += 4f
                }
                return bottom
            }
            val half = (W - 2 * M - 10f) / 2
            val limit = H - 56f
            val rowTop = y
            val b1 = box("Going well", s.goingWell, GREEN, Color.rgb(237, 248, 241), M, half, rowTop, rowTop + 220f)
            val b2 = box("To work on", s.workOn, AMBER, Color.rgb(255, 247, 232), M + half + 10f, half, rowTop, rowTop + 220f)
            y = maxOf(b1, b2) + 10f
            val b3 = box("${uk.matty77o.leanline.lemy.LemyName.value}'s suggestions for the next 4 weeks", s.suggestions, BLUE, Color.rgb(236, 243, 253), M, W - 2 * M, y, minOf(limit - 120f, y + 190f))
            y = b3 + 10f
            val b4 = box("Questions you might ask your GP or diabetes team", s.questions, NAVY, PANEL, M, W - 2 * M, y, limit - 14f)
            y = b4 + 10f
            c.drawText("Suggestions are general healthy-lifestyle habits, not medical advice. Diabetes treatment and insulin stay with your care team.", M, minOf(y, limit - 2f), p.text(7f, MUTED))
        }

        // ======================= PAGE 3: glucose =======================
        if (g != null) {
            pageTitle = "Glucose (continuous glucose monitoring)"
            startPage()
            section("Glucose statistics and targets")
            // Metrics table with international consensus targets (Battelino et al., Diabetes Care 2019)
            val rows = listOfNotNull(
                Triple("Readings", f0(g.readings.toDouble()), "") ,
                g.activePct?.let { Triple("CGM active", "${f0(it)}%", ">70%") },
                Triple("Mean glucose", "${uk.matty77o.leanline.ui.d1(g.avg)} mmol/L", ""),
                Triple("GMI", "${uk.matty77o.leanline.ui.d1(g.gmiPct)}% · ${f0(g.gmiMmolMol)} mmol/mol", ""),
                Triple("Glucose variability (CV)", "${f1(g.cv)}%", "≤36%"),
                Triple("Time in range 3.9–10.0", "${f1(g.inRangePct)}%", ">70%"),
                Triple("Time below 3.9", "${f1(g.belowPct)}%", "<4%"),
                Triple("Time below 3.0", "${f1(g.veryLowPct)}%", "<1%"),
                Triple("Time above 10.0", "${f1(g.abovePct)}%", "<25%"),
                Triple("Time above 13.9", "${f1(g.veryHighPct)}%", "<5%"),
                Triple("Low episodes (<3.9 for 15 min+)", "${g.lowEpisodes}", ""),
                Triple("Very low episodes (<3.0 for 15 min+)", "${g.veryLowEpisodes}", ""),
                Triple("High episodes (>10.0 for 15 min+)", "${g.highEpisodes}", ""),
                Triple("Very high episodes (>13.9 for 15 min+)", "${g.veryHighEpisodes}", ""))
            fun meets(row: String): Boolean? = when (row) {
                "CGM active" -> (g.activePct ?: 0.0) > 70
                "Glucose variability (CV)" -> g.cv <= 36
                "Time in range 3.9–10.0" -> g.inRangePct > 70
                "Time below 3.9" -> g.belowPct < 4
                "Time below 3.0" -> g.veryLowPct < 1
                "Time above 10.0" -> g.abovePct < 25
                "Time above 13.9" -> g.veryHighPct < 5
                else -> null
            }
            val tableW = 330f
            var yy = y
            c.drawRect(M, yy, M + tableW, yy + 16f, p.fill(NAVY))
            c.drawText("METRIC", M + 8f, yy + 11f, p.text(7.5f, Color.WHITE, bold = true))
            c.drawText("RESULT", M + 175f, yy + 11f, p.text(7.5f, Color.WHITE, bold = true))
            c.drawText("TARGET*", M + 270f, yy + 11f, p.text(7.5f, Color.WHITE, bold = true))
            yy += 16f
            rows.forEachIndexed { i, (k, v, t) ->
                if (i % 2 == 0) c.drawRect(M, yy, M + tableW, yy + 18f, p.fill(PANEL))
                c.drawText(k, M + 8f, yy + 12f, p.text(8.3f, INK))
                c.drawText(v, M + 175f, yy + 12f, p.text(8.3f, NAVY, bold = true))
                c.drawText(t, M + 270f, yy + 12f, p.text(8.3f, MUTED))
                meets(k)?.let { ok -> c.drawCircle(M + tableW - 12f, yy + 9f, 3.6f, p.fill(if (ok) GREEN else AMBER)) }
                yy += 18f
            }
            c.drawRect(M, y, M + tableW, yy, p.stroke(LINE, 0.8f))

            // Time-in-ranges stacked bar (AGP style)
            val bx = M + tableW + 34f; val bw = 34f; val btop = y + 4f; val bh = yy - y - 8f
            val segs = listOf(
                Triple(g.veryHighPct, ORANGE, "Very high >13.9"),
                Triple(g.abovePct - g.veryHighPct, AMBER, "High 10.1–13.9"),
                Triple(g.inRangePct, GREEN, "In range 3.9–10.0"),
                Triple(g.belowPct - g.veryLowPct, RED, "Low 3.0–3.8"),
                Triple(g.veryLowPct, DARKRED, "Very low <3.0"))
            var sy = btop
            val total = segs.sumOf { it.first }.coerceAtLeast(0.01)
            segs.forEachIndexed { i, (pct, col, label) ->
                val hh = (pct / total * bh).toFloat()
                if (hh > 0f) c.drawRect(bx, sy, bx + bw, sy + hh, p.fill(col))
                // Legend rows are evenly spaced so small or empty ranges never overlap.
                val ly = btop + 10f + i * (bh - 14f) / 4
                c.drawRect(bx + bw + 8f, ly - 7f, bx + bw + 15f, ly, p.fill(col))
                c.drawText("${f1(pct)}%", bx + bw + 19f, ly, p.text(8.6f, NAVY, bold = true))
                c.drawText(label, bx + bw + 19f, ly + 10f, p.text(7.3f, MUTED))
                sy += hh
            }
            c.drawRect(bx, btop, bx + bw, btop + bh, p.stroke(LINE, 0.8f))
            y = yy + 12f
            c.drawText("*International consensus targets for most adults with diabetes (Battelino et al., Diabetes Care 2019). Shown for reference only.",
                M, y, p.text(7.4f, MUTED))
            y += 8f

            // 24-hour glucose profile
            if (g.profile.size >= 6) {
                section("24-hour glucose profile (all days overlaid)")
                val left = M + 30f; val top = y + 4f; val w = W - M - left; val h = 190f
                val hi = maxOf(16.0, g.profile.maxOf { it.p95 } + 1); val lo = 2.0
                fun gx(hour: Double) = left + (hour / 24.0).toFloat() * w
                fun gy(v: Double) = top + h - ((v.coerceIn(lo, hi) - lo) / (hi - lo)).toFloat() * h
                c.drawRect(left, gy(10.0), left + w, gy(3.9), p.fill(Color.argb(30, 46, 160, 90)))
                listOf(3.0, 3.9, 10.0, 13.9).forEach { v ->
                    c.drawLine(left, gy(v), left + w, gy(v), p.stroke(if (v == 3.9 || v == 10.0) GREEN else LINE, 0.7f).apply { pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f) })
                    p.right(c, f1(v), left - 5f, gy(v) + 3f, p.text(7f, if (v == 3.9 || v == 10.0) GREEN else MUTED))
                }
                for (hh in 0..24 step 3) {
                    val x = gx(hh.toDouble()); c.drawLine(x, top + h, x, top + h + 3f, p.stroke(MUTED, 0.6f))
                    p.center(c, String.format(Locale.UK, "%02d:00", hh % 24), x, top + h + 12f, p.text(7.4f, MUTED))
                }
                fun band(lower: (HourBand) -> Double, upper: (HourBand) -> Double, colour: Int) {
                    val path = Path()
                    g.profile.forEachIndexed { i, b -> val x = gx(b.hour + 0.5); if (i == 0) path.moveTo(x, gy(upper(b))) else path.lineTo(x, gy(upper(b))) }
                    g.profile.reversed().forEach { b -> path.lineTo(gx(b.hour + 0.5), gy(lower(b))) }
                    path.close(); c.drawPath(path, p.fill(colour))
                }
                band({ it.p5 }, { it.p95 }, Color.argb(45, 30, 96, 200))
                band({ it.p25 }, { it.p75 }, Color.argb(95, 30, 96, 200))
                val med = Path(); g.profile.forEachIndexed { i, b -> val x = gx(b.hour + 0.5); if (i == 0) med.moveTo(x, gy(b.p50)) else med.lineTo(x, gy(b.p50)) }
                c.drawPath(med, p.stroke(NAVY, 2f))
                c.drawRect(left, top, left + w, top + h, p.stroke(LINE, 0.8f))
                c.drawText("mmol/L", M, top - 2f, p.text(7.4f, MUTED))
                y = top + h + 24f
                c.drawLine(M, y - 3f, M + 16f, y - 3f, p.stroke(NAVY, 2f)); c.drawText("Median", M + 20f, y, p.text(7.5f, MUTED))
                c.drawRect(M + 60f, y - 7f, M + 74f, y + 1f, p.fill(Color.argb(95, 30, 96, 200))); c.drawText("25–75th percentile", M + 78f, y, p.text(7.5f, MUTED))
                c.drawRect(M + 160f, y - 7f, M + 174f, y + 1f, p.fill(Color.argb(45, 30, 96, 200))); c.drawText("5–95th percentile", M + 178f, y, p.text(7.5f, MUTED))
                c.drawRect(M + 255f, y - 7f, M + 269f, y + 1f, p.fill(Color.argb(30, 46, 160, 90))); c.drawText("Target range 3.9–10.0", M + 273f, y, p.text(7.5f, MUTED))
                y += 8f
            }

            // Meals
            if (d.meals.isNotEmpty()) {
                section("Glucose around meals (largest rises)")
                val cols = floatArrayOf(M, M + 62f, M + 120f, M + 168f, M + 210f, M + 300f)
                if (y + 40f > H - 56f) startPage()
                c.drawRect(M, y, W - M, y + 16f, p.fill(NAVY))
                listOf("DATE", "MEAL", "KCAL", "CARBS", "MEAL → 2 H", "FOODS").forEachIndexed { i, s -> c.drawText(s, cols[i] + 6f, y + 11f, p.text(7.2f, Color.WHITE, bold = true)) }
                y += 16f
                d.meals.sortedByDescending { it.after - it.before }.take(14).forEachIndexed { i, m ->
                    if (y + 18f > H - 56f) { startPage(); section("Glucose around meals (continued)") }
                    if (i % 2 == 0) c.drawRect(M, y, W - M, y + 17f, p.fill(PANEL))
                    val rise = m.after - m.before
                    val t = p.text(7.8f, INK)
                    c.drawText(Dates.uk(m.day), cols[0] + 6f, y + 11.5f, t)
                    c.drawText(m.meal.lowercase().replaceFirstChar { it.uppercase() }, cols[1] + 6f, y + 11.5f, t)
                    c.drawText(f0(m.kcal), cols[2] + 6f, y + 11.5f, t)
                    c.drawText("${f0(m.carbs)} g", cols[3] + 6f, y + 11.5f, t)
                    c.drawText("${f1(m.before)} → ${f1(m.after)}", cols[4] + 6f, y + 11.5f, p.text(7.8f, NAVY, bold = true))
                    c.drawCircle(cols[4] + 82f, y + 8.5f, 3f, p.fill(if (rise >= 3) RED else if (rise >= 1.5) AMBER else GREEN))
                    c.drawText(p.fit(m.foods, W - M - cols[5] - 10f, p.text(7.4f, MUTED)), cols[5] + 6f, y + 11.5f, p.text(7.4f, MUTED))
                    y += 17f
                }
                y += 10f
                c.drawText("Reading at the meal and about 2 hours later. Dot: rise under 1.5 (green), 1.5–3 (amber), 3 or more mmol/L (red). For discussion only.",
                    M, y, p.text(7.4f, MUTED))
            }
        }
        // ======================= HYPO TREATMENTS =======================
        d.hypos?.takeIf { it.count > 0 }?.let { h ->
            if (y + 150f > H - 56f) startPage()
            section("Hypo treatments")
            val rows = listOf(
                "Treated hypos" to "${h.count} in ${h.days} days",
                "Days with a treated hypo" to "${h.daysWithTreatment}",
                "Average per day" to f1(h.perDay),
                "Most in one day" to "${h.maxPerDay}",
                "Repeat low within 2 h of recovering" to "${h.repeated}",
                "Above 10.0 within 3 h (rebound)" to "${h.rebounds}",
                "Average sugar per treatment" to (h.avgSugar?.let { "${f0(it)} g" } ?: "-"))
            val tableW = 330f
            var yy = y
            rows.forEachIndexed { i, (k, v) ->
                if (i % 2 == 0) c.drawRect(M, yy, M + tableW, yy + 17f, p.fill(PANEL))
                c.drawText(k, M + 8f, yy + 11.5f, p.text(8.3f, INK))
                c.drawText(v, M + 230f, yy + 11.5f, p.text(8.3f, if ((k.startsWith("Repeat") || k.startsWith("Above")) && v != "0") RED else NAVY, bold = true))
                yy += 17f
            }
            c.drawRect(M, y, M + tableW, yy, p.stroke(LINE, 0.8f))
            // Most recent treatments on the right.
            var ry = y
            c.drawText("MOST RECENT", M + tableW + 20f, ry + 9f, p.text(7.2f, MUTED, bold = true, spacing = 0.06f)); ry += 16f
            h.treatments.takeLast(7).reversed().forEach { t ->
                val z = java.time.Instant.ofEpochMilli(t.epochMs).atZone(Dates.zone)
                val flags = listOfNotNull("repeat".takeIf { t.repeated }, t.peakAfter?.takeIf { t.reboundHigh }?.let { "then ${f1(it)}" }).joinToString(", ")
                c.drawText(p.fit("${Dates.uk(t.day)} ${Dates.time(z.hour * 60 + z.minute)} · low ${f1(t.lowMmol)} · ${f0(t.sugarG)} g sugar" + (if (flags.isNotEmpty()) " · $flags" else ""),
                    W - M - (M + tableW + 20f), p.text(7.8f, INK)), M + tableW + 20f, ry + 9f, p.text(7.8f, if (flags.isNotEmpty()) RED else INK))
                ry += 15f
            }
            y = maxOf(yy, ry) + 12f
            c.drawText("A treatment is a snack with 10 g or more sugar logged while glucose was under 3.9 mmol/L (several items within 20 minutes count once).",
                M, y, p.text(7.4f, MUTED))
            y += 10f
            c.drawText("Patient-logged; for discussion only.", M, y, p.text(7.4f, MUTED))
            y += 8f
        }
        // ======================= DAY BY DAY, NUTRITION, ACTIVITY, BLADDER AND BOWEL =======================
        fun need(h: Float) { if (y + h > H - 56f) startPage() }
        fun table(x: Float, top: Float, width: Float, title: String, rows: List<Pair<String, String>>): Float {
            var yy = top
            c.drawRect(x, yy, x + width, yy + 16f, p.fill(NAVY))
            c.drawText(title, x + 8f, yy + 11f, p.text(8f, Color.WHITE, bold = true))
            yy += 16f
            rows.forEachIndexed { i, (k, v) ->
                val vp = p.text(8.3f, NAVY, bold = true)
                if (vp.measureText(v) <= width * 0.42f - 12f) {
                    if (i % 2 == 0) c.drawRect(x, yy, x + width, yy + 17f, p.fill(PANEL))
                    c.drawText(p.fit(k, width * 0.58f, p.text(8.3f, INK)), x + 8f, yy + 11.5f, p.text(8.3f, INK))
                    p.right(c, v, x + width - 8f, yy + 11.5f, vp)
                    yy += 17f
                } else {
                    // Long text (often typed by the patient) wraps under its label rather than being cut off.
                    val lines = wrap(v, width - 16f, vp)
                    val h = 17f + lines.size * 11f
                    if (i % 2 == 0) c.drawRect(x, yy, x + width, yy + h, p.fill(PANEL))
                    c.drawText(p.fit(k, width - 16f, p.text(8.3f, INK)), x + 8f, yy + 11.5f, p.text(8.3f, INK))
                    lines.forEachIndexed { j, l -> c.drawText(l, x + 8f, yy + 23f + j * 11f, vp) }
                    yy += h
                }
            }
            c.drawRect(x, top, x + width, yy, p.stroke(LINE, 0.8f))
            return yy
        }
        /** Daily bar chart with an optional reference line. */
        fun bars(title: String, unit: String, values: List<Pair<Long, Double?>>, colour: Int, ref: Double? = null, refLabel: String? = null, h: Float = 92f) {
            need(h + 46f)
            c.drawText("$title ($unit)", M, y + 2f, p.text(8.8f, NAVY, bold = true)); y += 12f
            val left = M + 30f; val top = y; val w = W - M - left
            val max = (values.mapNotNull { it.second } + listOfNotNull(ref)).maxOrNull()?.let { it * 1.15 } ?: 1.0
            for (i in 0..4) {
                val v = max * i / 4; val yy = top + h - (v / max).toFloat() * h
                c.drawLine(left, yy, left + w, yy, p.stroke(LINE, 0.6f))
                p.right(c, f0(v), left - 5f, yy + 3f, p.text(7f, MUTED))
            }
            val n = values.size.coerceAtLeast(1); val slot = w / n
            values.forEachIndexed { i, (day, v) ->
                val x = left + i * slot
                if (v != null) c.drawRoundRect(RectF(x + slot * 0.18f, top + h - (v / max).toFloat() * h, x + slot * 0.82f, top + h), 1.5f, 1.5f, p.fill(colour))
                else c.drawText("·", x + slot * 0.45f, top + h - 2f, p.text(8f, MUTED))
                if (n <= 14 || i % (n / 7 + 1) == 0) p.center(c, Dates.uk(day).substring(0, 5), x + slot / 2, top + h + 11f, p.text(6.6f, MUTED))
            }
            ref?.let { r ->
                val yy = top + h - (r / max).toFloat() * h
                c.drawLine(left, yy, left + w, yy, p.stroke(NAVY, 1.2f).apply { pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f) })
                refLabel?.let { p.right(c, it, left + w, yy - 3f, p.text(7f, NAVY, bold = true)) }
            }
            c.drawLine(left, top + h, left + w, top + h, p.stroke(MUTED, 0.8f))
            y = top + h + 22f
        }

        // ======================= PROFILE, GOALS AND HEALTH BACKGROUND =======================
        d.health?.let { hp ->
            pageTitle = "Profile, goals and health background"
            startPage()
            c.drawText("Sources:  [R] recorded in the app or by devices   [U] entered by the patient   [E] calculated estimate   — not recorded",
                M, y, p.text(7.6f, MUTED)); y += 12f
            val left = (W - 2 * M - 10f) / 2
            val goalRows = buildList {
                add("Goals [U]" to hp.goals.joinToString(", ") { it.label }.ifBlank { "—" })
                d.modeLabel?.let { add("Targets set for [E]" to it) }
                add("Calories target [E]" to (if (d.targetKcal > 0) "${f0(d.targetKcal)} kcal/day" else "—"))
                d.targetProtein?.let { add("Protein target [E]" to "${f0(it)} g/day") }
                d.targetFibre?.let { add("Fibre target [E]" to "${f0(it)} g/day") }
                d.targetWaterMl?.let { add("Drinks target [E]" to "${f1(it / 1000)} L/day") }
                if (hp.mealTiming != uk.matty77o.leanline.engine.HealthProfile.MealTiming.TRADITIONAL) add("Meal timing [U]" to hp.mealTiming.label)
            }
            val t1 = table(M, y, left, "GOALS AND TARGETS", goalRows)
            val bg = buildList {
                if (hp.reportBackground) {
                    add("Diabetes [U]" to hp.diabetes.label)
                    when (hp.diabetes) {
                        uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE1 -> with(hp.type1) {
                            delivery?.let { add("Insulin delivery [U]" to it.label) }
                            if (insulinTypes.isNotBlank() && hp.reportMedication) add("Insulin types [U]" to insulinTypes)
                            cgm?.let { add("CGM [U]" to (if (it) cgmName.ifBlank { "Yes" } else "No")) }
                            closedLoop?.let { add("Hybrid closed loop [U]" to if (it) "Yes" else "No") }
                            carbCounting?.let { add("Carb counting [U]" to if (it) "Yes" else "No") }
                            if (carbRatio.isNotBlank() && hp.reportMedication) add("Carb ratio, as stated [U]" to carbRatio)
                            if (correctionFactor.isNotBlank() && hp.reportMedication) add("Correction factor, as stated [U]" to correctionFactor)
                            if (targetRange.isNotBlank()) add("Target range, as stated [U]" to targetRange)
                            exerciseHypos?.let { add("Exercise-related lows [U]" to if (it) "Yes, often" else "No") }
                            if (triggers.isNotBlank()) add("Known glucose triggers [U]" to triggers)
                        }
                        uk.matty77o.leanline.engine.HealthProfile.Diabetes.TYPE2 -> with(hp.type2) {
                            dietAndExerciseOnly?.let { add("Diet and exercise only [U]" to if (it) "Yes" else "No") }
                            if (hp.reportMedication) {
                                metformin?.let { add("Metformin [U]" to if (it) "Yes" else "No") }
                                insulin?.let { add("Insulin [U]" to if (it) "Yes" else "No") }
                                hypoRiskMedicine?.let { add("Medicine that can cause hypos [U]" to if (it) "Yes" else "No") }
                                if (otherMeds.isNotBlank()) add("Other diabetes medicines [U]" to otherMeds)
                            }
                            cgm?.let { add("CGM [U]" to if (it) "Yes" else "No") }
                            fingerPrick?.let { add("Finger-prick meter [U]" to if (it) "Yes" else "No") }
                            hypos?.let { add("Reports hypos [U]" to if (it) "Yes" else "No") }
                            if (advisedDiet.isNotBlank()) add("Dietary advice received [U]" to advisedDiet)
                        }
                        else -> {}
                    }
                    if (hp.conditions.isNotBlank()) add("Other conditions [U]" to hp.conditions)
                    if (hp.medications.isNotBlank() && hp.reportMedication) add("Medication [U]" to hp.medications)
                    if (hp.reportMedication) uk.matty77o.leanline.engine.MedWeight.summary(uk.matty77o.leanline.engine.MedWeight.offline(
                        uk.matty77o.leanline.engine.MedWeight.allNames(hp, d.usesInsulin)))
                        ?.let { add("Medicines and weight (published evidence)" to it) }
                    if (hp.limitations.isNotBlank()) add("Physical limitations [U]" to hp.limitations)
                    if (hp.allergies.isNotBlank()) add("Allergies [U]" to hp.allergies)
                    if (hp.intolerances.isNotBlank()) add("Intolerances [U]" to hp.intolerances)
                    if (hp.diet.isNotEmpty()) add("Diet [U]" to hp.diet.joinToString(", ") { it.label })
                    if (hp.pregnant) add("Pregnant [U]" to "Yes")
                    if (hp.breastfeeding) add("Breastfeeding [U]" to "Yes")
                } else add("Health background" to "Not shared by the patient")
            }
            val t2 = table(M + left + 10f, y, left, "HEALTH BACKGROUND", bg)
            y = maxOf(t1, t2) + 12f

            // This period vs the one before
            d.previous?.let { pv ->
                need(130f)
                section("Compared with the previous ${(d.toDay - d.fromDay + 1)} days")
                fun cmp(label: String, now: Double?, before: Double?, fmt: (Double) -> String) =
                    label to "${now?.let(fmt) ?: "—"}   (before: ${before?.let(fmt) ?: "—"})"
                val wNow = if (d.trend.size >= 2) d.trend.last().second - d.trend.first().second else null
                val rows = listOfNotNull(
                    "Days with food logged [R]" to "${d.loggedDays}   (before: ${pv.loggedDays})",
                    cmp("Energy, kcal/day [R]", d.avgKcal, pv.avgKcal) { f0(it) },
                    cmp("Protein, g/day [R]", d.avgProtein, pv.avgProtein) { f0(it) },
                    cmp("Fibre, g/day [R]", d.avgFibre, pv.avgFibre) { f0(it) },
                    if (showsGlucose(d)) cmp("Carbohydrate, g/day [R]", d.avgCarbs, pv.avgCarbs) { f0(it) } else null,
                    cmp("Steps/day [R]", d.avgSteps, pv.avgSteps) { f0(it) },
                    "Exercise sessions [R]" to "${d.exerciseSessions + d.strengthSessions}   (before: ${pv.exerciseSessions})",
                    cmp("Weight change on trend, kg [E]", wNow, pv.weightChange) { (if (it > 0) "+" else "") + f1(it) },
                    if (showsGlucose(d)) cmp("Time in range, % [R]", d.glucose?.inRangePct, pv.tirPct) { f0(it) } else null)
                y = table(M, y, W - 2 * M, "THIS PERIOD (BEFORE)", rows) + 10f
            }

            // Goal-specific sections
            val muscle = hp.goals.any { it == uk.matty77o.leanline.engine.HealthProfile.Goal.BUILD_MUSCLE || it == uk.matty77o.leanline.engine.HealthProfile.Goal.BUILD_STRENGTH || it == uk.matty77o.leanline.engine.HealthProfile.Goal.RECOMPOSITION }
            if (muscle) {
                need(140f)
                section("Muscle and strength")
                val half = (W - 2 * M - 10f) / 2
                val mRows = listOfNotNull(
                    "Protein vs target [R]/[E]" to "${d.avgProtein?.let { f0(it) } ?: "—"} g of ${d.targetProtein?.let { f0(it) } ?: "—"} g",
                    "Strength sessions [R]" to "${d.strengthSessions}",
                    "Energy vs target [R]/[E]" to "${d.avgKcal?.let { f0(it) } ?: "—"} of ${f0(d.targetKcal)} kcal")
                val a = table(M, y, half, "TRAINING AND NUTRITION", mRows)
                val sRows = d.strengthSets.entries.sortedByDescending { it.value }.map { (g, n) ->
                    (uk.matty77o.leanline.engine.ExercisePlanner.Group.entries.firstOrNull { it.name == g }?.label ?: g) + " [R]" to "$n sets" }
                    .ifEmpty { listOf("Sets per muscle group" to "— not logged") }
                val b = table(M + half + 10f, y, half, "SETS PER MUSCLE GROUP (PERIOD)", sRows)
                y = maxOf(a, b) + 8f
                if (d.strengthProgress.isNotEmpty()) {
                    val pRows = d.strengthProgress.take(6).map { (ex, now, before) -> "$ex [E]" to "${f1(now)} kg" + (before?.let { "  (was ${f1(it)} kg)" } ?: "") }
                    y = table(M, y, W - 2 * M, "STRENGTH: ESTIMATED ONE-REP MAX (EPLEY) FROM LOGGED SETS", pRows) + 8f
                }
            }
            val maintaining = hp.goals.any { it == uk.matty77o.leanline.engine.HealthProfile.Goal.MAINTAIN || it == uk.matty77o.leanline.engine.HealthProfile.Goal.MAINTAIN_AFTER_LOSS }
            if (maintaining && d.weights.size >= 2) {
                need(90f)
                section("Weight maintenance")
                val ws = d.weights.map { it.second }
                val rows = listOf(
                    "Weigh-ins [R]" to "${ws.size}",
                    "Lowest / highest [R]" to "${f1(ws.min())} / ${f1(ws.max())} kg",
                    "Range [R]" to "${f1(ws.max() - ws.min())} kg",
                    "Average intake [R]" to (d.avgKcal?.let { "${f0(it)} kcal/day" } ?: "—"))
                y = table(M, y, (W - 2 * M) / 2, "STABILITY OVER THE PERIOD", rows) + 8f
                c.drawText("Day-to-day changes of 1–2 kg are usually water and food, not body fat.", M, y, p.text(7.4f, MUTED)); y += 10f
            }
            c.drawText("Patient-entered details are reproduced as written and have not been checked by Lemy. Lemy does not set or adjust insulin, ratios or medication.",
                M, minOf(y + 4f, H - 60f), p.text(7.2f, MUTED))
        }

        pageTitle = "Day by day and nutrition"
        startPage()
        val dailyRows = d.daily.sortedBy { it.day }
        if (dailyRows.isNotEmpty()) {
            section("Day by day")
            bars("Energy intake", "kcal", dailyRows.map { it.day to it.kcal }, BLUE, d.targetKcal, "Plan ${f0(d.targetKcal)}")
            if (dailyRows.any { it.steps != null }) bars("Steps", "steps", dailyRows.map { it.day to it.steps?.toDouble() }, GREEN, 10000.0, "10,000")
            if (dailyRows.any { it.glucoseMean != null }) bars("Mean glucose", "mmol/L", dailyRows.map { it.day to it.glucoseMean }, Color.rgb(120, 90, 200), 10.0, "10.0", 80f)
        }

        section("Nutrition (averages over ${d.loggedDays} logged days)")
        if (d.avgKcal != null) {
            need(150f)
            // Energy split donut
            val prot = (d.avgProtein ?: 0.0) * 4; val carb = (d.avgCarbs ?: 0.0) * 4; val fat = (d.avgFat ?: 0.0) * 9
            val tot = (prot + carb + fat).coerceAtLeast(1.0)
            val cx = M + 62f; val cy = y + 64f; val r = 50f
            var a0 = -90f
            listOf(Triple(carb, BLUE, "Carbohydrate"), Triple(prot, GREEN, "Protein"), Triple(fat, AMBER, "Fat")).forEach { (v, col, _) ->
                val sweep = (v / tot * 360).toFloat()
                c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), a0, sweep, true, p.fill(col)); a0 += sweep
            }
            c.drawCircle(cx, cy, r * 0.58f, p.fill(Color.WHITE))
            p.center(c, f0(d.avgKcal), cx, cy + 2f, p.text(11f, NAVY, bold = true)); p.center(c, "kcal/day", cx, cy + 12f, p.text(6.8f, MUTED))
            var ly = y + 32f
            listOf(Triple(carb, BLUE, "Carbohydrate"), Triple(prot, GREEN, "Protein"), Triple(fat, AMBER, "Fat")).forEach { (v, col, label) ->
                c.drawRect(cx + r + 14f, ly - 7f, cx + r + 21f, ly, p.fill(col))
                c.drawText("$label ${f0(v / tot * 100)}% of energy", cx + r + 26f, ly, p.text(8f, INK)); ly += 15f
            }
            val rows = listOfNotNull(
                "Energy" to "${f0(d.avgKcal)} kcal",
                "Planned typical day" to "${f0(d.targetKcal)} kcal",
                "Carbohydrate" to "${f0(d.avgCarbs ?: 0.0)} g",
                "of which sugars" to "${f0(d.avgSugars ?: 0.0)} g",
                "Fibre (guide 30 g)" to "${f0(d.avgFibre ?: 0.0)} g",
                "Protein" to "${f0(d.avgProtein ?: 0.0)} g",
                "Fat" to "${f0(d.avgFat ?: 0.0)} g",
                d.avgSatFat?.let { "of which saturates" to "${f0(it)} g" },
                d.avgSalt?.let { "Salt (max 6 g)" to "${f1(it)} g" })
            val tb = table(M + 300f, y, W - M - (M + 300f), "DAILY AVERAGE", rows)
            // Meal timing sits under the donut, beside the averages, so it never spills onto a page of its own.
            val timing = listOfNotNull(
                d.firstMealMin?.let { "Usual first food or drink" to Dates.time(it) },
                d.lastMealMin?.let { "Usual last food or drink" to Dates.time(it) },
                d.lateEnergyPct?.let { "Energy eaten after 20:00" to "${f0(it)}%" })
            val left = if (timing.isNotEmpty()) table(M, y + 134f, 270f, "MEAL TIMING", timing) else y + 130f
            y = maxOf(left, tb) + 10f
            c.drawText("Logged days = 800 kcal or more recorded. Takeaway items from delivery apps carry calories only.", M, y, p.text(7f, MUTED)); y += 6f
        } else { c.drawText("No complete days of food logging in this period.", M, y, p.text(9f, MUTED)); y += 14f }

        // Activity and sleep
        pageTitle = "Activity, sleep, bladder and bowel"
        startPage()
        section("Activity and sleep")
        val half = (W - 2 * M - 12f) / 2
        val act = listOfNotNull(
            "Average steps" to (d.avgSteps?.let { f0(it) } ?: "not recorded"),
            "Days with steps" to "${d.stepDays} of $days",
            "Exercise sessions" to "${d.exerciseSessions}",
            "Exercise time" to "${f0(d.exerciseMinutes)} min",
            *d.exerciseTypes.take(4).map { (t, n, mins) -> "· $t" to "$n × · ${f0(mins)} min" }.toTypedArray())
        val sleep = listOfNotNull(
            "Average sleep" to (d.avgSleep?.let { "${uk.matty77o.leanline.engine.Hm.of(it)} (guide 7–9 h)" } ?: "not recorded"),
            "Nights recorded" to "${d.sleepNights}",
            d.avgBedMin?.let { "Usual bedtime" to Dates.time(((it % 1440) + 1440) % 1440) },
            d.avgWakeMin?.let { "Usual wake time" to Dates.time(((it % 1440) + 1440) % 1440) },
            d.avgInterruptions?.let { "Wakings a night" to f1(it) },
            d.avgDeepMin?.let { "Deep sleep" to "${f0(it)} min" },
            d.avgRemMin?.let { "REM sleep" to "${f0(it)} min" })
        val e1 = table(M, y, half, "ACTIVITY", act)
        val e2 = table(M + half + 12f, y, half, "SLEEP", sleep)
        y = maxOf(e1, e2) + 14f
        if (d.seizureEvents.isNotEmpty() || d.seizureHistory.isNotEmpty()) {
            if (y > H - 240f) startPage()
            section("Seizure events (user-reported)")
            // Trend: seizures per month as a line, with the count on each point.
            run {
                val months = uk.matty77o.leanline.engine.SeizureTrend.monthly(d.seizureHistory.ifEmpty { d.seizureEvents }, d.toDay, Dates.zone)
                c.drawText("Seizures per month", M, y + 2f, p.text(8.8f, NAVY, bold = true)); y += 12f
                val h = 78f; val left = M + 24f; val top = y + 6f; val w = W - M - left
                val max = (months.maxOf { it.second }).coerceAtLeast(1).let { kotlin.math.ceil(it * 1.25).toInt().coerceAtLeast(2) }
                val steps = minOf(max, 4)
                for (i in 0..steps) {
                    val v = max.toDouble() * i / steps; val yy = top + h - (v / max).toFloat() * h
                    c.drawLine(left, yy, left + w, yy, p.stroke(LINE, 0.6f))
                    p.right(c, if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.UK, "%.1f", v), left - 5f, yy + 3f, p.text(7f, MUTED))
                }
                val slot = w / months.size
                val pts = months.mapIndexed { i, (_, n) -> (left + slot * i + slot / 2) to (top + h - n.toFloat() / max * h) }
                val path = android.graphics.Path().apply { pts.forEachIndexed { i, (x, yy) -> if (i == 0) moveTo(x, yy) else lineTo(x, yy) } }
                c.drawPath(path, p.stroke(RED, 1.6f))
                pts.forEachIndexed { i, (x, yy) ->
                    val n = months[i].second
                    c.drawCircle(x, yy, 2.6f, p.fill(if (n > 0) RED else MUTED))
                    if (n > 0) p.center(c, n.toString(), x, yy - 5f, p.text(7.2f, RED, bold = true))
                    p.center(c, months[i].first.format(java.time.format.DateTimeFormatter.ofPattern("MMM yyyy", Locale.UK)).replace("Sept", "Sep"),
                        x, top + h + 11f, p.text(6.6f, MUTED))
                }
                c.drawLine(left, top + h, left + w, top + h, p.stroke(MUTED, 0.8f))
                y = top + h + 24f
            }
            // With diabetes: categories by what glucose showed when each seizure started, and a bar graph per month.
            if (d.seizureFinding.isNotEmpty()) run {
                val F = uk.matty77o.leanline.engine.SeizureGlucose.Finding.entries
                val colour = { f: uk.matty77o.leanline.engine.SeizureGlucose.Finding? -> when (f) {
                    uk.matty77o.leanline.engine.SeizureGlucose.Finding.LOW_AT_START -> RED
                    uk.matty77o.leanline.engine.SeizureGlucose.Finding.NOT_LOW_AT_START -> NAVY
                    else -> MUTED } }
                val history = d.seizureHistory.ifEmpty { d.seizureEvents }
                need(150f)
                c.drawText("By glucose when the seizure started", M, y + 2f, p.text(8.8f, NAVY, bold = true)); y += 12f
                c.drawText("Possibly Diabetes Induced = below 3.9 mmol/L when it started, or any lows (below 3.9) in the 24 hours before, unless it was 6.0 or more", M, y, p.text(7f, MUTED)); y += 10f
                c.drawText("when it started. Possibly Epilepsy Induced = 6.0 or more at the start, or not low with no lows before. Lows only afterwards don't count. Readings only, not a diagnosis.", M, y, p.text(7f, MUTED)); y += 11f
                var lx = M
                F.forEach { f ->
                    val n = history.count { d.seizureFinding[it.recordedAtMs] == f }
                    c.drawRoundRect(RectF(lx, y - 6f, lx + 8f, y + 1f), 1.5f, 1.5f, p.fill(colour(f)))
                    val t = "${f.label}: $n"
                    c.drawText(t, lx + 11f, y, p.text(7.5f, INK)); lx += 11f + p.text(7.5f, INK).measureText(t) + 14f
                }
                y += 10f
                val months = uk.matty77o.leanline.engine.SeizureTrend.monthlyByFinding(history, { d.seizureFinding[it.recordedAtMs] }, d.toDay, Dates.zone)
                val h = 70f; val left = M + 24f; val top = y + 6f; val w = W - M - left
                val max = months.maxOf { (_, m) -> m.values.maxOrNull() ?: 0 }.coerceAtLeast(1).let { kotlin.math.ceil(it * 1.25).toInt().coerceAtLeast(2) }
                val steps = minOf(max, 4)
                for (i in 0..steps) {
                    val v = max.toDouble() * i / steps; val yy = top + h - (v / max).toFloat() * h
                    c.drawLine(left, yy, left + w, yy, p.stroke(LINE, 0.6f))
                    p.right(c, if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.UK, "%.1f", v), left - 5f, yy + 3f, p.text(7f, MUTED))
                }
                val slot = w / months.size; val bw = slot * 0.7f / F.size
                months.forEachIndexed { i, (m, counts) ->
                    val x0 = left + slot * i + slot * 0.15f
                    F.forEachIndexed { k, f ->
                        val n = counts[f] ?: 0
                        if (n > 0) {
                            val bx = x0 + k * bw
                            c.drawRoundRect(RectF(bx + 0.6f, top + h - n.toFloat() / max * h, bx + bw - 0.6f, top + h), 1.2f, 1.2f, p.fill(colour(f)))
                            p.center(c, n.toString(), bx + bw / 2, top + h - n.toFloat() / max * h - 3f, p.text(6.6f, colour(f), bold = true))
                        }
                    }
                    p.center(c, m.format(java.time.format.DateTimeFormatter.ofPattern("MMM yyyy", Locale.UK)).replace("Sept", "Sep"),
                        left + slot * i + slot / 2, top + h + 11f, p.text(6.6f, MUTED))
                }
                c.drawLine(left, top + h, left + w, top + h, p.stroke(MUTED, 0.8f))
                y = top + h + 24f
            }
            c.drawText("These are events entered by the patient, not medically verified diagnoses.", M, y, p.text(7.5f, MUTED)); y += 12f
            c.drawText("${d.seizureEvents.size} event(s) in this report period; a 48-hour precautionary exercise pause was applied after each event.", M, y, p.text(7.5f, INK)); y += 13f
            d.seizureEvents.sortedBy { it.recordedAtMs }.forEach { event ->
                if (y > H - 55f) startPage()
                val stamp = java.time.Instant.ofEpochMilli(event.recordedAtMs).atZone(Dates.zone).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.UK))
                val kind = when (event.convulsive) { true -> " · shaking or jerking"; false -> " · no shaking"; null -> "" }
                val note = if (event.notes.isBlank()) "" else " · " + event.notes
                c.drawText(p.fit(stamp + " · " + uk.matty77o.leanline.engine.SeizureEnergy.duration(event.durationSec) + kind + note, W - 2 * M, p.text(7.5f, INK)), M, y, p.text(7.5f, INK)); y += 11f
                d.seizureFinding[event.recordedAtMs]?.let { f -> c.drawText("   " + f.label, M, y, p.text(7f, if (f == uk.matty77o.leanline.engine.SeizureGlucose.Finding.LOW_AT_START) RED else NAVY, bold = true)); y += 10f }
                d.seizureGlucose[event.recordedAtMs]?.let { g ->
                    c.drawText(p.fit("   " + g, W - 2 * M, p.text(7f, MUTED)), M, y, p.text(7f, if (g.startsWith("Glucose was low")) RED else MUTED)); y += 10f
                }
            }
            y += 5f
        }

        val t = toiletStats(d.toilet)
        section("Bladder and fluids")
        if (t != null || d.avgFluidMl != null) {
            val urineRows = listOfNotNull(
                t?.let { "Days with toilet log" to "${it.days}" },
                t?.let { "Urination, per day" to "${f1(it.urinePerDay)} (typical 4–7)" },
                t?.let { "Night-time urination" to "${f1(it.nightPerNight)} a night" },
                t?.let { "Measured voids" to "${it.measuredVoids} of ${it.voids}" },
                t?.avgVoidMl?.let { "Average voided volume" to "${f0(it)} ml" },
                t?.maxVoidMl?.let { "Largest voided volume" to "$it ml" },
                t?.someUrgencyPct?.let { "Any urgency" to "${f0(it)}% of ${t.urgencyRecorded}" },
                t?.urgentPct?.let { "Strong urgency" to "${f0(it)}%" },
                d.avgFluidMl?.let { "Fluid intake" to "${f1(it / 1000)} L/day (guide 1.5–2 L)" },
                d.avgEveningFluidMl?.let { "Fluid after 18:00" to "${f0(it)} ml/day" })
            val tb = table(M, y, half, "URINE AND FLUIDS", urineRows)
            // Urine colour chart distribution
            if (t != null && t.colourRecorded > 0) {
                val x0 = M + half + 12f; val top = y; val w = half; val h = 100f
                c.drawText("URINE COLOUR (${t.colourRecorded} recorded)", x0, top + 9f, p.text(7.6f, NAVY, bold = true))
                val shades = intArrayOf(Color.rgb(250, 250, 225), Color.rgb(250, 246, 190), Color.rgb(248, 238, 150), Color.rgb(244, 226, 100),
                    Color.rgb(236, 206, 60), Color.rgb(222, 180, 40), Color.rgb(196, 146, 30), Color.rgb(160, 110, 30))
                val maxC = t.colours.maxOrNull()!!.coerceAtLeast(1)
                val slot = w / 8
                for (i in 0 until 8) {
                    val bh = t.colours[i].toFloat() / maxC * (h - 30f)
                    val x = x0 + i * slot
                    c.drawRoundRect(RectF(x + 4f, top + h - bh, x + slot - 4f, top + h), 2f, 2f, p.fill(shades[i]))
                    c.drawRoundRect(RectF(x + 4f, top + h - bh, x + slot - 4f, top + h), 2f, 2f, p.stroke(Color.rgb(200, 190, 150), 0.6f))
                    p.center(c, "${i + 1}", x + slot / 2, top + h + 10f, p.text(7f, MUTED))
                    if (t.colours[i] > 0) p.center(c, "${t.colours[i]}", x + slot / 2, top + h - bh - 3f, p.text(7f, NAVY, bold = true))
                }
                c.drawText("1–3 well hydrated · 4–8 increasingly concentrated", x0, top + h + 22f, p.text(7f, MUTED))
                y = maxOf(tb, top + h + 28f) + 12f
            } else y = tb + 12f
        } else { c.drawText("No toilet visits or drinks logged in this period.", M, y, p.text(9f, MUTED)); y += 14f }

        section("Bowel")
        if (t != null && t.stools > 0) {
            need(150f)
            val bowelRows = listOfNotNull(
                "Bowel movements" to "${t.stools} (${f1(t.stoolsPerDay * 7)} a week)",
                t.bristolPct(3..4)?.let { "Types 3–4" to "${f0(it)}%" },
                t.bristolPct(1..2)?.let { "Types 1–2 (hard)" to "${f0(it)}%" },
                t.bristolPct(5..7)?.let { "Types 5–7 (soft to liquid)" to "${f0(it)}%" },
                t.strainingPct?.let { "Straining" to "${f0(it)}% of ${t.strainingRecorded}" },
                *t.sizes.entries.sortedBy { listOf("SMALL", "MEDIUM", "LARGE").indexOf(it.key) }
                    .map { "Size: ${it.key.lowercase()}" to "${it.value}" }.toTypedArray())
            val tb = table(M, y, half, "BOWEL MOVEMENTS", bowelRows)
            if (t.bristolRecorded > 0) {
                val x0 = M + half + 12f; val top = y; val w = half; val h = 100f
                c.drawText("BRISTOL STOOL CHART (${t.bristolRecorded} recorded)", x0, top + 9f, p.text(7.6f, NAVY, bold = true))
                val maxB = t.bristol.maxOrNull()!!.coerceAtLeast(1)
                val slot = w / 7
                for (i in 0 until 7) {
                    val col = when (i + 1) { 1, 2 -> ORANGE; 3, 4 -> GREEN; 5 -> AMBER; else -> RED }
                    val bh = t.bristol[i].toFloat() / maxB * (h - 30f)
                    val x = x0 + i * slot
                    c.drawRoundRect(RectF(x + 4f, top + h - bh, x + slot - 4f, top + h), 2f, 2f, p.fill(col))
                    p.center(c, "${i + 1}", x + slot / 2, top + h + 10f, p.text(7f, MUTED))
                    if (t.bristol[i] > 0) p.center(c, "${t.bristol[i]}", x + slot / 2, top + h - bh - 3f, p.text(7f, NAVY, bold = true))
                }
                c.drawText("1–2 hard · 3–4 typical · 5 soft · 6–7 loose to liquid", x0, top + h + 22f, p.text(7f, MUTED))
                y = maxOf(tb, top + h + 28f) + 12f
            } else y = tb + 12f
        } else { c.drawText("No bowel movements logged in this period.", M, y, p.text(9f, MUTED)); y += 14f }

        // Mood and wellbeing
        moodStats(d.moods)?.let { ms ->
            need(190f)
            section("Mood check-ins (${ms.total} over ${ms.days} days, asked at 10:00, 15:00 and 22:00)")
            val maxC = ms.counts.values.maxOrNull()?.coerceAtLeast(1) ?: 1
            val barLeft = M + 62f; val barW = (W - 2 * M) / 2 - 80f
            MoodStats.ORDER.filter { (ms.counts[it] ?: 0) > 0 }.forEachIndexed { i, mood ->
                val yy = y + i * 14f; val n = ms.counts[mood] ?: 0
                c.drawText(MoodStats.label(mood), M, yy + 8f, p.text(8f, INK))
                c.drawRoundRect(RectF(barLeft, yy, barLeft + barW * n / maxC, yy + 9f), 3f, 3f, p.fill(if (mood in MoodStats.LOW_MOODS) ORANGE else if (mood == "GREAT" || mood == "GOOD") GREEN else BLUE))
                c.drawText("$n", barLeft + barW * n / maxC + 4f, yy + 8f, p.text(7.6f, NAVY, bold = true))
            }
            val rowsShown = MoodStats.ORDER.count { (ms.counts[it] ?: 0) > 0 }
            val slotRows = listOf("MORNING" to "Morning", "AFTERNOON" to "Afternoon", "EVENING" to "Evening").mapNotNull { (k, label) ->
                ms.bySlot[k]?.let { mc -> val tot = mc.values.sum(); label to "${tot} · ${f0(MoodStats.LOW_MOODS.sumOf { mc[it] ?: 0 } * 100.0 / tot)}% low/stressed" } } +
                listOf("Activity agreed" to "${ms.agreed} of ${ms.total}", "Agreed and done" to "${ms.done} of ${ms.agreed}", "Declined" to "${ms.declined}")
            val tEnd = table(M + (W - 2 * M) / 2 + 6f, y, (W - 2 * M) / 2 - 6f, "BY TIME OF DAY AND FOLLOW-THROUGH", slotRows)
            y = maxOf(y + rowsShown * 14f, tEnd) + 10f
            // Most recent check-ins
            val recent = d.moods.sortedByDescending { it.epochMs }.take(8)
            need(30f + recent.size * 13f)
            c.drawRect(M, y, W - M, y + 15f, p.fill(NAVY))
            listOf("When" to M + 6f, "Mood" to M + 110f, "${uk.matty77o.leanline.lemy.LemyName.value} suggested" to M + 190f, "Outcome" to W - M - 90f).forEach { (h, x) -> c.drawText(h, x, y + 10.5f, p.text(7.6f, Color.WHITE, bold = true)) }
            y += 15f
            recent.forEachIndexed { i, r ->
                if (i % 2 == 0) c.drawRect(M, y, W - M, y + 13f, p.fill(PANEL))
                val t = java.time.Instant.ofEpochMilli(r.epochMs).atZone(Dates.zone)
                c.drawText("${Dates.uk(t.toLocalDate().toEpochDay()).substring(0, 5)} ${"%02d:%02d".format(t.hour, t.minute)}", M + 6f, y + 9.5f, p.text(7.6f, INK))
                c.drawText(MoodStats.label(r.mood), M + 110f, y + 9.5f, p.text(7.6f, if (r.mood in MoodStats.LOW_MOODS) ORANGE else INK, bold = true))
                c.drawText(p.fit(r.suggestion, W - M - 100f - (M + 190f), p.text(7.6f, INK)), M + 190f, y + 9.5f, p.text(7.6f, INK))
                val out = when { !r.promised -> "Declined"; r.done == true -> "Done"; r.done == false -> "Not done"; else -> "Not checked" }
                c.drawText(out, W - M - 90f, y + 9.5f, p.text(7.6f, when (out) { "Done" -> GREEN; "Declined", "Not done" -> ORANGE; else -> MUTED }, bold = true))
                y += 13f
            }
            y += 4f
            c.drawText("Self-reported at ${uk.matty77o.leanline.lemy.LemyName.value}'s check-ins. Walks outside are confirmed by GPS and steps; indoor moves by steps.", M, y + 6f, p.text(7f, MUTED)); y += 12f
        }

        // Data completeness
        need(140f)
        section("Data completeness")
        val comp = listOf(
            "Food logged (800 kcal+)" to d.loggedDays, "Weigh-ins" to d.weights.size, "Steps recorded" to d.stepDays,
            "Sleep recorded" to d.sleepNights, "Toilet log used" to (t?.days ?: 0), "Drinks logged" to d.fluidDays)
        comp.forEachIndexed { i, (label, n) ->
            val yy = y + i * 15f
            c.drawText(label, M, yy + 8f, p.text(8.2f, INK))
            val bx = M + 140f; val bw = W - M - bx - 60f
            c.drawRoundRect(RectF(bx, yy, bx + bw, yy + 9f), 4.5f, 4.5f, p.fill(PANEL))
            val frac = (n.toFloat() / days).coerceIn(0f, 1f)
            if (frac > 0) c.drawRoundRect(RectF(bx, yy, bx + bw * frac, yy + 9f), 4.5f, 4.5f, p.fill(if (frac >= 0.7f) GREEN else if (frac >= 0.4f) AMBER else ORANGE))
            p.right(c, if (label == "Weigh-ins") "$n" else "$n of $days days", W - M, yy + 8f, p.text(8f, NAVY, bold = true))
        }
        y += comp.size * 15f + 6f
        g?.activePct?.let { c.drawText("CGM sensor active ${f0(it)}% of the period.", M, y + 4f, p.text(7.4f, MUTED)) }

        return pageNo
    }

    /** The Lemy app icon (gradient tile, progress ring and falling line), drawn as vectors so it's crisp in the PDF. */
    fun drawLogo(c: Canvas, x: Float, y: Float, size: Float) {
        val k = size / 108f
        val tile = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(x, y + size, x + size, y, Color.rgb(30, 102, 224), Color.rgb(10, 62, 158), android.graphics.Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(RectF(x, y, x + size, y + size), size * 0.24f, size * 0.24f, tile)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 7f * k; strokeCap = Paint.Cap.ROUND }
        val oval = RectF(x + 28f * k, y + 28f * k, x + 80f * k, y + 80f * k)
        c.drawArc(oval, -90f, 360f, false, ring.apply { color = Color.rgb(58, 123, 234) })
        c.drawArc(oval, -150f, 60f, false, ring.apply { color = Color.WHITE })
        val line = Path().apply { moveTo(x + 40f * k, y + 46f * k); lineTo(x + 50f * k, y + 56f * k); lineTo(x + 56f * k, y + 52f * k); lineTo(x + 68f * k, y + 64f * k) }
        c.drawPath(line, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 6f * k; color = Color.WHITE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND })
        c.drawPath(Path().apply { moveTo(x + 62f * k, y + 66f * k); lineTo(x + 70f * k, y + 66f * k); lineTo(x + 70f * k, y + 58f * k); close() }, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
    }

    /** Small paint helper so the drawing code stays readable. */
    private class Paints {
        fun text(size: Float, colour: Int, bold: Boolean = false, spacing: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; color = colour; letterSpacing = spacing
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        fun fill(colour: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour; style = Paint.Style.FILL }
        fun stroke(colour: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour; style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        fun right(c: Canvas, s: String, x: Float, y: Float, paint: Paint) = c.drawText(s, x - paint.measureText(s), y, paint)
        fun center(c: Canvas, s: String, x: Float, y: Float, paint: Paint) = c.drawText(s, x - paint.measureText(s) / 2, y, paint)
        fun fit(s: String, width: Float, paint: Paint): String {
            if (paint.measureText(s) <= width) return s
            var t = s
            while (t.isNotEmpty() && paint.measureText("$t…") > width) t = t.dropLast(1)
            return "$t…"
        }
    }
}
