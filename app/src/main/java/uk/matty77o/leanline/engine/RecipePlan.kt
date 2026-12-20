package uk.matty77o.leanline.engine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month

/**
 * Meal plans laid out like a recipe book: "Sun 3 Mar: Example chicken rice", then Ingredients and Method,
 * then a note for someone (e.g. a child's portion). Only the meal name goes on the plan; the ingredients and method
 * are used to estimate it. Water, salt and pepper aren't food for counting; items marked for one person only count
 * for that person; items with no amount aren't guessed.
 */
object RecipePlan {
    data class Recipe(val date: LocalDate?, val day: DayOfWeek, val name: String, val ingredients: List<String>, val method: List<String>,
                      val notes: Map<String, String>, val planCarbs: Int?)
    data class Household(val adults: Int, val children: List<String>)
    data class Result(val recipes: List<Recipe>, val household: Household)

    private val DAYS = mapOf("mon" to DayOfWeek.MONDAY, "tue" to DayOfWeek.TUESDAY, "wed" to DayOfWeek.WEDNESDAY, "thu" to DayOfWeek.THURSDAY,
        "fri" to DayOfWeek.FRIDAY, "sat" to DayOfWeek.SATURDAY, "sun" to DayOfWeek.SUNDAY)
    private val MONTHS = mapOf("jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6, "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12)
    private const val DAY = """(mon|tue|wed|thu|fri|sat|sun)[a-z]*\.?"""
    private const val DATE = """(\d{1,2})(?:st|nd|rd|th)?\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\.?"""
    private val HEADING = Regex("""^$DAY\s+$DATE\s*[:\-–—]\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val HEADING_NO_DATE = Regex("""^(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\s*[:\-–—]\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val OVERVIEW = Regex("""^$DAY\s+$DATE\b.*?~\s*(\d{2,3})\s*g""", RegexOption.IGNORE_CASE)
    private val FOOTER = Regex("""(?i)\bpage\s+\d+\s*$|^page\s+\d+""")
    private val NUMBER_WORDS = mapOf("one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6)

    /** True when the text looks like this kind of plan (headings with dates plus Ingredients and Method sections). */
    fun looksLikeRecipes(text: String): Boolean {
        val lines = text.lines().map { it.trim() }
        return lines.count { HEADING.matches(it) } >= 1 && lines.any { it.equals("Ingredients", true) } && lines.any { it.equals("Method", true) }
    }

    fun parse(text: String, today: LocalDate = LocalDate.now()): Result {
        val raw = text.lines().flatMap { it.split('\t') }.map { it.trim().trimStart('•', '·', '*', '-', '–').trim() }.filter { it.isNotEmpty() }
        // Household: "Two adults plus Kit", "2 adults and Kit and Ali"
        val who = Regex("""(?i)\b(\d|one|two|three|four|five|six)\s+adults?(?:\s+(?:plus|and|\+)\s+([A-Z][a-zA-Z]+(?:\s+(?:and|&)\s+[A-Z][a-zA-Z]+)*))?""")
            .find(text)
        val adults = who?.groupValues?.get(1)?.let { it.toIntOrNull() ?: NUMBER_WORDS[it.lowercase()] } ?: 2
        val children = who?.groupValues?.get(2)?.split(Regex("""\s+(?:and|&)\s+"""))?.filter { it.isNotBlank() } ?: emptyList()
        val overview = HashMap<Pair<Int, Int>, Int>()
        raw.forEach { l -> OVERVIEW.find(l)?.let { m -> overview[m.groupValues[2].toInt() to MONTHS.getValue(m.groupValues[3].lowercase().take(3))] = m.groupValues[4].toInt() } }
        // Table cells read one per line: "Sun 3 Mar", "Example chicken rice", "English", "~60g"
        val dayOnly = Regex("""^$DAY\s+$DATE$""", RegexOption.IGNORE_CASE)
        raw.forEachIndexed { i, l -> dayOnly.find(l)?.let { m ->
            val key = m.groupValues[2].toInt() to MONTHS.getValue(m.groupValues[3].lowercase().take(3))
            raw.subList(i + 1, minOf(raw.size, i + 5)).takeWhile { !dayOnly.matches(it) }
                .firstNotNullOfOrNull { Regex("""~\s*(\d{2,3})\s*g""").find(it) }?.let { c -> overview.putIfAbsent(key, c.groupValues[1].toInt()) }
        } }

        val out = mutableListOf<Recipe>()
        var cur: Recipe? = null
        var section = "name"
        var person: String? = null
        fun flush() { cur?.let { c -> if (c.name.isNotBlank()) out += c.copy(name = c.name.replace(Regex("""\s+"""), " ").trim().trimEnd(':', '-')) }; cur = null }
        for (l in raw) {
            if (FOOTER.containsMatchIn(l)) continue
            val h = HEADING.find(l)
            val h2 = if (h == null) HEADING_NO_DATE.find(l) else null
            if (h != null || h2 != null) {
                flush()
                val day = DAYS.getValue((h?.groupValues?.get(1) ?: h2!!.groupValues[1]).lowercase().take(3))
                val date = h?.let { dateFor(it.groupValues[2].toInt(), MONTHS.getValue(it.groupValues[3].lowercase().take(3)), today) }
                cur = Recipe(date, day, (h?.groupValues?.get(4) ?: h2!!.groupValues[2]).trim(), emptyList(), emptyList(), emptyMap(),
                    h?.let { overview[it.groupValues[2].toInt() to MONTHS.getValue(it.groupValues[3].lowercase().take(3))] })
                section = "name"; person = null
                continue
            }
            val c = cur ?: continue
            when {
                l.equals("Ingredients", true) -> section = "ing"
                l.equals("Method", true) -> section = "method"
                section == "method" && children.any { it.equals(l, true) } -> { section = "person"; person = l }
                section == "method" && Regex("""^[A-Z][a-z]+$""").matches(l) && l.length <= 12 && !l[0].isDigit() -> { section = "person"; person = l }
                section == "name" -> if (!isStyleLine(l)) cur = c.copy(name = c.name + " " + l)
                section == "ing" -> cur = c.copy(ingredients = c.ingredients + l)
                section == "method" -> {
                    // A step that wrapped onto the next line carries on the previous step.
                    cur = if (Regex("""^\d+[.)]\s""").containsMatchIn(l) || c.method.isEmpty()) c.copy(method = c.method + l)
                    else c.copy(method = c.method.dropLast(1) + (c.method.last() + " " + l))
                }
                section == "person" && person != null -> cur = c.copy(notes = c.notes + (person!! to ((c.notes[person!!]?.plus(" ") ?: "") + l)))
            }
        }
        flush()
        return Result(out, Household(adults, children))
    }

    private fun isStyleLine(l: String) = l.contains("approx", true) || l.contains("carbs per", true) || l.contains(" · ") ||
        Regex("""(?i)^(turkish|english|italian|indian|chinese|mexican|frozen|ready|vegetarian)\b""").containsMatchIn(l) && l.length < 40

    private fun dateFor(d: Int, m: Int, today: LocalDate): LocalDate? = runCatching {
        var date = LocalDate.of(today.year, Month.of(m), d)
        if (date.isBefore(today.minusDays(60))) date = date.plusYears(1)
        if (date.isAfter(today.plusDays(300))) date = date.minusYears(1)
        date
    }.getOrNull()

    // ---------- Which ingredients count, and how much is yours ----------
    enum class Use { SHARED, MINE, NOT_MINE, CHILD, SKIP }
    data class Line(val use: Use, val text: String, val gramsOverride: Double?, val why: String?)

    private val SEASONING = setOf("salt", "pepper", "black", "white", "ground", "and", "pinch", "of", "a", "to", "taste", "season", "seasoning", "freshly")

    /** Sorts one ingredient line for the person using this phone ([me], e.g. "Sam"), given the children's names. */
    fun classify(line: String, me: String?, children: List<String>): Line {
        val t = line.trim()
        val lower = t.lowercase()
        if (Regex("""\bwater\b""").containsMatchIn(lower) && !lower.contains("watercress") && !lower.contains("chestnut")) return Line(Use.SKIP, t, null, "water")
        // "1 tbsp oil, black pepper and salt": keep the oil, drop the seasoning
        val parts = t.split(',').map { it.trim() }
        val kept = parts.filterNot { p -> p.lowercase().split(Regex("""\s+""")).all { it in SEASONING } }
        if (kept.isEmpty()) return Line(Use.SKIP, t, null, "seasoning")
        val text = kept.joinToString(", ")
        val parens = Regex("""\(([^)]*)\)""").findAll(text).map { it.groupValues[1] }.toList()
        val about = parens.firstNotNullOfOrNull { p -> Regex("""(?i)(?:about|approx\.?|~)\s*(\d+(?:\.\d+)?)\s*(kg|g)\b""").find(p) }
            ?.let { it.groupValues[1].toDouble() * if (it.groupValues[2].lowercase() == "kg") 1000 else 1 }
        for (p in parens) {
            val names = Regex("""\b([A-Z][a-z]+)\b""").findAll(p).map { it.groupValues[1] }.filter { it !in setOf("Sainsbury", "Tesco", "Asda", "Heinz", "Birds", "Quorn") }.toList()
            if (names.any { n -> children.any { it.equals(n, true) } }) return Line(Use.CHILD, text, about, "for ${names.first()}")
            val person = names.firstOrNull { n -> p.trim().equals(n, true) || Regex("""(?i)\b$n\s+only\b""").containsMatchIn(p) }
            if (person != null) return if (me != null && me.trim().split(' ').first().equals(person, true)) Line(Use.MINE, text, about, "yours only")
                else Line(Use.NOT_MINE, text, about, "for $person")
        }
        return Line(Use.SHARED, text, about, null)
    }

    /**
     * Your share of the shared food: one adult portion, with each child counted as about a third of an adult portion
     * (unless the plan gives them their own food, like a pouch or a ready meal, in which case they don't share).
     */
    fun share(h: Household, childNotes: Map<String, String>): Double {
        val eating = h.children.count { c -> val n = childNotes.entries.firstOrNull { it.key.equals(c, true) }?.value.orEmpty().lowercase()
            !(n.contains("pouch") && n.contains("too salty")) }
        return 1.0 / (h.adults + eating / 3.0)
    }
}
