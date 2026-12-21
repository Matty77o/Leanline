package uk.matty77o.leanline.engine

/**
 * "What have I got" snack swaps: when you fancy something, finds a similar snack you've already got in with less
 * sugar (and fewer carbs), and says roughly how much it's likely to push your sugar up. Information only.
 */
object SnackAdvisor {
    /** A food with nutrition for one normal portion (a bar, a bag, a pot). */
    data class Snack(val name: String, val portionG: Double, val kcal: Double, val carbs: Double, val sugars: Double, val where: String? = null)

    private val KINDS = mapOf(
        "chocolate" to listOf("chocolate", "choc", "freddo", "dairy milk", "kitkat", "kit kat", "twix", "mars", "snickers", "galaxy", "buttons", "aero", "bounty", "maltesers", "wispa", "crunchie", "twirl", "flake", "milky way", "yorkie", "boost", "toffee crisp", "lion bar", "oreo"),
        "crisps" to listOf("crisps", "crisp", "walkers", "pringles", "doritos", "quavers", "wotsits", "monster munch", "hula hoops", "popcorn", "skips", "squares", "mccoys", "kettle", "tortilla", "nachos"),
        "biscuit" to listOf("biscuit", "cookie", "digestive", "hobnob", "rich tea", "bourbon", "custard cream", "jaffa", "shortbread", "wafer", "jammie dodger"),
        "sweets" to listOf("sweets", "haribo", "jelly", "gummy", "fruit pastilles", "starburst", "skittles", "wine gums", "percy pig", "candy", "lolly", "drumstick", "maoam", "sherbet", "fizzy"),
        "cake" to listOf("cake", "muffin", "brownie", "doughnut", "donut", "flapjack", "cupcake", "croissant", "pastry", "cinnamon roll", "bun", "scone", "tart"),
        "ice cream" to listOf("ice cream", "ice lolly", "magnum", "cornetto", "solero", "gelato", "sorbet"),
        "yoghurt" to listOf("yoghurt", "yogurt", "fromage frais", "petit filous", "skyr", "kefir"),
        "drink" to listOf("cola", "coke", "pepsi", "lemonade", "fanta", "sprite", "juice", "energy drink", "monster", "red bull", "lucozade", "squash", "milkshake", "hot chocolate"),
        "fruit" to listOf("apple", "banana", "grapes", "orange", "satsuma", "clementine", "pear", "berries", "strawberries", "raspberries", "blueberries", "melon", "mango", "pineapple", "kiwi"),
        "cereal bar" to listOf("cereal bar", "granola bar", "nakd", "nature valley", "protein bar", "rice cake", "oat bar"),
        "nuts" to listOf("nuts", "peanuts", "almonds", "cashews", "pistachios", "trail mix"),
        "cheese" to listOf("cheese", "babybel", "cheestrings", "dairylea"))

    fun kind(name: String): String? {
        val n = name.lowercase()
        return KINDS.entries.firstOrNull { (_, words) -> words.any { w -> Regex("\\b" + Regex.escape(w) + "s?\\b").containsMatchIn(n) } }?.key
    }

    private val INGREDIENT = Regex("\\b(grated|sliced|thin|cooking|baking|stock|sauce|seasoning|lemon juice|lime juice|ham|flour|oil|mince|fillet|breast)\\b")
    private val SNACK_KINDS = setOf("chocolate", "crisps", "biscuit", "sweets", "cake", "ice cream", "cereal bar", "nuts")

    /** The starting tick for "It's a snack" when adding something: only clear snack foods, never cooking ingredients. */
    fun looksLikeSnack(name: String): Boolean {
        val n = name.lowercase()
        if (INGREDIENT.containsMatchIn(n)) return false
        return kind(n) in SNACK_KINDS
    }

    /** How much a snack is likely to raise sugar, roughly, from its carbs (or your own CGM history if you have it). */
    fun spike(carbs: Double, yourOwnRise: Double? = null): String = when {
        yourOwnRise != null && yourOwnRise >= 3 -> "last times you had this, your sugar went up about ${"%.1f".format(yourOwnRise)} mmol/L, so expect a big rise"
        yourOwnRise != null -> "last times you had this, your sugar went up about ${"%.1f".format(yourOwnRise)} mmol/L"
        carbs >= 30 -> "${carbs.toInt()} g carbs, so it's likely to spike your sugar"
        carbs >= 15 -> "${carbs.toInt()} g carbs, so expect a moderate rise"
        carbs >= 5 -> "${carbs.toInt()} g carbs, a small effect on sugar"
        else -> "hardly any carbs, so very little effect on sugar"
    }

    /**
     * Better options already in: same kind first (chocolate for chocolate), each with clearly less sugar, then any
     * other snack that's much lower. Best first, up to [max].
     */
    fun swaps(wanted: Snack, inStock: List<Snack>, max: Int = 3): List<Snack> {
        val k = kind(wanted.name)
        val lower = inStock.filter { !it.name.equals(wanted.name, true) && it.sugars <= wanted.sugars * 0.75 && it.carbs <= wanted.carbs * 0.9 + 2 }
        val same = lower.filter { k != null && kind(it.name) == k }.sortedBy { it.sugars }
        val other = (lower - same.toSet()).filter { kind(it.name) != null || it.portionG > 0 }.sortedBy { it.sugars }
        return (same + other).take(max)
    }
}
