package uk.matty77o.leanline.engine

/** Splits a scale reading into what's likely tissue change vs short-term fluctuation. */
data class WeightMeaning(
    val actualKg: Double,
    val trendKg: Double,
    val shortTermKg: Double,          // actual - trend: water, gut contents, glycogen. Not fat.
    val trendLostKg: Double,          // start trend - current trend
    val estFatLostKg: Double,         // estimate only
    val estLeanLostKg: Double,
    val notes: List<String>
)

object WeightAnalysis {
    fun explain(startKg: Double, trend: List<TrendPoint>, m: Metabolic): WeightMeaning? {
        val last = trend.lastOrNull() ?: return null
        val trendLost = startKg - last.trend
        // integrate the Forbes partition from start to current trend weight
        var fat = BodyComposition.fatMassKg(m.body(startKg))
        var fatLost = 0.0
        val steps = 200
        val dw = trendLost / steps
        repeat(steps) {
            val f = BodyComposition.fatFractionOfLoss(fat) * dw
            fat -= f; fatLost += f
        }
        val short = last.actual - last.trend
        val notes = mutableListOf<String>()
        when {
            short > 0.5 -> notes += "Today's reading is ${fmt(short, 2)} kg above your recent average. That's almost certainly water, food still being digested or refilled glycogen, not fat. Salty or carb-heavy meals, a late meal, or not having been to the toilet yet all do this."
            short < -0.5 -> notes += "Today's reading is ${fmt(-short, 2)} kg below your recent average. Nice. Part of a quick drop is usually water, so keep weighing the same way and you'll see how much sticks."
            else -> notes += "Today's reading is close to your recent average, so day-to-day noise is small right now."
        }
        notes += "Fat leaves the body mostly as carbon dioxide you breathe out, plus water. It isn't sweated or passed out."
        return WeightMeaning(last.actual, last.trend, short, trendLost, fatLost, trendLost - fatLost, notes)
    }
}
