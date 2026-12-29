package uk.matty77o.leanline.engine

import java.util.Locale

/**
 * Turning lines read from a shopping receipt into things Lemy can look up.
 * It never makes up nutrition: each line is matched to a food you've saved or to UK food data (CoFID), and you check
 * every match before anything goes into What have I got. Lines that don't match are left for you to add yourself.
 */
object ReceiptMatch {
    private val notFood = Regex("(?i)\\b(carrier|bag for life|bags?|discount|saving|savings|nectar|clubcard|deposit|coupon|voucher|total|subtotal|change|cash|card|balance|vat|price cut|multibuy|promotion)\\b")
    private val sizes = Regex("(?i)\\b\\d+(\\.\\d+)?\\s*(g|kg|ml|l|ltr|cl|pt|pints?|pk|pack|x)\\b|\\b\\d+\\b|\\bx\\d+\\b")
    private val filler = setOf("the", "and", "with", "of", "in", "a", "tsco", "tesco", "sainsburys", "sainsbury", "asda", "aldi", "lidl", "morrisons",
        "coop", "co-op", "waitrose", "m&s", "iceland", "ocado", "finest", "taste", "difference", "essential", "everyday", "value", "own", "brand")

    fun isFood(name: String) = name.isNotBlank() && !notFood.containsMatchIn(name)

    /** Lower case, without sizes, counts, shop names or punctuation. */
    fun clean(name: String): String = name.lowercase(Locale.UK).replace(sizes, " ").replace(Regex("[^a-z ]"), " ")
        .split(Regex("\\s+")).filter { it.length > 1 && it !in filler }.joinToString(" ")

    /** Searches to try, most specific first: the whole name, then its last two words, then the last word. */
    fun queries(name: String): List<String> {
        val w = clean(name).split(" ").filter { it.isNotBlank() }
        if (w.isEmpty()) return emptyList()
        return listOfNotNull(w.joinToString(" "), w.takeLast(2).joinToString(" ").takeIf { w.size > 2 }, w.last().takeIf { it.length >= 3 && w.size > 1 }).distinct()
    }

    private val freezer = Regex("(?i)\\b(frozen|ice cream|ice lolly|lollies|oven chips|fish fingers|ice)\\b")
    private val fridge = Regex("(?i)\\b(milk|cheese|cheddar|mozzarella|yogh?urts?|butter|spread|cream|chicken|beef|pork|lamb|mince|ham|bacon|sausages?|fish|salmon|cod|tuna steak|prawns|eggs?|salad|lettuce|spinach|houmous|hummus|coleslaw|juice|smoothie|pate|chorizo|salami|quiche|tofu|kefir)\\b")

    /** Where it probably goes: the freezer, the fridge, or the cupboard (you can change it). */
    fun place(name: String): String = when {
        freezer.containsMatchIn(name) -> "FREEZER"
        fridge.containsMatchIn(name) -> "FRIDGE"
        else -> "CUPBOARD"
    }

    private fun words(s: String) = clean(s).split(" ").filter { it.length >= 3 }.map { it.removeSuffix("es").removeSuffix("s") }.toSet()

    /** A shopping-list item is bought if every word of it is on the receipt line ("milk" matches "semi skimmed milk 2 pints"). */
    fun matchesShopping(receiptName: String, shoppingName: String): Boolean {
        val want = words(shoppingName)
        return want.isNotEmpty() && words(receiptName).containsAll(want)
    }
}
