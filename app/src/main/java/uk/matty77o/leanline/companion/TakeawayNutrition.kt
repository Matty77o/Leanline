package uk.matty77o.leanline.companion

/** Converts per-100g reference nutrition to a user-entered portion; never guesses serving weight. */
data class PortionNutrition(
    val grams: Double,
    val kcal: Double,
    val carbs: Double,
    val protein: Double,
    val fat: Double,
    val fibre: Double?
        RestaurantNutritionSource("Burger King", "Burger King UK nutrition explorer",
            "https://www.burgerking.co.uk/nutrition-explorer", "Official Burger King UK nutrition information"),
        RestaurantNutritionSource("Dominos", "Dominos UK allergens and nutrition",
            "https://corporate.dominos.co.uk/about-us/our-food/allergens-and-nutrition", "Official Dominos UK nutrition information")
)

object TakeawayNutrition {
    fun portion(grams: Double, kcalPer100g: Double, carbsPer100g: Double, proteinPer100g: Double,
        fatPer100g: Double, fibrePer100g: Double?): PortionNutrition? {
        if (!grams.isFinite() || grams <= 0.0 || grams > 3000.0) return null
        val values = listOf(kcalPer100g, carbsPer100g, proteinPer100g, fatPer100g)
        if (values.any { !it.isFinite() || it < 0.0 }) return null
        if (fibrePer100g != null && (!fibrePer100g.isFinite() || fibrePer100g < 0.0)) return null
        val factor = grams / 100.0
        return PortionNutrition(grams, kcalPer100g * factor, carbsPer100g * factor,
            proteinPer100g * factor, fatPer100g * factor, fibrePer100g?.times(factor))
    }
}

/** Official UK nutrition references; links open the restaurant's own published document. */
data class RestaurantNutritionSource(val brand: String, val title: String, val url: String, val checkedLabel: String)

object RestaurantNutritionSources {
    val sources = listOf(
        RestaurantNutritionSource("KFC", "KFC UK allergen and nutrition information (March 2026)",
            "https://brand-uk.assets.kfc.co.uk/nutrition-allergens.pdf", "Official KFC UK document · March 2026"),
        RestaurantNutritionSource("McDonald's", "McDonald's UK nutrition and allergen information",
            "https://www.mcdonalds.com/content/dam/sites/uk/nfl/pdf/nutrition/allergen-booklet-12012025.pdf",
            "Official McDonald's UK document · January 2025; check for newer figures")
    )

    fun forMenuText(text: String): List<RestaurantNutritionSource> {
        val value = text.lowercase()
        return sources.filter { source ->
            when (source.brand) {
                "KFC" -> value.contains("kfc")
                "McDonald's" -> value.contains("mcdonald") || value.contains("mcdonald's")
                "Burger King" -> value.contains("burger king") || value.contains("whopper")
                "Dominos" -> value.contains("domino")
                else -> false
            }
        }
    }
}
