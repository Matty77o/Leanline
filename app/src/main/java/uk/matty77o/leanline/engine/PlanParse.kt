package uk.matty77o.leanline.engine

import java.time.DayOfWeek

/**
 * Reads a meal plan and/or shopping list exported as text (from a PDF, a web page or a spreadsheet) and works out
 * which lines are days, meals, dishes and shopping items. Never guesses calories; that's done separately.
 */
object PlanParse {
    enum class MealSlot(val label: String) { BREAKFAST("Breakfast"), LUNCH("Lunch"), DINNER("Dinner"), SNACKS("Snacks") }

    data class PlannedDish(val day: DayOfWeek, val slot: MealSlot, val text: String)
    data class ShopItem(val name: String, val qty: Int, val packGrams: Double?, val raw: String)
    data class Result(val dishes: List<PlannedDish>, val shopping: List<ShopItem>, val ignored: List<String>)

    private val DAYS = mapOf(
        "mon" to DayOfWeek.MONDAY, "tue" to DayOfWeek.TUESDAY, "tues" to DayOfWeek.TUESDAY, "wed" to DayOfWeek.WEDNESDAY,
        "thu" to DayOfWeek.THURSDAY, "thur" to DayOfWeek.THURSDAY, "thurs" to DayOfWeek.THURSDAY, "fri" to DayOfWeek.FRIDAY,
        "sat" to DayOfWeek.SATURDAY, "sun" to DayOfWeek.SUNDAY)
    // A day on its own, or followed by a date or a separator: "Monday", "Mon 21 Dec", "Monday - Dinner: Chilli". Not "Sunday roast".
    private val DAY_RE = Regex("""^(mon(?:day)?|tue(?:s|sday)?|wed(?:nesday)?|thu(?:r|rs|rsday)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)\.?(?=\s*$|\s*[:\-–,|]|\s+\d)""", RegexOption.IGNORE_CASE)
    // A meal on its own or followed by a separator: "Dinner", "Lunch: Soup". Not "Tea bags".
    private val MEAL_RE = Regex("""^(breakfast|brekkie|lunch|dinner|tea|supper|evening meal|snacks?)(?=\s*$|\s*[:\-–,|])""", RegexOption.IGNORE_CASE)
    private val SHOP_RE = Regex("""^(shopping( list)?|groceries|grocery list|basket|your order|order summary|items? (ordered|in your order)|to buy)\b""", RegexOption.IGNORE_CASE)
    private val PRICE_RE = Regex("""£\s?\d+(\.\d{2})?""")
    private val QTY_RE = Regex("""^\s*(\d{1,2})\s*(x|×)\s+|\s+(x|×)\s*(\d{1,2})\s*$|^\s*(\d)\s+(?=[A-Za-z])""", RegexOption.IGNORE_CASE)
    private val PACK_RE = Regex("""(\d+(?:\.\d+)?)\s*(kg|g|ml|l|litre|ltr)\b""", RegexOption.IGNORE_CASE)
    private val MULTI_RE = Regex("""(\d{1,2})\s*(x|×)\s*(\d+(?:\.\d+)?)\s*(kg|g|ml|l)\b""", RegexOption.IGNORE_CASE)
    private val NOISE_RE = Regex("""^(total|subtotal|delivery|savings?|nectar|price|qty|quantity|item|description|product|substitut|page \d|week \d|meal plan|£)""", RegexOption.IGNORE_CASE)

    fun slotOf(word: String): MealSlot = when (word.lowercase()) {
        "breakfast", "brekkie" -> MealSlot.BREAKFAST
        "lunch" -> MealSlot.LUNCH
        "snack", "snacks" -> MealSlot.SNACKS
        else -> MealSlot.DINNER     // dinner, tea, supper, evening meal
    }

    /** Pack weight in grams from a product name ("Chicken Breast 640g", "4 x 330ml", "1.5kg"). Liquids count ml as g. */
    fun packGrams(name: String): Double? {
        MULTI_RE.find(name)?.let { m ->
            val n = m.groupValues[1].toDouble(); val v = m.groupValues[3].toDouble()
            return n * v * if (m.groupValues[4].lowercase() in setOf("kg", "l")) 1000 else 1
        }
        val m = PACK_RE.findAll(name).lastOrNull() ?: return null
        val v = m.groupValues[1].toDouble()
        return v * when (m.groupValues[2].lowercase()) { "kg", "l", "litre", "ltr" -> 1000.0; else -> 1.0 }
    }

    private fun clean(s: String) = s.replace(PRICE_RE, "").replace(Regex("""^[\s\u2022•·*\-–—]+"""), "")
        .replace(Regex("""\s+"""), " ").trim().trim(',', ';', '|')

    fun parse(text: String): Result {
        val dishes = mutableListOf<PlannedDish>(); val shop = mutableListOf<ShopItem>(); val ignored = mutableListOf<String>()
        var day: DayOfWeek? = null; var slot: MealSlot? = null; var shopping = false
        val lines = text.lines().flatMap { it.split('\t') }.map { it.trim() }.filter { it.isNotBlank() }
        for (raw in lines) {
            var line = clean(raw)
            if (line.isBlank()) continue
            if (SHOP_RE.containsMatchIn(line) && line.length < 40) { shopping = true; continue }
            // "Monday", "Mon 21 Dec", "Monday - Dinner: Chilli", "Monday, Lunch, Soup"
            DAY_RE.find(line)?.let { m ->
                day = DAYS[m.groupValues[1].lowercase().take(3).let { if (it == "thu") "thu" else it }]; shopping = false; slot = null
                line = line.substring(m.range.last + 1).replace(Regex("""^[\s\d,./:|]*(?:(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*)?[\s\d,./:|\-–]*""", RegexOption.IGNORE_CASE), "").trim()
            }
            if (!shopping) MEAL_RE.find(line)?.let { m ->
                slot = slotOf(m.groupValues[1])
                line = line.substring(m.range.last + 1).trim().trimStart(':', '-', '–', ',', '|', ' ').trim()
            }
            if (line.isBlank()) continue
            if (NOISE_RE.containsMatchIn(line) || line.all { it.isDigit() || it in " .,/:" }) { ignored += raw; continue }
            val looksLikeProduct = PRICE_RE.containsMatchIn(raw) || PACK_RE.containsMatchIn(line)
            when {
                shopping || looksLikeProduct && slot == null || (day == null && slot == null) -> {
                    val q = QTY_RE.find(line)
                    val qty = q?.groupValues?.drop(1)?.firstOrNull { it.toIntOrNull() != null }?.toInt()?.coerceIn(1, 20) ?: 1
                    val name = (q?.let { line.removeRange(it.range) } ?: line).trim()
                    if (name.length >= 3) shop += ShopItem(name, qty, packGrams(name), raw) else ignored += raw
                }
                day != null -> dishes += PlannedDish(day!!, slot ?: MealSlot.DINNER, line.trimStart(':', '-', '–', ' '))
                else -> ignored += raw
            }
        }
        // The same product listed twice (an order and a list) is one item with the quantities added.
        val merged = shop.groupBy { it.name.lowercase() }.values.map { g -> g.first().copy(qty = g.sumOf { it.qty }.coerceAtMost(20)) }
        return Result(dishes, merged, ignored)
    }

    /** CSV with a header row: picks out day / meal / item / quantity columns if present, else treats rows as lines. */
    fun csvToText(csv: String): String {
        val rows = csv.lines().filter { it.isNotBlank() }.map { splitCsv(it) }
        if (rows.isEmpty()) return ""
        val head = rows.first().map { it.lowercase() }
        fun col(vararg names: String) = head.indexOfFirst { h -> names.any { h.contains(it) } }.takeIf { it >= 0 }
        val dayC = col("day"); val mealC = col("meal"); val itemC = col("item", "product", "dish", "food", "recipe", "name", "description")
        val qtyC = col("qty", "quantity")
        if (itemC == null) return rows.joinToString("\n") { it.joinToString(" ") }
        val out = StringBuilder()
        var lastDay = ""; var lastMeal = ""
        rows.drop(1).forEach { r ->
            val d = dayC?.let { r.getOrNull(it) }.orEmpty(); val m = mealC?.let { r.getOrNull(it) }.orEmpty()
            val item = r.getOrNull(itemC).orEmpty(); val q = qtyC?.let { r.getOrNull(it) }.orEmpty()
            if (d.isNotBlank() && d != lastDay) { out.append(d).append('\n'); lastDay = d; lastMeal = "" }
            if (m.isNotBlank() && m != lastMeal) { out.append(m).append('\n'); lastMeal = m }
            if (item.isNotBlank()) out.append(if (q.toIntOrNull()?.let { it > 1 } == true) "${q}x $item" else item).append('\n')
        }
        if (dayC == null) return "Shopping list\n$out"
        return out.toString()
    }

    private fun splitCsv(line: String): List<String> {
        val out = mutableListOf<String>(); val sb = StringBuilder(); var q = false
        val sep = if (line.count { it == ';' } > line.count { it == ',' }) ';' else ','
        for (c in line) when {
            c == '"' -> q = !q
            c == sep && !q -> { out += sb.toString().trim(); sb.clear() }
            else -> sb.append(c)
        }
        out += sb.toString().trim()
        return out
    }

    /** Text from a web page or saved email: keeps line breaks from blocks, drops scripts, styles and tags. */
    fun htmlToText(html: String): String = html
        .replace(Regex("""(?is)<(script|style|head)[^>]*>.*?</\1>"""), " ")
        .replace(Regex("""(?i)<br\s*/?>|</(p|div|li|tr|h[1-6]|table|section|article)>"""), "\n")
        .replace(Regex("""(?i)</t[dh]>"""), " \t ")
        .replace(Regex("""<[^>]+>"""), " ")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&pound;", "£").replace("&#163;", "£")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .lines().joinToString("\n") { it.replace(Regex("""[ \u00A0]+"""), " ").trim() }

    private val BRANDS = Regex("""\b(by sainsbury'?s|sainsbury'?s|tesco|asda|morrisons|aldi|lidl|waitrose|m&s|marks (and|&) spencer|co-?op|iceland|ocado|taste the difference|be good to yourself|imperfectly tasty|stamford street( co)?|hubbard'?s|so organic|finest|extra special|essential|british|scottish|fresh|organic|free range|large|medium|small|value|family|pack|multipack|selection|classic|original|deluxe)\b""", RegexOption.IGNORE_CASE)

    /** Product name boiled down to search words: no shop names, pack sizes or marketing ("Sainsbury's British Chicken Breast Fillets 640g" → "chicken breast fillets"). */
    fun searchWords(name: String): String = name.lowercase()
        .replace(MULTI_RE, " ").replace(PACK_RE, " ").replace(Regex("""\b\d+\s*(pk|pack|x)\b"""), " ")
        .replace(BRANDS, " ").replace(Regex("""[^a-z\- ]"""), " ").replace(Regex("""\s+"""), " ").trim()

    /** Typical portion when a planned dish has no amount, by meal. Always shown as an estimate you can change. */
    fun typicalPortionG(slot: MealSlot) = when (slot) { MealSlot.BREAKFAST -> 200.0; MealSlot.LUNCH -> 300.0; MealSlot.DINNER -> 400.0; MealSlot.SNACKS -> 50.0 }
}
