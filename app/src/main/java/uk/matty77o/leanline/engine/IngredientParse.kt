package uk.matty77o.leanline.engine

import java.util.Locale

/** One ingredient line from a recipe ("2 tbsp olive oil", "400g tin chopped tomatoes", "1 large onion, finely chopped"). */
data class ParsedIngredient(val raw: String, val grams: Double?, val name: String, val searchName: String, val estimatedWeight: Boolean)

object IngredientParse {
    private val fractions = mapOf('½' to 0.5, '¼' to 0.25, '¾' to 0.75, '⅓' to 1 / 3.0, '⅔' to 2 / 3.0, '⅛' to 0.125)

    // Kitchen measures in grams (ml treated as grams, which is close for most liquids).
    private val units = linkedMapOf(
        "kg" to 1000.0, "g" to 1.0, "gram" to 1.0, "grams" to 1.0, "ml" to 1.0, "l" to 1000.0, "litre" to 1000.0, "litres" to 1000.0,
        "tbsp" to 15.0, "tablespoon" to 15.0, "tablespoons" to 15.0, "tsp" to 5.0, "teaspoon" to 5.0, "teaspoons" to 5.0,
        "cup" to 240.0, "cups" to 240.0, "oz" to 28.35, "lb" to 453.6, "pinch" to 0.5, "handful" to 30.0, "handfuls" to 30.0,
        "tin" to 400.0, "tins" to 400.0, "can" to 400.0, "cans" to 400.0, "clove" to 5.0, "cloves" to 5.0, "slice" to 30.0, "slices" to 30.0,
        "rasher" to 25.0, "rashers" to 25.0, "knob" to 10.0, "bunch" to 30.0, "sprig" to 1.0, "sprigs" to 1.0, "stick" to 40.0, "sticks" to 40.0
    )

    /** Typical weight of one whole item, used when a recipe says "2 onions". Shown as an estimate so it can be checked. */
    private val each = linkedMapOf(
        "baking potato" to 280.0, "jacket potato" to 280.0, "head broccoli" to 300.0, "broccoli" to 300.0, "cauliflower" to 600.0,
        "garlic" to 5.0, "egg" to 50.0, "onion" to 150.0, "shallot" to 30.0, "carrot" to 80.0, "potato" to 170.0, "sweet potato" to 200.0,
        "tomato" to 100.0, "pepper" to 160.0, "courgette" to 200.0, "aubergine" to 250.0, "leek" to 150.0, "celery" to 40.0,
        "chicken breast" to 150.0, "chicken thigh" to 100.0, "sausage" to 60.0, "lemon" to 100.0, "lime" to 60.0, "apple" to 150.0,
        "banana" to 120.0, "avocado" to 150.0, "chilli" to 10.0, "mushroom" to 15.0, "tortilla" to 60.0, "wrap" to 60.0, "bun" to 60.0,
        "pitta" to 60.0, "naan" to 130.0, "cucumber" to 300.0, "spring onion" to 15.0, "salmon fillet" to 120.0, "fillet" to 130.0
    )

    private val filler = Regex("(?i)\\b(large|small|medium|fresh|freshly|finely|roughly|thinly|chopped|diced|sliced|grated|crushed|minced|peeled|" +
        "skinless|boneless|ripe|good|quality|about|approx|optional|to serve|to taste|plus extra|extra|heaped|level|of|a|an|the|for|and|or|into|" +
        "pieces|piece|halved|quartered|drained|rinsed|beaten|softened|melted|cooked|uncooked|dried|ground|whole|tinned|canned|frozen|packet|pack)\\b")

    private fun number(s: String): Pair<Double, Int>? {
        // "1 1/2", "1½", "½", "2-3" (take the first), "0.5"
        val m = Regex("""^\s*(\d+(?:[.,]\d+)?)?\s*(?:(\d+)/(\d+))?\s*([½¼¾⅓⅔⅛])?(?:\s*[-–to]+\s*\d+(?:[.,]\d+)?)?""").find(s) ?: return null
        if (m.value.isBlank()) return null
        var v = 0.0
        m.groupValues[1].takeIf { it.isNotBlank() }?.let { v += it.replace(',', '.').toDouble() }
        if (m.groupValues[2].isNotBlank()) v += m.groupValues[2].toDouble() / m.groupValues[3].toDouble()
        m.groupValues[4].firstOrNull()?.let { v += fractions[it] ?: 0.0 }
        if (v == 0.0) return null
        return v to m.range.last + 1
    }

    fun parse(line: String): ParsedIngredient {
        val raw = line.trim().replace(Regex("\\s+"), " ")
        var rest = raw.replace(Regex("\\(.*?\\)"), " ")
        val num = number(rest)
        var grams: Double? = null
        var estimated = false
        if (num != null) {
            rest = rest.substring(num.second).trim()
            // Unit stuck to the number ("400g") or next word ("2 tbsp")
            val unitMatch = Regex("""^([a-zA-Z]+)\b\.?""").find(rest)
            val u = unitMatch?.groupValues?.get(1)?.lowercase(Locale.UK)
            if (u != null && u in units) {
                grams = num.first * units.getValue(u)
                rest = rest.substring(unitMatch.range.last + 1).trim()
                if (u in setOf("tin", "tins", "can", "cans", "clove", "cloves", "slice", "slices", "rasher", "rashers", "handful", "handfuls", "bunch", "stick", "sticks", "knob", "pinch", "sprig", "sprigs", "cup", "cups")) estimated = true
                // "400g tin chopped tomatoes": the weight already given wins over "tin"
                Regex("""^(tin|tins|can|cans|pack|packet|jar|bag)\b""", RegexOption.IGNORE_CASE).find(rest)?.let { rest = rest.substring(it.range.last + 1).trim() }
            } else {
                val lower = rest.lowercase(Locale.UK)
                val w = each.entries.firstOrNull { lower.contains(it.key) }?.value
                if (w != null) { grams = num.first * w; estimated = true }
            }
        }
        val name = rest.substringBefore(',').trim().trimStart('-', '–').trim()
        val search = filler.replace(name.lowercase(Locale.UK), " ").replace(Regex("[^a-z ]"), " ").replace(Regex("\\s+"), " ").trim()
            .split(' ').map { if (it.length > 3 && it.endsWith("es") && !it.endsWith("oes")) it.dropLast(1) else if (it.length > 3 && it.endsWith("s") && !it.endsWith("ss")) it.dropLast(1) else it }
            .joinToString(" ")
        return ParsedIngredient(raw, grams, name.ifBlank { raw }, search, estimated)
    }

    /** "Serves 4", "4 servings", "Makes 12", ["4"] → 4. */
    fun servings(yield: String?): Int? = yield?.let { Regex("""\d+""").find(it)?.value?.toIntOrNull()?.takeIf { n -> n in 1..60 } }
}
