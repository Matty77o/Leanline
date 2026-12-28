package uk.matty77o.leanline.engine

/**
 * Packs that count things instead of weighing them ("2 pigs in blankets", "3 slices of ham"): works out
 * how much one piece weighs from what the label does give, so you can log "1 pig in blanket".
 * Only ever divides numbers from the label or that you type; nothing is guessed.
 */
object PieceMath {
    data class Count(val n: Double, val noun: String)

    private val WORDS = mapOf("one" to 1.0, "a" to 1.0, "an" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0,
        "six" to 6.0, "seven" to 7.0, "eight" to 8.0, "nine" to 9.0, "ten" to 10.0, "twelve" to 12.0, "half" to 0.5, "½" to 0.5)
    private val UNITS = setOf("g", "gram", "grams", "kg", "ml", "l", "cl", "kcal", "kj", "oz", "lb", "serving", "servings", "portion", "portions", "pack", "packs", "%")

    /** "2 pigs in blankets (46 g)", "per 3 slices", "1 wafer" → count and what's counted. Null for "30 g" or "1 serving". */
    fun count(label: String?): Count? {
        val t = label?.lowercase()?.replace(Regex("^\\s*(per|each|serving:?|portion:?)\\s+"), "")?.trim() ?: return null
        val m = Regex("^(\\d+(?:[.,]\\d+)?|[a-z½]+)\\s+([a-z][a-z' &-]*?)\\s*(?:\\(|,|$|\\d)").find(t) ?: return null
        val n = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: WORDS[m.groupValues[1]] ?: return null
        val noun = m.groupValues[2].trim().removeSuffix(" of").trim()
        if (n <= 0 || noun.isBlank() || noun.substringBefore(' ') in UNITS) return null
        return Count(n, noun)
    }

    /** Grams (or ml) written in a label: "2 pigs in blankets (46 g)" → 46, "400g" → 400, "2 x 125g" → 250. */
    fun grams(label: String?): Double? {
        val t = label?.lowercase() ?: return null
        Regex("(\\d+)\\s*[x×]\\s*(\\d+(?:[.,]\\d+)?)\\s*(g|ml)\\b").find(t)?.let { m ->
            return m.groupValues[1].toDouble() * m.groupValues[2].replace(',', '.').toDouble() }
        Regex("(\\d+(?:[.,]\\d+)?)\\s*(kg|g|ml|l|cl)\\b").find(t)?.let { m ->
            val v = m.groupValues[1].replace(',', '.').toDouble()
            return when (m.groupValues[2]) { "kg", "l" -> v * 1000; "cl" -> v * 10; else -> v }
        }
        return null
    }

    /** One piece from a serving of [count] pieces weighing [servingG]. */
    fun fromServing(servingG: Double, count: Double) = if (servingG > 0 && count > 0) servingG / count else null

    /** One piece from the calories for [count] pieces and the calories per 100 g. */
    fun fromKcal(kcalForCount: Double, count: Double, kcalPer100: Double) =
        if (kcalForCount > 0 && count > 0 && kcalPer100 > 0) kcalForCount / kcalPer100 * 100.0 / count else null

    /** One piece from the whole pack's weight and how many are in it. */
    fun fromPack(packG: Double, pieces: Double) = if (packG > 0 && pieces > 0) packG / pieces else null

    /** Plain singular for buttons: "pigs in blankets" → "pig in blanket", "slices" → "slice". */
    fun singular(noun: String): String {
        val w = noun.split(' ').toMutableList()
        fun one(s: String) = when {
            s.endsWith("ies") && s.length > 4 -> s.dropLast(3) + "y"
            s.endsWith("ches") || s.endsWith("shes") || s.endsWith("xes") || s.endsWith("ses") -> s.dropLast(2)
            s.endsWith("s") && !s.endsWith("ss") -> s.dropLast(1)
            else -> s
        }
        // "pigs in blankets": both nouns; "slices of ham": just the first
        w[0] = one(w[0])
        if (w.size >= 3 && w[1] == "in") w[w.lastIndex] = one(w.last())
        return w.joinToString(" ")
    }
}
