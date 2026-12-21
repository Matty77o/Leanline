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
}
