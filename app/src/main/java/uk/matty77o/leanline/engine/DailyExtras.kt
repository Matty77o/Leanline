package uk.matty77o.leanline.engine

/**
 * Caffeine, alcohol units and 5 A Day, worked out from what's logged. Only NHS/EFSA figures, never made up:
 * - Caffeine (NHS): instant coffee 100 mg a cup (filter and coffee-shop coffee can be more), tea 75 mg a cup,
 *   cola 40 mg a can (330 ml), energy drink 80 mg per 250 ml, plain dark chocolate under 25 mg per 50 g, milk chocolate
 *   under 10 mg per 50 g. Guide: EFSA up to 400 mg a day for adults (200 mg in pregnancy).
 * - Alcohol (NHS): units = ml × ABV% ÷ 1000. ABV from the name ("4.8%") or the NHS example strengths: wine 12%,
 *   spirits 40%, lager/beer/cider 5%, alcopop 4.6%. Guide: no more than 14 units a week, spread over 3+ days.
 * - 5 A Day (NHS): 80 g fruit or veg is a portion; 30 g dried fruit; juice and smoothies count at most once a day;
 *   beans and pulses at most once a day; potatoes, yams, cassava and plantain don't count.
 */
object DailyExtras {
    const val CAFFEINE_GUIDE_MG = 400.0
    const val ALCOHOL_WEEK_UNITS = 14.0

    data class Item(val name: String, val grams: Double, val isLiquid: Boolean = true)

    private fun has(n: String, vararg w: String) = w.any { Regex("\\b$it").containsMatchIn(n) }

    // ---------- caffeine ----------
    /** Caffeine in mg for one logged item, and whether it's a "probably more" minimum. Null if none. */
    fun caffeineMg(i: Item): Pair<Double, Boolean>? {
        val n = i.name.lowercase()
        if (has(n, "decaf", "caffeine free", "caffeine-free", "zero caffeine")) return null
        val cups = (i.grams / 250.0).coerceAtLeast(1.0)
        return when {
            has(n, "energy drink", "red bull", "monster", "relentless", "rockstar", "prime energy", "boost energy") -> i.grams / 250.0 * 80.0 to false
            has(n, "cola", "coke", "pepsi", "dr pepper") && !has(n, "cola bottle") -> i.grams / 330.0 * 40.0 to false
            has(n, "coffee", "latte", "cappuccino", "americano", "espresso", "flat white", "mocha", "macchiato") && !has(n, "coffee cake", "walnut") ->
                cups * 100.0 to !has(n, "instant")
            has(n, "tea") && !has(n, "herbal", "peppermint", "camomile", "chamomile", "rooibos", "fruit tea", "teacake", "tea cake") -> cups * 75.0 to false
            has(n, "dark chocolate", "plain chocolate") -> i.grams / 50.0 * 25.0 to false
            has(n, "chocolate") && !has(n, "white chocolate") && !i.isLiquid -> i.grams / 50.0 * 10.0 to false
            else -> null
        }
    }

    // ---------- alcohol ----------
    private val ABV_IN_NAME = Regex("(\\d{1,2}(?:\\.\\d)?)\\s?%")

    /** Units for one logged drink (grams taken as ml), or null if it isn't alcohol. */
    fun units(i: Item): Double? {
        val n = i.name.lowercase()
        if (has(n, "alcohol free", "alcohol-free", "0.0", "non alcoholic", "non-alcoholic", "low alcohol 0", "zero alcohol")) return null
        val abv = ABV_IN_NAME.find(n)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it in 0.6..70.0 } ?: when {
            has(n, "wine", "prosecco", "champagne", "rosé", "rose wine", "cava") && !has(n, "vinegar", "gum") -> 12.0
            has(n, "vodka", "gin", "whisky", "whiskey", "rum", "brandy", "tequila", "spirit", "shot") && !has(n, "ginger", "rum and raisin", "gingerbread") -> 40.0
            has(n, "alcopop", "smirnoff ice", "wkd", "bacardi breezer") -> 4.6
            has(n, "lager", "beer", "cider", "ale", "stout", "ipa", "pilsner") && !has(n, "ginger beer", "root beer", "beer battered", "ale battered") -> 5.0
            else -> return null
        }
        return i.grams * abv / 1000.0
    }

    // ---------- 5 A Day ----------
    private val FRUIT = listOf("apple", "banana", "pear", "orange", "satsuma", "clementine", "mandarin", "grape", "strawberr", "raspberr", "blueberr",
        "blackberr", "cherr", "plum", "peach", "nectarine", "apricot", "mango", "pineapple", "melon", "watermelon", "kiwi", "grapefruit", "pomegranate",
        "fig", "lemon", "lime", "papaya", "berries", "fruit salad", "rhubarb")
    private val VEG = listOf("carrot", "broccoli", "spinach", "pea", "peas", "sweetcorn", "corn on the cob", "tomato", "cucumber", "lettuce", "salad",
        "pepper", "onion", "mushroom", "courgette", "aubergine", "cabbage", "cauliflower", "kale", "leek", "parsnip", "swede", "turnip", "beetroot",
        "celery", "asparagus", "green bean", "runner bean", "sprout", "pak choi", "rocket", "butternut", "squash", "pumpkin", "okra", "radish",
        "mixed veg", "vegetable", "veg")
    private val PULSES = listOf("baked bean", "kidney bean", "chickpea", "lentil", "butter bean", "cannellini", "haricot", "black bean", "borlotti", "pinto")
    private val DRIED = listOf("raisin", "sultana", "currant", "prune", "dried apricot", "dried fig", "dates", "dried mango", "dried fruit")
    /** Things with fruit or veg words that aren't fruit or veg portions. */
    private val NOT = listOf("potato", "chips", "crisps", "jam", "marmalade", "flavour", "cake", "biscuit", "yoghurt", "yogurt", "sweets", "ketchup",
        "sauce", "pie", "crumble", "tart", "muffin", "bar", "squash drink", "cordial", "ice cream", "chocolate", "sweet potato", "yam", "cassava",
        "plantain", "pepperoni", "peppercorn", "onion ring", "bhaji", "pakora", "pastry", "cereal", "flapjack", "candy", "gum", "drink", "wine", "cider")

    enum class Kind { FRESH, DRIED, JUICE, PULSES }

    fun kind(i: Item): Kind? {
        val n = i.name.lowercase()
        if (has(n, "juice", "smoothie") && !has(n, "drink", "squash", "cordial", "from concentrate drink")) return Kind.JUICE
        if (NOT.any { has(n, it) }) return null
        return when {
            PULSES.any { has(n, it) } -> Kind.PULSES
            DRIED.any { has(n, it) } -> Kind.DRIED
            FRUIT.any { has(n, it) } || VEG.any { has(n, it) } -> Kind.FRESH
            else -> null
        }
    }

    /** Portions of 5 A Day from a day's items, with the NHS caps on juice and pulses. */
    fun fiveADay(items: List<Item>): Double {
        var fresh = 0.0; var dried = 0.0; var juice = false; var pulses = false
        items.forEach { i ->
            when (kind(i)) {
                Kind.FRESH -> fresh += i.grams / 80.0
                Kind.DRIED -> dried += i.grams / 30.0
                Kind.JUICE -> if (i.grams >= 50) juice = true
                Kind.PULSES -> if (i.grams >= 40) pulses = true
                null -> {}
            }
        }
        return fresh + dried + (if (juice) 1.0 else 0.0) + (if (pulses) 1.0 else 0.0)
    }

    data class Day(val caffeineMg: Double, val caffeineAtLeast: Boolean, val units: Double, val fiveADay: Double)
    fun day(items: List<Item>): Day {
        val caf = items.mapNotNull(::caffeineMg)
        return Day(caf.sumOf { it.first }, caf.any { it.second }, items.mapNotNull(::units).sum(), fiveADay(items))
    }
}
