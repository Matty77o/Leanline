package uk.matty77o.leanline.engine

import java.util.Locale

/**
 * What the Today header shows: the big ring, the two bars under it and the three small rings. People who mainly
 * watch sugar, carbs or fat can put that first instead of calories.
 */
object TodayRings {
    enum class Kind { LIMIT, GOAL }
    enum class Metric(val label: String, val unit: String, val kind: Kind) {
        CALORIES("Calories", "kcal", Kind.LIMIT), CARBS("Carbs", "g", Kind.LIMIT), SUGARS("Sugar", "g", Kind.LIMIT), FAT("Fat", "g", Kind.LIMIT),
        SAT_FAT("Saturates", "g", Kind.LIMIT), SALT("Salt", "g", Kind.LIMIT), PROTEIN("Protein", "g", Kind.GOAL), FIBRE("Fibre", "g", Kind.GOAL),
        WATER("Water", "L", Kind.GOAL), STEPS("Steps", "", Kind.GOAL)
    }
    data class Layout(val hero: Metric, val bars: List<Metric>, val rings: List<Metric>) {
        fun encode() = "hero=${hero.name};bars=${bars.joinToString(",") { it.name }};rings=${rings.joinToString(",") { it.name }}"
    }
    val DEFAULT = Layout(Metric.CALORIES, listOf(Metric.CARBS, Metric.FAT), listOf(Metric.PROTEIN, Metric.WATER, Metric.STEPS))

    fun decode(s: String?): Layout {
        if (s.isNullOrBlank()) return DEFAULT
        val m = s.split(';').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        fun list(k: String, n: Int, d: List<Metric>) = m[k]?.split(',')?.mapNotNull { v -> Metric.entries.firstOrNull { it.name == v } }?.takeIf { it.size == n } ?: d
        return Layout(m["hero"]?.let { v -> Metric.entries.firstOrNull { it.name == v } } ?: DEFAULT.hero, list("bars", 2, DEFAULT.bars), list("rings", 3, DEFAULT.rings))
    }

    /** Today's amount and target for a metric (water in ml, shown in litres). */
    data class Amount(val value: Double, val target: Double)

    /** Number shown in the middle: what's left (or over) for limits, how much so far for goals. */
    fun centre(m: Metric, a: Amount): String = when {
        m == Metric.WATER -> litres(a.value)
        m.kind == Kind.LIMIT -> fmt(m, kotlin.math.abs(a.target - a.value))
        else -> fmt(m, a.value)
    }
    fun caption(m: Metric, a: Amount): String = when {
        m == Metric.WATER -> "of ${litres(a.target)} L"
        m.kind == Kind.LIMIT -> (if (a.value > a.target) "${unitWord(m)} over" else "${unitWord(m)} left")
        m == Metric.STEPS -> "of ${fmt(m, a.target)}"
        else -> "of ${fmt(m, a.target)} ${m.unit}"
    }
    fun over(m: Metric, a: Amount) = m.kind == Kind.LIMIT && a.target > 0 && a.value > a.target
    fun progress(a: Amount) = if (a.target > 0) a.value / a.target else 0.0
    private fun unitWord(m: Metric) = if (m == Metric.CALORIES) "kcal" else "${m.unit} ${m.label.lowercase()}".trim()
    fun fmt(m: Metric, v: Double): String = when (m) {
        Metric.SALT -> String.format(Locale.UK, "%.1f", v)
        else -> String.format(Locale.UK, "%,.0f", v)
    }
    private fun litres(ml: Double) = java.math.BigDecimal(ml.toInt()).divide(java.math.BigDecimal(1000)).stripTrailingZeros().toPlainString()

    /** A food's amount of the focus metric, or null when the focus isn't a nutrient (calories, water, steps). */
    fun foodValue(m: Metric, carbs: Double?, sugars: Double?, fat: Double?, satFat: Double?, salt: Double?, protein: Double?, fibre: Double?): Double? = when (m) {
        Metric.CARBS -> carbs; Metric.SUGARS -> sugars; Metric.FAT -> fat; Metric.SAT_FAT -> satFat
        Metric.SALT -> salt; Metric.PROTEIN -> protein; Metric.FIBRE -> fibre
        else -> null
    }
    /** "12 g sugar", "0.8 g salt". */
    fun foodText(m: Metric, v: Double): String = (if (m == Metric.SALT || v < 10) String.format(Locale.UK, "%.1f", v) else String.format(Locale.UK, "%,.0f", v)) +
        " g " + m.label.lowercase()

    /** Today's target for a nutrient focus, or null. */
    fun targetOf(m: Metric, t: Targets): Double? = foodValue(m, t.carbs, t.sugars, t.fat, t.satFat, t.salt, t.protein, t.fibre)
    /** A meal's share of the focus target, by its share of the day's calories: "≈20 g sugar". */
    fun mealShare(m: Metric, t: Targets, mealKcal: Double): String? {
        val day = targetOf(m, t) ?: return null
        if (t.kcal <= 0) return null
        return "≈" + foodText(m, day * mealKcal / t.kcal)
    }
}
