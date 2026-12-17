package uk.matty77o.leanline.engine

/** CoFID stores trace qualifiers separately from numeric values (which are retained for calculations). */
object CoFidNutrientLabels {
    fun isTrace(nutrient: String, traceValues: List<String>): Boolean {
        val key = if (nutrient.equals("salt", ignoreCase = true)) {
            "sodium"
        } else {
            "${nutrient.trim()}_status"
        }
        return traceValues.any { it.equals(key, ignoreCase = true) }
    }
}
