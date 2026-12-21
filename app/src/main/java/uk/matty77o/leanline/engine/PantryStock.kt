package uk.matty77o.leanline.engine

import kotlin.math.ceil

/**
 * Amounts in What have I got. An item knows how much is left (in g or ml) when its pack or portion size is known;
 * otherwise it just counts packs. Eating, cooking or adding it to a recipe takes the amount off, so Lemy stops
 * suggesting things that are used up. Everything can be corrected by hand.
 */
object PantryStock {
    data class Item(val name: String, val brand: String, val barcode: String?, val portionG: Double?, val packG: Double?, val count: Int, val gramsLeft: Double?)

    /** Size of one pack (or portion if that's all we know). */
    fun unit(i: Item): Double? = i.packG?.takeIf { it > 0 } ?: i.portionG?.takeIf { it > 0 }

    /** How much is left in total, if it can be known. */
    fun left(i: Item): Double? = i.gramsLeft ?: unit(i)?.times(i.count)

    fun inStock(i: Item): Boolean = i.count > 0 && (i.gramsLeft == null || i.gramsLeft > 0.5)

    /** After using [grams]: the new amount left and pack count. With no size known, a use takes one off the count. */
    fun deduct(i: Item, grams: Double): Pair<Double?, Int> {
        val l = left(i) ?: return null to (i.count - 1).coerceAtLeast(0)
        val nl = (l - grams).coerceAtLeast(0.0)
        val u = unit(i)
        val count = if (nl <= 0.5) 0 else if (u != null) ceil(nl / u - 1e-6).toInt().coerceAtLeast(1) else i.count
        return nl to count
    }

    private fun words(s: String) = s.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }.toSet()

    /** The stocked item a logged or recipe food most likely is: same barcode, or all the item's main words in its name. */
    fun <T> match(items: List<T>, item: (T) -> Item, name: String, barcode: String?): T? {
        barcode?.takeIf { it.isNotBlank() }?.let { b -> items.firstOrNull { item(it).barcode == b && inStock(item(it)) }?.let { return it } }
        val n = words(name)
        if (n.isEmpty()) return null
        return items.filter { inStock(item(it)) }.mapNotNull { t ->
            val w = words(item(t).name)
            if (w.isNotEmpty() && w.all { it in n }) t to w.size else null
        }.maxByOrNull { it.second }?.first
    }

    // ---------- shopping against what's in ----------

    private val SKIP = setOf("fresh", "large", "small", "medium", "the", "and", "with", "pack", "packs", "bag", "bags", "tin", "tins", "jar",
        "bottle", "loose", "british", "organic", "free", "range", "sainsbury", "sainsburys", "tesco", "asda", "aldi", "lidl", "morrisons",
        "waitrose", "coop", "taste", "difference", "finest", "essential", "essentials", "basics", "value", "own", "brand", "approx", "each",
        "kg", "ml", "litre", "litres", "pint", "pints", "x", "of", "for", "per", "pk", "g")

    private fun one(w: String) = when {
        w.endsWith("ies") && w.length > 4 -> w.dropLast(3) + "y"
        w.endsWith("oes") && w.length > 4 -> w.dropLast(2)
        w.endsWith("s") && !w.endsWith("ss") && w.length > 3 -> w.dropLast(1)
        else -> w
    }

    /** The words that say what a thing is, without sizes, brands or shop names. "Sainsbury's Chicken Breasts 640g" → chicken, breast. */
    fun core(name: String): Set<String> = coreList(name).toSet()
    private fun coreList(name: String): List<String> = name.lowercase().replace("'", "").split(Regex("[^a-z]+"))
        .filter { it.length >= 3 && it !in SKIP }.map(::one).filter { it !in SKIP }

    /**
     * A stocked item that is the same thing as a shopping line: both end in the same word and share enough words, or the
     * shorter name (two words or more) sits wholly inside the longer ("chicken breasts" and "chicken breast fillets").
     * Plain "chicken" never matches chicken stock cubes.
     */
    fun <T> have(items: List<T>, item: (T) -> Item, name: String): T? {
        val nl = coreList(name); val n = nl.toSet(); if (n.isEmpty()) return null
        return items.filter { inStock(item(it)) }.mapNotNull { t ->
            val wl = coreList(item(t).name); val w = wl.toSet()
            if (w.isEmpty()) return@mapNotNull null
            val small = if (n.size <= w.size) n else w
            val shared = (n intersect w).size
            // Same kind of thing (same last word) sharing enough words: "basmati rice" ↔ "easy cook basmati rice",
            // "milk" ↔ "semi skimmed milk", but not "white rice" ↔ "brown rice".
            val sameThing = nl.last() == wl.last() && shared >= minOf(2, small.size)
            val ok = sameThing || ((n.containsAll(w) || w.containsAll(n)) && small.size >= 2)
            if (ok) t to (n intersect w).size else null
        }.maxByOrNull { it.second }?.first
    }

    sealed class Cover { object Enough : Cover(); data class Short(val grams: Double) : Cover(); object Unknown : Cover() }

    /** Whether what's in covers what's needed, when both amounts are known. */
    fun cover(i: Item, needG: Double?): Cover {
        val l = left(i)
        if (needG == null || needG <= 0 || l == null) return Cover.Unknown
        return if (l + 0.5 >= needG) Cover.Enough else Cover.Short(needG - l)
    }

    /** What have I got as plain text, to share with whoever (or whatever) writes the meal plan. */
    fun exportText(places: List<Pair<String, List<Item>>>, dateUk: String): String = buildString {
        append("What I've already got (").append(dateUk).append(")\n")
        append("Please plan meals that use these up first, and only put things I still need on the shopping list.\n")
        places.forEach { (place, list) ->
            val got = list.filter(::inStock)
            if (got.isEmpty()) return@forEach
            append("\n").append(place).append(":\n")
            got.sortedBy { it.name.lowercase() }.forEach { i ->
                append("- ").append(listOf(i.brand, i.name).filter { it.isNotBlank() && !i.name.contains(i.brand, true) }.joinToString(" ").ifBlank { i.name })
                val l = left(i)
                when {
                    l != null -> append(", about ").append(if (l >= 1000) String.format(java.util.Locale.UK, "%.1f kg", l / 1000) else "${l.toInt()} g").append(" left")
                    i.count > 1 -> append(" ×").append(i.count)
                }
                append("\n")
            }
        }
    }

    /** One CSV line (RFC 4180 quoting), for the spreadsheet export. */
    fun csvLine(cells: List<Any?>): String = cells.joinToString(",") { c ->
        val t = when (c) { null -> ""; is Double -> if (c == Math.floor(c)) c.toLong().toString() else String.format(java.util.Locale.UK, "%.1f", c); else -> c.toString() }
        if (t.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + t.replace("\"", "\"\"") + "\"" else t
    }
}
