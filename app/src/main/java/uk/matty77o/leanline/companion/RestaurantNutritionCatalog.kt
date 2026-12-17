package uk.matty77o.leanline.companion

/**
 * Curated exact menu nutrition transcribed from the restaurants' own UK documents.
 * No fuzzy dish-to-dish substitutions are permitted. A restaurant brand and an exact
 * menu-name alias must both be visible in the scanned page.
 */
data class OfficialMenuNutrition(
    val restaurant: String,
    val item: String,
    val variant: String,
    val serving: String,
    val kcal: Double,
    val carbs: Double,
    val protein: Double,
    val fat: Double,
    val fibre: Double?,
    val perSlice: ServingNutrition? = null,
    val sourceTitle: String,
    val sourceDate: String,
    val sourceUrl: String
)

data class ServingNutrition(
    val serving: String,
    val kcal: Double,
    val carbs: Double,
    val protein: Double,
    val fat: Double,
    val fibre: Double?
)

object RestaurantNutritionCatalog {
    private const val KFC_URL = "https://brand-uk.assets.kfc.co.uk/nutrition-allergens.pdf"
    private const val DOMINOS_URL = "https://dominos.a.bigcontent.io/v1/static/nutrition_pizzas?v=412227"

    // KFC UK & Ireland Allergen & Nutrition Information, March 2026 V2.
    private val kfc = listOf(
        kfcEntry("Fillet Burger", 463, 43.0, 28.8, 18.7),
        kfcEntry("Zinger Burger", 468, 43.0, 23.0, 22.0),
        kfcEntry("Fillet Tower Burger", 604, 55.5, 32.1, 27.0),
        kfcEntry("BBQ Fillet Tower Burger", 612, 57.0, 32.1, 27.2),
        kfcEntry("Zinger Supercharger Tower Burger", 652, 53.5, 26.2, 35.9),
        kfcEntry("Zinger Stacker Burger", 831, 62.0, 47.0, 43.0),
        kfcEntry("Mini Fillet Burger", 277, 28.0, 18.0, 10.0),
        kfcEntry("Kids Mini Fillet Burger", 258, 28.0, 18.0, 7.0),
        kfcEntry("Pickle Burger", 541, 48.0, 29.4, 24.8),
        kfcEntry("Original Recipe Chicken Fillet Roll", 662, 78.7, 28.6, 24.5),
        kfcEntry("Zinger Fillet Roll", 751, 91.0, 23.0, 36.0),
        kfcEntry("Kentucky Mayo Twister", 520, 46.1, 28.4, 24.0),
        kfcEntry("Sweet Chilli Twister", 492, 53.1, 28.7, 17.6)
    )

    // Domino's UK Nutrition Information Guide, correct as of 13 April 2026.
    // The guide gives both whole-pizza and per-slice values; crust and size are kept explicit.
    private val dominos = listOf(
        domino("Pepperoni Passion", "Large · Classic Crust", "Large whole pizza", 2642, 264.2, 122.3, 121.5, 15.4, 264, 26.4, 12.2, 12.2, 1.5),
        domino("Pepperoni Passion", "Medium · Classic Crust", "Medium whole pizza", 1988, 201.6, 82.2, 94.6, 12.4, 249, 25.2, 10.3, 11.8, 1.6),
        domino("Pepperoni Passion", "Small · Classic Crust", "Small whole pizza", 1205, 111.1, 57.8, 58.7, 8.4, 201, 18.5, 9.6, 9.8, 1.4),
        domino("Pepperoni Passion", "Personal · Classic Crust", "Personal whole pizza", 788, 97.6, 28.0, 31.8, 4.4, 197, 24.4, 7.0, 8.0, 1.1),
        domino("Mighty Meaty", "Large · Classic Crust", "Large whole pizza", 2471, 270.2, 123.4, 99.9, 17.7, 247, 27.0, 12.3, 10.0, 1.8),
        domino("Mighty Meaty", "Medium · Classic Crust", "Medium whole pizza", 1860, 206.0, 83.2, 77.8, 14.2, 233, 25.8, 10.4, 9.7, 1.8),
        domino("Mighty Meaty", "Small · Classic Crust", "Small whole pizza", 1104, 114.3, 58.8, 45.9, 9.6, 184, 19.1, 9.8, 7.7, 1.6),
        domino("Mighty Meaty", "Personal · Classic Crust", "Personal whole pizza", 728, 99.3, 27.6, 24.5, 5.0, 182, 24.8, 6.9, 6.1, 1.3),
        domino("New Yorker", "Large · Classic Crust", "Large whole pizza", 2380, 263.4, 112.5, 97.0, 16.2, 238, 26.3, 11.3, 9.7, 1.6),
        domino("New Yorker", "Medium · Classic Crust", "Medium whole pizza", 1791, 200.9, 75.2, 75.9, 13.1, 224, 25.1, 9.4, 9.5, 1.6)
    )

    val entries: List<OfficialMenuNutrition> = kfc + dominos

    fun match(lines: List<String>): List<OfficialMenuNutrition> {
        if (lines.isEmpty()) return emptyList()
        val normalizedLines = lines.map(::normalize)
        val page = normalizedLines.joinToString(" ")
        val restaurant = when {
            page.contains("kfc") || page.contains("kentucky fried chicken") -> "KFC"
            page.contains("domino s") || page.contains("dominos") -> "Domino's"
            else -> return emptyList()
        }
        val restaurantEntries = entries.filter { it.restaurant == restaurant }
        // Prefer a complete menu-name line. This prevents "Kids Mini Fillet Burger"
        // from also matching the shorter "Mini Fillet Burger" entry.
        val exactMatches = restaurantEntries.filter { entry ->
            entry.itemAliases().any { alias -> normalizedLines.any { it == normalize(alias) } }
        }
        val candidates = if (exactMatches.isNotEmpty()) exactMatches else {
            val contained = restaurantEntries.filter { entry ->
                entry.itemAliases().any { alias ->
                    val key = normalize(alias)
                    normalizedLines.any { it.contains(key) }
                }
            }
            val longestMatch = contained.maxOfOrNull { entry ->
                entry.itemAliases().maxOfOrNull { normalize(it).length } ?: 0
            } ?: 0
            contained.filter { entry ->
                entry.itemAliases().any { normalize(it).length == longestMatch }
            }
        }
        return candidates.distinctBy { it.restaurant + "|" + it.item + "|" + it.variant }
    }

    private fun OfficialMenuNutrition.itemAliases(): List<String> = listOf(item)

    private fun normalize(value: String): String =
        value.lowercase()
            .replace("®", "").replace("™", "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim().replace(Regex("\\s+"), " ")

    private fun kfcEntry(name: String, kcal: Number, carbs: Number, protein: Number, fat: Number) = OfficialMenuNutrition(
        restaurant = "KFC", item = name, variant = "Standard serving", serving = "1 menu item",
        kcal = kcal.toDouble(), carbs = carbs.toDouble(), protein = protein.toDouble(), fat = fat.toDouble(), fibre = null,
        sourceTitle = "KFC UK & Ireland Allergen & Nutrition Information",
        sourceDate = "March 2026 V2", sourceUrl = KFC_URL
    )

    private fun domino(name: String, variant: String, serving: String,
        kcal: Number, carbs: Number, protein: Number, fat: Number, fibre: Number,
        sliceKcal: Number, sliceCarbs: Number, sliceProtein: Number, sliceFat: Number, sliceFibre: Number) =
        OfficialMenuNutrition(
            restaurant = "Domino's", item = name, variant = variant, serving = serving,
            kcal = kcal.toDouble(), carbs = carbs.toDouble(), protein = protein.toDouble(), fat = fat.toDouble(), fibre = fibre.toDouble(),
            perSlice = ServingNutrition("1 slice", sliceKcal.toDouble(), sliceCarbs.toDouble(), sliceProtein.toDouble(), sliceFat.toDouble(), sliceFibre.toDouble()),
            sourceTitle = "Domino's UK Nutrition Information Guide",
            sourceDate = "13 April 2026", sourceUrl = DOMINOS_URL
        )
}
