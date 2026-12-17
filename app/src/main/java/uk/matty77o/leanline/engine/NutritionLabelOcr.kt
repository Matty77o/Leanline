package uk.matty77o.leanline.engine

/**
 * Extracts UK-style per-100-g / per-100-ml nutrition values from on-device text recognition.
 * The first value in each nutrient row is treated as the per-100 value. Energy specifically
 * prefers the kcal figure when the label also contains kJ.
 */
object NutritionLabelOcr {
    private val number = Regex("""(?<![A-Za-z])(?:\d+(?:[.,]\d+)?|[.,]\d+)\s*(kcal|kj|g|mg)?""", RegexOption.IGNORE_CASE)

    private val rows = listOf(
        "saturates" to Regex("""^\s*(?:of\s+which\s+)?saturates?\b""", RegexOption.IGNORE_CASE),
        "sugars" to Regex("""^\s*(?:of\s+which\s+)?sugars?\b""", RegexOption.IGNORE_CASE),
        "energy" to Regex("""^\s*energy\b""", RegexOption.IGNORE_CASE),
        "protein" to Regex("""^\s*protein\b""", RegexOption.IGNORE_CASE),
        "fat" to Regex("""^\s*fat\b""", RegexOption.IGNORE_CASE),
        "carbohydrate" to Regex("""^\s*(?:of\s+which\s+)?carbohydrates?\b""", RegexOption.IGNORE_CASE),
        "fibre" to Regex("""^\s*fib(?:re|er)\b""", RegexOption.IGNORE_CASE),
        "salt" to Regex("""^\s*salt\b""", RegexOption.IGNORE_CASE)
    )

    fun parse(text: String): Map<String, Double> {
        val result = linkedMapOf<String, Double>()
        text.lineSequence().forEach { raw ->
            val line = raw.replace('|', ' ').trim()
            val row = rows.firstOrNull { it.second.containsMatchIn(line) } ?: return@forEach
            val match = row.second.find(line) ?: return@forEach
            val remainder = line.substring(match.range.last + 1)
            val tokens = number.findAll(remainder).toList()
            val chosen = if (row.first == "energy") {
                tokens.firstOrNull { it.groupValues[1].equals("kcal", true) }
                    ?: tokens.firstOrNull { it.groupValues[1].isBlank() }
            } else tokens.firstOrNull()
            val token = chosen ?: return@forEach
            val numeric = token.value.replace(Regex("(?i)\\s*(kcal|kj|g|mg)"), "").trim()
                .replace(',', '.').toDoubleOrNull() ?: return@forEach
            val unit = token.groupValues[1].lowercase()
            val value = if (unit == "mg") numeric / 1000.0 else numeric
            if (value >= 0.0) result[row.first] = value
        }
        return result
    }
}
