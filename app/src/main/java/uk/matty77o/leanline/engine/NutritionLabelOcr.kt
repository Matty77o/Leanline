package uk.matty77o.leanline.engine

/**
 * Extracts UK-style per-100-g / per-100-ml nutrition values from on-device text recognition.
 * The first value in each nutrient row is treated as the per-100 value. Energy specifically
 * prefers the kcal figure when the label also contains kJ.
 */
/** One line of recognised text and where it sits in the photo (pixels). */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val cx get() = (left + right) / 2.0
    val cy get() = (top + bottom) / 2.0
    val h get() = (bottom - top).coerceAtLeast(1)
}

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

    private val valueRe = Regex("""^[<~]?\s*(?:\d+(?:[.,]\d+)?|[.,]\d+)\s*(kcal|kj|g|mg)?\b""", RegexOption.IGNORE_CASE)
    private val per100Re = Regex("""per\s*100\s*(g|ml)""", RegexOption.IGNORE_CASE)

    private fun valueOf(text: String, wantKcal: Boolean): Double? {
        // A value cell can hold "1046kJ/250kcal", "250 kcal", "10g", "<0.5g", "0.01g".
        val tokens = number.findAll(text).toList()
        val tok = if (wantKcal) tokens.firstOrNull { it.groupValues[1].equals("kcal", true) } else tokens.firstOrNull { !it.groupValues[1].equals("kj", true) }
        val chosen = tok ?: return null
        val unit = chosen.groupValues[1].lowercase()
        val v = chosen.value.replace(Regex("(?i)\\s*(kcal|kj|g|mg)"), "").trim().replace(',', '.').toDoubleOrNull() ?: return null
        return if (unit == "mg") v / 1000.0 else v
    }

    /**
     * Pairs each nutrient label with the number beside it using where the text sits in the photo, because the phone's
     * text recognition often reads a table column by column ("Energy, Fat, …" then "250kcal, 10g, …").
     * If a "per 100g/ml" heading is found, the number under it is used; otherwise the first column of numbers.
     */
    fun parseLayout(lines: List<OcrLine>): Map<String, Double> {
        val header = lines.firstOrNull { per100Re.containsMatchIn(it.text) && it.text.length < 24 }
        val numberLines = lines.filter { valueRe.containsMatchIn(it.text.trim()) && !it.text.contains('%') && !rows.any { r -> r.second.containsMatchIn(it.text) } }
        val result = linkedMapOf<String, Double>()
        lines.forEach { l ->
            val row = rows.firstOrNull { it.second.containsMatchIn(l.text.trim()) } ?: return@forEach
            if (row.first in result) return@forEach
            val isEnergy = row.first == "energy"
            // Numbers on the same row, to the right of the label. Energy often spans two lines (kJ, then kcal).
            val below = if (isEnergy) l.h * 2.2 else l.h * 0.6
            val same = numberLines.filter { it.left > l.left + l.h && it.cy >= l.top - l.h * 0.6 && it.cy <= l.bottom + below }
            val inColumn = if (header != null) same.sortedBy { kotlin.math.abs(it.cx - header.cx) } else same.sortedBy { it.left }
            val value = if (isEnergy) {
                inColumn.firstNotNullOfOrNull { valueOf(it.text, wantKcal = true) }
                    ?: inColumn.firstOrNull { it.text.contains("kj", true) }?.let { valueOf(it.text.lowercase().replace("kj", ""), false)?.div(4.184) }
            } else inColumn.firstNotNullOfOrNull { valueOf(it.text, wantKcal = false) }
            if (value != null && value >= 0) result[row.first] = value
        }
        return result
    }

    /** Best of both: positions first, then plain text for anything positions missed. Energy from kJ if no kcal. */
    fun read(lines: List<OcrLine>, fullText: String): Map<String, Double> {
        val layout = parseLayout(lines)
        val text = parse(fullText)
        val merged = LinkedHashMap(text); merged.putAll(layout)
        if ("energy" !in merged) {
            Regex("""(?i)energy[^\n]*?(\d+(?:[.,]\d+)?)\s*kj""").find(fullText)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
                ?.let { merged["energy"] = it / 4.184 }
        }
        return merged
    }

    /**
     * Does the label add up? Calories should be close to 4×protein + 4×carbs + 9×fat. A big gap usually means a
     * misread (a "g" read as "9", a missed decimal point), so the app asks you to check before saving.
     */
    fun check(v: Map<String, Double>): String? {
        val kcal = v["energy"] ?: return null
        val p = v["protein"] ?: return null; val c = v["carbohydrate"] ?: return null; val f = v["fat"] ?: return null
        val fibre = v["fibre"] ?: 0.0
        val est = 4 * p + 4 * c + 9 * f + 2 * fibre
        val gap = kcal - est
        return if (kotlin.math.abs(gap) > maxOf(30.0, kcal * 0.2))
            "These don't add up: ${"%.0f".format(kcal)} kcal on the label but the protein, carbs and fat make about ${"%.0f".format(est)}. One number was probably misread, so check them against the pack."
        else null
        // Saturates can't exceed fat, sugars can't exceed carbs: checked too.
    }

    fun impossible(v: Map<String, Double>): String? = when {
        (v["saturates"] ?: 0.0) > (v["fat"] ?: Double.MAX_VALUE) + 0.05 -> "Saturates came out higher than fat, which can't be right. Check those two."
        (v["sugars"] ?: 0.0) > (v["carbohydrate"] ?: Double.MAX_VALUE) + 0.05 -> "Sugars came out higher than carbohydrate, which can't be right. Check those two."
        v.filterKeys { it != "energy" }.values.any { it > 100 } -> "One value is over 100 g per 100 g, which can't be right. Check the numbers."
        else -> null
    }
}
