package uk.matty77o.leanline.engine

import java.util.Locale

/**
 * Drinks and other pourable foods are measured in ml, not grams.
 *
 * A food is a liquid when its pack says so (sold in ml or litres), or when its name obviously is one: coffee and milk,
 * Irn Bru, orange juice, a pint of lager. Nutrition from UK food data (CoFID) is always per 100 g, so for those a
 * measured ml is turned into grams using the drink's density (milk is a little heavier than water, spirits lighter)
 * before the calories are worked out. Pack labels for drinks are per 100 ml already, so those need no conversion.
 */
object Liquids {
    // Words that make something a drink or pourable, unless it's clearly a solid ("milk chocolate", "juice bar").
    private val drink = Regex("(?i)\\b(water|sparkling|still|milk|semi[- ]?skimmed|skimmed|oat ?milk|soya ?milk|almond ?milk|milkshake|shake|" +
        "juice|smoothie|squash|cordial|lemonade|cola|coke|pepsi|irn[- ]?bru|fanta|sprite|tango|dr pepper|lucozade|ribena|vimto|7up|" +
        "fizzy|soda|tonic|energy drink|red bull|monster energy|relentless|iced tea|kombucha|kefir drink|yogh?urt drink|" +
        "tea|coffee|latte|cappuccino|americano|espresso|flat white|mocha|macchiato|frappe|hot chocolate|cocoa drink|horlicks|ovaltine|" +
        "beer|lager|ale|stout|bitter|cider|wine|prosecco|champagne|spirit|vodka|gin|whisky|whiskey|rum|brandy|tequila|liqueur|baileys|" +
        "alcopop|wkd|smirnoff ice|cocktail|mocktail|protein shake|meal replacement shake|broth|stock|consomm[eé]|soup|gravy|cream|" +
        "single cream|double cream|custard)\\b")
    private val solid = Regex("(?i)\\b(chocolate bar|milk chocolate|chocolates?|biscuits?|cake|bar|powder|granules|beans|crisps|sweets|" +
        "lolly|lollies|ice cream|gummies|jelly|cheese|butter|bread|cereal|flakes|cornflakes|porridge|tablet|tablets|capsules?|" +
        "teabags?|tea bags?|ground coffee|instant coffee|coffee beans|cubes?|granola|muffin|scone|pudding mix|crumble|toffee|fudge|" +
        "creams|crackers|loaf|cookies?|munch|cake|sandwich|wrap|pie|pasty|roll)\\b")

    /** True when the name on its own clearly says it's something you drink or pour. */
    private val alwaysDrink = Regex("(?i)\\b(hot chocolate|chocolate milk|milkshake|coffee and milk|tea and milk|milk and)\\b")

    fun looksLiquid(name: String): Boolean {
        val n = name.lowercase(Locale.UK)
        if (alwaysDrink.containsMatchIn(n)) return true
        return drink.containsMatchIn(n) && !solid.containsMatchIn(n)
    }

    /** Whether to measure this food in ml: the pack says so, or the name obviously is a drink. */
    fun isLiquid(name: String, packSaysLiquid: Boolean): Boolean = packSaysLiquid || looksLiquid(name)

    /** Grams in one ml, for turning a measured ml into grams when nutrition is per 100 g. */
    fun density(name: String): Double {
        val n = name.lowercase(Locale.UK)
        return when {
            Regex("\\b(vodka|gin|whisky|whiskey|rum|brandy|tequila|spirit)\\b").containsMatchIn(n) -> 0.95
            Regex("\\b(double cream|syrup|custard|meal replacement)\\b").containsMatchIn(n) -> 1.05
            Regex("\\b(milkshake|smoothie|juice|shake)\\b").containsMatchIn(n) -> 1.04
            Regex("\\b(milk|kefir|yogh?urt drink)\\b").containsMatchIn(n) -> 1.03
            Regex("\\b(cola|coke|pepsi|irn[- ]?bru|fanta|lemonade|soda|fizzy|energy drink|squash|cordial|lucozade|tonic)\\b").containsMatchIn(n) -> 1.04
            Regex("\\b(soup|broth|gravy)\\b").containsMatchIn(n) -> 1.03
            Regex("\\b(wine|prosecco|champagne)\\b").containsMatchIn(n) -> 0.99
            Regex("\\b(beer|lager|ale|stout|bitter|cider)\\b").containsMatchIn(n) -> 1.01
            Regex("\\b(single cream|cream)\\b").containsMatchIn(n) -> 1.01
            else -> 1.0
        }
    }

    /**
     * Grams to use for the nutrition maths when you've measured [ml].
     * [per100ml] is true when the food's nutrition is already per 100 ml (drinks labels), false when per 100 g (UK food data).
     */
    fun gramsFor(ml: Double, name: String, per100ml: Boolean): Double = if (per100ml) ml else ml * density(name)
}
