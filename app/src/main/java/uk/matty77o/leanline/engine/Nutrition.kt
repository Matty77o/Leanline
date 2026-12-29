package uk.matty77o.leanline.engine

import kotlin.math.abs
import kotlin.math.max

/** UK label nutrients. Carbohydrate is UK "available" carbohydrate (fibre is listed separately). */
data class Nutrients(
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val fat: Double = 0.0,
    val satFat: Double = 0.0,
    val carbs: Double = 0.0,
    val sugars: Double = 0.0,
    val fibre: Double = 0.0,
    val salt: Double = 0.0,
    val polyols: Double = 0.0,
    val alcohol: Double = 0.0
) {
    val kj get() = kcal * Energy.KJ_PER_KCAL
    val sodium get() = salt / 2.5

    fun scale(f: Double) = Nutrients(kcal * f, protein * f, fat * f, satFat * f, carbs * f, sugars * f, fibre * f, salt * f, polyols * f, alcohol * f)

    operator fun plus(o: Nutrients) = Nutrients(kcal + o.kcal, protein + o.protein, fat + o.fat, satFat + o.satFat, carbs + o.carbs,
        sugars + o.sugars, fibre + o.fibre, salt + o.salt, polyols + o.polyols, alcohol + o.alcohol)

    companion object {
        val ZERO = Nutrients()
        fun sum(list: List<Nutrients>) = list.fold(ZERO) { a, b -> a + b }
    }
}

data class ConsistencyCheck(val declaredKcal: Double, val computedKcal: Double, val diffKcal: Double, val ok: Boolean,
                            /** The most likely reason the figures disagree, when one fits. */
                            val likelyCause: String? = null) {
    val message get() = if (ok) "Calories match the nutrients (within tolerance)"
    else "Label says ${fmt(declaredKcal, 0)} kcal but the nutrients add up to ${fmt(computedKcal, 0)} kcal - please double-check" +
        (likelyCause?.let { ". $it" } ?: "")
}

object Nutrition {
    /** Grams consumed → nutrients, from per-100 g (or per-100 ml) values. */
    fun forQuantity(per100: Nutrients, grams: Double) = per100.scale(grams / 100.0)

    /** EU/UK labelling energy conversion factors (Regulation 1169/2011, retained in UK law). */
    fun atwaterKcal(n: Nutrients): Double =
        4.0 * n.protein + 4.0 * max(0.0, n.carbs - n.polyols) + 2.4 * n.polyols + 2.0 * n.fibre + 9.0 * n.fat + 7.0 * n.alcohol

    /** Flags labels whose stated energy doesn't match the macros (tolerance: 15 kcal or 12%). */
    fun check(per100: Nutrients): ConsistencyCheck {
        val computed = atwaterKcal(per100)
        val diff = per100.kcal - computed
        val tol = max(15.0, per100.kcal * 0.12)
        val ok = abs(diff) <= tol
        return ConsistencyCheck(per100.kcal, computed, diff, ok, if (ok) null else likelyCause(per100, computed, tol))
    }

    /**
     * Why a label's calories might not match its nutrients. Only the common, checkable mix-ups:
     * energy typed in kJ, or US-style carbs that include fibre.
     * It never changes anything; it just says what to look for on the pack.
     */
    private fun likelyCause(n: Nutrients, computed: Double, tol: Double): String? = when {
        computed > 0 && abs(n.kcal - computed * Energy.KJ_PER_KCAL) <= tol * Energy.KJ_PER_KCAL ->
            "The calories look like the kJ figure: about ${fmt(n.kcal / Energy.KJ_PER_KCAL, 0)} kcal"
        n.fibre > 0 && abs(n.kcal - (computed - 4.0 * n.fibre)) <= tol ->
            "The carbs look like a US-style total that includes fibre"
        computed < 1 && n.kcal > 30 -> "The carbs, protein and fat look like they're missing"
        else -> null
    }

    /** Internal sanity rules that make a label impossible rather than just inconsistent. */
    fun impossibilities(per100: Nutrients, isLiquid: Boolean = false): List<String> {
        val out = mutableListOf<String>()
        if (per100.sugars > per100.carbs + 0.5) out += "Sugars are higher than total carbohydrate"
        if (per100.satFat > per100.fat + 0.5) out += "Saturates are higher than total fat"
        val mass = per100.protein + per100.fat + per100.carbs + per100.fibre + per100.salt + per100.alcohol
        if (!isLiquid && mass > 102.0) out += "Nutrients add up to more than 100 g per 100 g"
        if (per100.kcal > 900.0) out += "More than 900 kcal per 100 g is not physically possible"
        if (per100.kcal < 0 || per100.protein < 0 || per100.fat < 0 || per100.carbs < 0) out += "Negative values"
        return out
    }

    fun kcalFromKj(kj: Double) = kj / Energy.KJ_PER_KCAL
    fun saltFromSodium(sodiumG: Double) = sodiumG * 2.5
}

object Recipes {
    /** Sum of each ingredient's per-100 g values scaled to the grams used. */
    fun total(items: List<Pair<Nutrients, Double>>): Nutrients = Nutrients.sum(items.map { (per100, g) -> Nutrition.forQuantity(per100, g) })
}
