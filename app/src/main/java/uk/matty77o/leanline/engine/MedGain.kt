package uk.matty77o.leanline.engine

/**
 * Notices weight going up after starting (or changing) a medicine that's linked to weight gain, and responds:
 * a little less food (150 kcal a day, inside the usual 25 % deficit cap and safe minimum) and more activity.
 * It can't prove the medicine is the cause, so it says "since you started", never "because of".
 * No calorie change for insulin or other medicines that can cause hypos (less food can mean lows), for anyone with
 * an eating disorder history, or around pregnancy: activity only, and a suggestion to talk to their team.
 * Leanline's adaptive maintenance (from 14+ fully logged days) also adjusts by itself as the real trend comes in.
 */
object MedGain {
    const val EXTRA_KCAL = 150.0
    /** Medicines where eating less can cause lows: no automatic calorie cut. */
    private val HYPO = setOf("gliclazide", "glimepiride", "glipizide", "glibenclamide", "glyburide", "tolbutamide", "repaglinide", "nateglinide")

    data class Assessment(val medicines: List<String>, val sinceDay: Long, val kgSince: Double, val kgPerWeek: Double,
                          val extraKcal: Double, val extraStepsPerDay: Int, val message: String)

    fun assess(entries: List<MedWeight.Entry>, trend: List<TrendPoint>, plannedKgPerWeek: Double, today: Long,
               h: HealthProfile, usesInsulin: Boolean): Assessment? {
        if (!h.medicineAdjust) return null
        val recent = entries.filter { e ->
            val d = e.sinceDay() ?: return@filter false
            d in (today - 365)..(today - 21) && (MedWeight.known(e.name.lowercase())?.effect == MedWeight.Effect.GAIN)
        }
        if (recent.isEmpty()) return null
        val start = recent.minOf { it.sinceDay()!! }
        val after = trend.filter { it.epochDay >= start }
        if (after.size < 10 || after.last().epochDay - after.first().epochDay < 21) return null
        val atStart = trend.lastOrNull { it.epochDay <= start }?.trend ?: after.first().trend
        val kgSince = trend.last().trend - atStart
        val last28 = trend.filter { it.epochDay >= today - 28 }
        val perWeek = if (last28.size >= 2) (last28.last().trend - last28.first().trend) / (last28.last().epochDay - last28.first().epochDay).coerceAtLeast(1) * 7 else 0.0
        // Gaining, or not losing when the plan says you should be.
        val rising = kgSince >= 1.0 || perWeek > 0.1 || (plannedKgPerWeek >= 0.25 && perWeek > -0.05 && kgSince > 0.3)
        if (!rising) return null

        val names = recent.map { it.name }
        val noCut = usesInsulin || h.type2.insulin == true || h.type2.hypoRiskMedicine == true || h.eatingDisorderHistory || h.pregnancyRelated ||
            entries.any { MedWeight.isInsulin(it.name) || it.name.lowercase() in HYPO }
        val extra = if (noCut) 0.0 else EXTRA_KCAL
        val steps = 2000
        val list = names.joinToString(" and ")
        val f = { v: Double -> String.format(java.util.Locale.UK, "%.1f", v) }
        val msg = "Your weight trend is up ${f(kgSince)} kg since you started $list, which is linked to weight gain in studies. It may not be the only reason. " +
            (if (extra > 0) "Leanline has taken ${EXTRA_KCAL.toInt()} kcal a day off your target (never below your safe minimum) and suggests " else "Leanline isn't cutting your calories because of the risk of lows or your health answers; instead it suggests ") +
            "about ${String.format(java.util.Locale.UK, "%,d", steps)} more steps a day or a 20-minute workout most days. Keep taking it as prescribed and mention the weight change to your GP or pharmacist: there may be other options."
        return Assessment(names, start, kgSince, perWeek, extra, steps, msg)
    }
}
