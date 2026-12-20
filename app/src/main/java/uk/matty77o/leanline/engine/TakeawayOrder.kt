package uk.matty77o.leanline.engine

/**
 * Takeaway orders with no calories on the menu: reads the order lines ("1 Spicy Hot One Pizza, 12"  £11.50") and
 * suggests what to look up in UK food data plus a typical portion weight. The weight is an assumption that's always
 * shown so it can be changed; the nutrition comes from UK food data (CoFID), never made up.
 */
object TakeawayOrder {
    data class Line(val qty: Int, val name: String)
    data class Guess(val search: String, val gramsEach: Double?, val note: String)

    private val SKIP = Regex("""(?i)\b(total|subtotal|delivery|service|fee|discount|tip|order no|order number|paid|vat|bag|charge|receipt|help|privacy|imprint|courier|address|card|cash|change)\b""")
    private val PRICE = Regex("""£\s?\d+[.,]\d{2}""")
    // Delivery addresses ("37 Example Drive, Town, AB1 2CD") look like "37 × something", so they're left out.
    private val POSTCODE = Regex("""\b[A-Z]{1,2}\d[A-Z\d]?\s*\d[A-Z]{2}\b""")
    private val STREET = Regex("""(?i)\b(street|st|road|rd|drive|dr|avenue|ave|lane|ln|close|crescent|way|place|terrace|court|gardens|grove|park|square|view|hill|row)\b,""")
    private val LINE = Regex("""^\s*(\d{1,2})\s*[x×]?\s+(.+?)\s*$""", RegexOption.IGNORE_CASE)

    /** The items on an order or receipt (text read from a screenshot). Lines without a price or quantity are ignored. */
    fun parse(text: String): List<Line> {
        val out = mutableListOf<Line>()
        text.lines().map { it.replace('\t', ' ').replace(Regex("""\s+"""), " ").trim() }.filter { it.isNotEmpty() }.forEach { raw ->
            if (SKIP.containsMatchIn(raw) || POSTCODE.containsMatchIn(raw) || STREET.containsMatchIn(raw) && !PRICE.containsMatchIn(raw)) return@forEach
            val hasPrice = PRICE.containsMatchIn(raw)
            val noPrice = raw.replace(PRICE, "").trim()
            val m = LINE.find(noPrice)
            val (qty, name) = when {
                m != null && (hasPrice || m.groupValues[2].length >= 4) -> m.groupValues[1].toInt() to m.groupValues[2]
                hasPrice && noPrice.length >= 4 && noPrice.any { it.isLetter() } -> 1 to noPrice
                else -> return@forEach
            }
            if (qty !in 1..20 || name.count { it.isLetter() } < 3 || Regex("""^\d""").containsMatchIn(name)) return@forEach
            out += Line(qty, name.trim().trimEnd(',', '.'))
        }
        return out.groupBy { it.name.lowercase() }.map { (_, g) -> g.first().copy(qty = g.sumOf { it.qty }) }
    }

    // Typical takeaway pizza weights by size (whole pizza). An assumption: shown and editable.
    private val PIZZA = mapOf(7 to 300.0, 8 to 380.0, 9 to 450.0, 10 to 550.0, 11 to 650.0, 12 to 750.0, 13 to 850.0, 14 to 1000.0, 15 to 1150.0, 16 to 1300.0, 18 to 1650.0)
    private val MEAT = Regex("""(?i)pepperoni|beef|chicken|ham|sausage|meat|kebab|doner|bacon|salami|mince|lamb|spicy hot|meat feast|bbq""")

    /** What to look up and a typical portion for one order line, using the dish's description if there is one. */
    fun guess(name: String, description: String? = null): Guess {
        val n = name.lowercase(); val all = (name + " " + description.orEmpty()).lowercase()
        val inches = Regex("""(\d{1,2})\s*(?:"|”|''|inch|in\b)""").find(name + " " + description.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
        return when {
            n.contains("pizza") -> {
                val g = inches?.let { i -> PIZZA[i] ?: PIZZA.minByOrNull { kotlin.math.abs(it.key - i) }!!.value }
                Guess(when { Regex("""(?i)tuna|fish|prawn|anchov""").containsMatchIn(all) -> "pizza fish topped"; MEAT.containsMatchIn(all) -> "pizza meat topped"; else -> "pizza cheese and tomato" },
                    g, if (g != null) "Typical weight of a whole $inches\" takeaway pizza (assumed). Change it if you didn't eat it all." else "Pick a size or type how much you had.")
            }
            Regex("""yaprak|dolma|dolmades|sarma|vine leaves|stuffed vine""").containsMatchIn(all) ->
                Guess("vine leaves stuffed with rice", 180.0, "Typical starter portion, about 6 pieces (assumed).")
            Regex("""shish|şiş""").containsMatchIn(n) -> Guess("shish kebab meat only", 200.0, "Typical portion of meat (assumed). Add bread, rice or salad separately.")
            Regex("""doner|döner""").containsMatchIn(n) -> Guess("lamb", 200.0, "Doner isn't in UK food data, so this is matched to lamb: check it or type a better match.")
            Regex("""\bchips|fries""").containsMatchIn(n) -> Guess("potato chips takeaway", when { n.contains("large") -> 300.0; n.contains("small") -> 150.0; else -> 200.0 }, "Typical portion (assumed).")
            Regex("""naan""").containsMatchIn(n) -> Guess("naan", 130.0, "One naan (assumed).")
            Regex("""falafel""").containsMatchIn(n) -> Guess("falafel", 120.0, "About 4 pieces (assumed).")
            Regex("""spring roll""").containsMatchIn(n) -> Guess("spring rolls takeaway", 120.0, "About 2 rolls (assumed).")
            Regex("""garlic bread""").containsMatchIn(n) -> Guess("garlic bread", 100.0, "Typical portion (assumed).")
            Regex("""rice""").containsMatchIn(n) -> Guess("rice", 250.0, "Typical portion (assumed).")
            Regex("""coke|cola|pepsi|fanta|sprite|tango|irn.?bru|lemonade|7.?up""").containsMatchIn(n) -> Guess("cola", 330.0, "One can (assumed). Diet or zero? Pick that instead.")
            else -> Guess(n.replace(Regex("""\(.*?\)|\d+\s*(?:"|”|inch)"""), "").replace(Regex("""[^a-z ]"""), " ").replace(Regex("""\s+"""), " ").trim(), null,
                "Type how much you had (in grams), or a better match.")
        }
    }
}
