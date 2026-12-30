package uk.matty77o.leanline.engine

import java.util.Locale

/**
 * Recipes served as separate parts (rice and meatballs, chilli and rice, chicken, potatoes and veg): people don't eat
 * "1 of 4 portions" of each part, they take more rice or fewer meatballs. This finds the parts you can see on the
 * plate, asks how many grams of each you had, and counts the rest of the dish (sauce, oil, onions, spices) by portion.
 *
 * Dry starches (rice, pasta, noodles, couscous…) are usually weighed dry in a recipe but eaten cooked, so their cooked
 * weight is estimated with typical cooking yields. That's flagged as an estimate wherever it's used.
 */
object RecipeParts {
    data class Ingredient(val name: String, val grams: Double, val per100: Nutrients)

    data class Part(
        val name: String,
        /** Weight as it went into the recipe, and its nutrition per 100 g at that weight. */
        val recipeG: Double,
        val recipePer100: Nutrients,
        /** What sort of food it is for cooking (null: no weight change, like bread or salad). */
        val kind: Cooking.Kind?,
        /** How it was cooked (null when [kind] is null or it went in already cooked). */
        val method: Cooking.Method?,
        /** "How many grams of rice did you have?" wording. */
        val noun: String,
    ) {
        /** Cooked weight ÷ recipe weight (1 when nothing changes). */
        val yield: Double get() = if (kind != null && method != null) Cooking.yieldOf(kind, method) else 1.0
        /** What it weighs on the plate in total. */
        val servedTotalG: Double get() = recipeG * yield
        /** Nutrition per 100 g as served. */
        val servedPer100: Nutrients get() = recipePer100.scale(1.0 / yield)
        /** Whether the plate weight is an estimate from a cooking yield. */
        val estimated: Boolean get() = yield != 1.0
        fun cooked(m: Cooking.Method) = if (kind != null && this.method != null) copy(method = m) else this
    }

    data class Split(val parts: List<Part>, val rest: List<Ingredient>) {
        val restTotal: Nutrients get() = Nutrients.sum(rest.map { it.per100.scale(it.grams / 100.0) })
        val restGrams: Double get() = rest.sumOf { it.grams }
    }

    // Things you serve and spoon out on their own.
    private val separate = Regex(
        "(?i)\\b(rice|pilau|pilaf|bulgur|bulgar|pasta|spaghetti|penne|fusilli|macaroni|tagliatelle|linguine|noodles?|couscous|quinoa|" +
        "potato(es)?|mash|chips|wedges|roasties|jacket|naan|pitta|pita|flatbreads?|tortillas?|wraps?|bread|rolls?|baguette|yorkshire puddings?|" +
        "meatballs?|k[oö]fte|kofta|sausages?|burgers?|chicken (breast|thighs?|drumsticks?|legs?|wings?)|fillets?|steaks?|chops?|salmon|cod|haddock|" +
        "fish fingers|eggs?|salad|broccoli|peas|green beans|carrots|sweetcorn|corn on the cob)\\b")
    // Words that mean it's part of the sauce or flavouring, even if a "separate" word appears ("rice vinegar", "potato starch").
    private val notSeparate = Regex(
        "(?i)\\b(vinegar|flour|starch|wine|stock|paste|powder|oil|milk|syrup|crumbs|breadcrumbs|noodle soup|egg wash|egg yolks?|egg whites?|" +
        "cream|sauce|seasoning|cube)\\b")

    fun isSeparate(name: String) = separate.containsMatchIn(name) && !notSeparate.containsMatchIn(name)

    private val dryStarch = setOf(Cooking.Kind.RICE, Cooking.Kind.BROWN_RICE, Cooking.Kind.PASTA, Cooking.Kind.COUSCOUS, Cooking.Kind.QUINOA, Cooking.Kind.PULSES)

    /**
     * How a part was cooked, as a starting point, or null when its weight doesn't change: it went in cooked (named so,
     * or a starch already at cooked calories, under 250 kcal per 100 g) or it isn't a food that's cooked (bread, salad).
     */
    fun startingMethod(name: String, per100: Nutrients): Cooking.Method? {
        val k = Cooking.kind(name) ?: return null
        if (Cooking.labelBasis(name, k) == Cooking.Basis.COOKED) return null
        if (k in dryStarch && per100.kcal < 250) return null
        return Cooking.usual(k)
    }

    private fun noun(name: String): String {
        val n = name.lowercase(Locale.UK)
        separate.find(n)?.value?.let { return it }
        return n
    }

    fun split(items: List<Ingredient>): Split {
        val (sep, rest) = items.filter { it.grams > 0 }.partition { isSeparate(it.name) }
        return Split(sep.map { i ->
            val m = startingMethod(i.name, i.per100)
            Part(i.name, i.grams, i.per100, if (m != null) Cooking.kind(i.name) else null, m, noun(i.name))
        }, rest)
    }

    /** Worth asking: at least one part on its own, and there's more than one thing in the dish. */
    fun worthAsking(s: Split) = s.parts.isNotEmpty() && (s.parts.size + s.rest.size) >= 2

    /** One portion's share of each part, as a starting amount. */
    fun defaultGrams(p: Part, portions: Int) = p.servedTotalG / portions.coerceAtLeast(1)

    /** What you had: each part by its grams, plus [restPortions] of the [portions] for everything else. */
    fun eaten(s: Split, gramsByPart: List<Double>, restPortions: Double, portions: Int): Nutrients {
        val parts = Nutrients.sum(s.parts.mapIndexed { i, p -> p.servedPer100.scale((gramsByPart.getOrNull(i) ?: 0.0).coerceAtLeast(0.0) / 100.0) })
        return parts + s.restTotal.scale(restPortions.coerceAtLeast(0.0) / portions.coerceAtLeast(1))
    }

    /** Grams on the plate (raw weight for the rest of the dish; close enough for a label). */
    fun eatenGrams(s: Split, gramsByPart: List<Double>, restPortions: Double, portions: Int) =
        gramsByPart.sumOf { it.coerceAtLeast(0.0) } + s.restGrams * restPortions.coerceAtLeast(0.0) / portions.coerceAtLeast(1)
}
