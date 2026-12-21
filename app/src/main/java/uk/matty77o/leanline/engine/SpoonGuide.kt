package uk.matty77o.leanline.engine

/**
 * Spoons to grams. UK spoons: teaspoon 5 ml, dessertspoon 10 ml, tablespoon 15 ml (3 teaspoons), all level.
 * Level-teaspoon weights are from a published baker's conversion table (Cotswold Flour), matching USDA values
 * (granulated sugar 4.2 g). Heaped weights are only given where a published figure exists (heaped teaspoon of
 * sugar about 7.5 g; heaped tablespoons from simetric.co.uk's UK kitchen tables); otherwise heaped says "weigh it".
 */
object SpoonGuide {
    enum class Spoon(val label: String, val tsp: Double) { TSP("Teaspoon", 1.0), DSP("Dessertspoon", 2.0), TBSP("Tablespoon", 3.0) }

    data class Ingredient(val name: String, val levelTsp: Double, val heapedTsp: Double? = null, val heapedTbsp: Double? = null)

    val ALL = listOf(
        Ingredient("Sugar (granulated)", 4.2, heapedTsp = 7.5),
        Ingredient("Caster sugar", 4.7, heapedTbsp = 21.0),
        Ingredient("Brown sugar", 4.5),
        Ingredient("Icing sugar", 2.4),
        Ingredient("Plain or self-raising flour", 2.6, heapedTbsp = 28.0),
        Ingredient("Cornflour", 2.5, heapedTbsp = 14.0),
        Ingredient("Cocoa powder", 2.6),
        Ingredient("Salt", 6.0),
        Ingredient("Baking powder", 4.8),
        Ingredient("Dried yeast", 2.8),
        Ingredient("Honey", 7.1),
        Ingredient("Oil (olive or sunflower)", 4.5),
        Ingredient("Butter", 5.0, heapedTbsp = 35.0),
        Ingredient("Water, milk or squash", 5.0)
    )

    /** Grams for [n] spoons. Null for heaped when there's no published figure for that ingredient and spoon. */
    fun grams(i: Ingredient, spoon: Spoon, n: Double, heaped: Boolean): Double? = if (!heaped) i.levelTsp * spoon.tsp * n else when (spoon) {
        Spoon.TSP -> i.heapedTsp?.times(n)
        Spoon.TBSP -> i.heapedTbsp?.times(n)
        Spoon.DSP -> null
    }
}
