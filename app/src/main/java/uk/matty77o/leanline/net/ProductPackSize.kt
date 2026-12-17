package uk.matty77o.leanline.net

/** Pack quantity normalised to the unit used by the product's nutrient data. */
data class ProductPackSize(val amount: Double, val unit: String) {
    companion object {
        private val multipack = Regex("(\\d+(?:[.,]\\d+)?)\\s*[x×]\\s*(\\d+(?:[.,]\\d+)?)\\s*(kg|g|ml|l)\\b", RegexOption.IGNORE_CASE)
        private val single = Regex("(\\d+(?:[.,]\\d+)?)\\s*(kg|g|ml|l)\\b", RegexOption.IGNORE_CASE)

        /** Returns total pack g/ml only when it matches the selected nutrition basis. */
        fun parse(quantity: String?, per100ml: Boolean): ProductPackSize? {
            val text = quantity?.lowercase()?.replace(',', '.') ?: return null
            val multi = multipack.find(text)
            val match = multi ?: single.find(text) ?: return null
            val count = if (multi != null) multi.groupValues[1].toDoubleOrNull() ?: return null else 1.0
            val amount = (if (multi != null) multi.groupValues[2] else match.groupValues[1]).toDoubleOrNull() ?: return null
            val unit = (if (multi != null) match.groupValues[3] else match.groupValues[2]).lowercase()
            val baseUnit = when (unit) {
                "kg", "g" -> "g"
                "l", "ml" -> "ml"
                else -> return null
            }
            if ((baseUnit == "ml") != per100ml) return null
            val multiplier = if (unit == "kg" || unit == "l") 1000.0 else 1.0
            val total = count * amount * multiplier
            return total.takeIf { it.isFinite() && it > 0.0 }?.let { ProductPackSize(it, baseUnit) }
        }
    }
}
