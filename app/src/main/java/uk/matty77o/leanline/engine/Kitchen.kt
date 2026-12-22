package uk.matty77o.leanline.engine

/**
 * The household's cooking equipment, and recipe steps rewritten to suit it: fan oven temperatures, hob levels,
 * the kettle for hot water, and what to use instead of a grill or toaster the kitchen doesn't have.
 */
object Kitchen {
    enum class Oven { FAN, CONVENTIONAL, GAS }
    enum class Hob { INDUCTION, ELECTRIC, GAS }

    data class Kit(val oven: Oven? = null, val hob: Hob? = null, val hobMax: Int = 9, val microwave: Boolean = false, val ninja: Boolean = false,
                   val airFryer: Boolean = false, val grill: Boolean = false, val toaster: Boolean = false, val kettle: Boolean = false,
                   val toastieMaker: Boolean = false, val slowCooker: Boolean = false, val other: List<String> = emptyList()) {
        val hasLevels get() = hob == Hob.INDUCTION || hob == Hob.ELECTRIC
        /** Plain words for the AI and the plan. */
        fun describe(): String = buildList {
            oven?.let { add(when (it) { Oven.FAN -> "fan oven"; Oven.CONVENTIONAL -> "conventional oven"; Oven.GAS -> "gas oven" }) }
            hob?.let { add(when (it) { Hob.INDUCTION -> "induction hob (levels 1 to $hobMax)"; Hob.ELECTRIC -> "electric hob (levels 1 to $hobMax)"; Hob.GAS -> "gas hob" }) }
            if (ninja) add("Ninja Combi multi-cooker (Air Fry, Bake, Grill, Steam, Sear/Sauté, Rice/Pasta, Slow Cook)")
            if (airFryer) add("air fryer"); if (grill) add("grill"); if (microwave) add("microwave"); if (kettle) add("kettle")
            if (toaster) add("toaster"); if (toastieMaker) add("toastie maker"); if (slowCooker) add("slow cooker")
            addAll(other)
        }.joinToString(", ")
        val isEmpty get() = this == Kit()
    }

    /** Things typed in by hand that the step rewriting understands. */
    private fun Kit.withTyped(): Kit {
        val t = other.joinToString(" ").lowercase()
        if (t.isBlank()) return this
        return copy(grill = grill || "grill" in t, toaster = toaster || "toaster" in t, airFryer = airFryer || "air fryer" in t || "airfryer" in t,
            toastieMaker = toastieMaker || "toastie" in t || "sandwich maker" in t, microwave = microwave || "microwave" in t, kettle = kettle || "kettle" in t,
            slowCooker = slowCooker || "slow cooker" in t || "crock" in t, ninja = ninja || "ninja" in t)
    }

    /** UK oven gas marks. */
    fun gasMark(c: Int): String = when { c < 145 -> "1"; c < 155 -> "2"; c < 175 -> "3"; c < 185 -> "4"; c < 195 -> "5"; c < 210 -> "6"; c < 225 -> "7"; c < 235 -> "8"; else -> "9" }

    private enum class Heat(val lo: Int, val hi: Int) { LOW(2, 3), SIMMER(3, 4), MEDIUM(5, 6), FRY(6, 7), HIGH(7, 8), BOIL(9, 9) }

    private val cues: List<Pair<Regex, Heat>> = listOf(
        Regex("simmer gently|cook gently|on low|low heat", RegexOption.IGNORE_CASE) to Heat.LOW,
        Regex("\\bsimmer(?! gently)|\\bpoach", RegexOption.IGNORE_CASE) to Heat.SIMMER,
        Regex("\\bstir-fry", RegexOption.IGNORE_CASE) to Heat.HIGH,
        Regex("\\bcook the (rice|bulgur)|\\bin \\d+ ml water for", RegexOption.IGNORE_CASE) to Heat.SIMMER,
        Regex("\\b(par)?boil\\b(?! water)|\\bcook the (pasta|spaghetti|penne|noodles)", RegexOption.IGNORE_CASE) to Heat.BOIL,
        Regex("\\bbrown\\b|(?<!stir-)\\bfry\\b|\\bfried\\b|\\bsear|\\bcook the (diced|sliced)", RegexOption.IGNORE_CASE) to Heat.FRY,
        Regex("\\bsoften|medium heat|\\bscramble|stir gently in a pan|\\bin a pan\\b|oiled pan|dry pan|\\bmelt\\b|\\bheat the (beans|oats)|\\bwarm the", RegexOption.IGNORE_CASE) to Heat.MEDIUM,
    )

    private val GRILL = Regex("\\bgrill(ed|ing)?\\b|under the grill", RegexOption.IGNORE_CASE)
    private val TOAST = Regex("^toast and\\b|\\btoast (the|in)\\b|\\bhot toast\\b|\\bwith toast\\b|buttered toast|on toast", RegexOption.IGNORE_CASE)
    private val OVEN = Regex("\\d{2,3}°C|\\bbake\\b|\\broast\\b|\\bbaked\\b", RegexOption.IGNORE_CASE)

    private fun level(h: Heat, max: Int): String {
        fun sc(x: Int) = Math.round(x * max / 9.0).toInt().coerceIn(1, max)
        if (h == Heat.BOIL) return "${sc(9)} to boil, then ${sc(6)}–${sc(7)}"
        val a = sc(h.lo); val b = sc(h.hi)
        return if (a == b) "$a" else "$a–$b"
    }

    /** What the recipe needs that this kitchen can't do at all (empty = fine). */
    fun missing(steps: List<String>, k0: Kit): List<String> {
        if (k0.isEmpty) return emptyList()
        val k = k0.withTyped()
        val all = steps.joinToString(" ")
        return buildList {
            if (OVEN.containsMatchIn(all) && k.oven == null && !k.ninja && !k.airFryer) add("an oven")
            if (cues.any { it.first.containsMatchIn(all) } && k.hob == null && !k.ninja) add("a hob")
        }
    }

    /** One step, rewritten for this kitchen. With no kitchen set, the step is unchanged. */
    fun adapt(step: String, k0: Kit): String {
        if (k0.isEmpty) return step
        val k = k0.withTyped()
        var s = step
        val notes = mutableListOf<String>()
        // Oven temperatures.
        val temps = Regex("(\\d{2,3})°C").findAll(step).map { it.groupValues[1].toInt() }.toList()
        if (temps.isNotEmpty()) {
            s = Regex("(\\d{2,3})°C").replace(s) { m ->
                val c = m.groupValues[1].toInt()
                when {
                    k.oven == Oven.FAN -> "${c - 20}°C fan"
                    k.oven == Oven.CONVENTIONAL -> "$c°C"
                    k.oven == Oven.GAS -> "gas mark ${gasMark(c)}"
                    k.ninja -> "${c - 20}°C (Ninja Combi, Bake)"
                    k.airFryer -> "${c - 20}°C in the air fryer"
                    else -> "$c°C"
                }
            }
        } else if (OVEN.containsMatchIn(step) && k.oven == null && k.ninja && !Regex("toast", RegexOption.IGNORE_CASE).containsMatchIn(step)) notes += "Ninja Combi, Bake"
        // Grill.
        if (GRILL.containsMatchIn(step) && !k.grill) notes += when {
            k.ninja -> "use the Ninja Combi's Grill setting"
            k.airFryer -> "the air fryer at about 200°C works instead of a grill"
            k.hob != null -> "no grill: a hot frying pan" + (if (k.hasLevels) " on level ${level(Heat.FRY, k.hobMax)}" else "") + " works instead"
            else -> "no grill: use the oven at its hottest"
        }
        // Toaster and toastie maker.
        if (!k.toastieMaker) s = s.replace(" or toastie maker", "").replace(" or a toastie maker", "")
        if (TOAST.containsMatchIn(step) && !k.toaster && !Regex("pan|toastie", RegexOption.IGNORE_CASE).containsMatchIn(step)) notes += when {
            k.grill -> "no toaster: under the grill"
            k.ninja -> "no toaster: Ninja Combi on Grill for 2 to 3 minutes a side"
            k.hob != null -> "no toaster: a dry pan" + (if (k.hasLevels) " on level ${level(Heat.MEDIUM, k.hobMax)}" else "")
            else -> "no toaster: under the oven grill"
        }
        // Microwave.
        if (!k.microwave) s = Regex("\\s*\\(or microwave[^)]*\\)").replace(s, "")
        // Kettle for hot water.
        if (k.kettle) {
            s = s.replace("boiling water", "boiling water from the kettle").replace("hot water", "hot water from the kettle")
            if (Regex("\\b(litres?|ml) (of )?(hot )?stock|stock \\(made with", RegexOption.IGNORE_CASE).containsMatchIn(s)) notes += "make the stock with water from the kettle"
        }
        // Hob levels, in the order the step uses them.
        val hits = cues.flatMap { (re, h) -> re.findAll(step).map { it.range.first to h }.toList() }.sortedBy { it.first }
            .map { it.second }.fold(mutableListOf<Heat>()) { acc, h -> if (acc.lastOrNull() != h) acc += h; acc }
        val usesHob = hits.isNotEmpty() && !(GRILL.containsMatchIn(step) && hits.all { it == Heat.FRY })
        if (usesHob) when {
            k.hob != null && k.hasLevels -> notes += "hob " + hits.joinToString(", then ") { "level ${level(it, k.hobMax)}" }
            k.hob == Hob.GAS -> {}
            k.ninja -> notes += "Ninja Combi, Sear/Sauté"
        }
        if (k.kettle && hits.contains(Heat.BOIL) && !step.contains("kettle")) notes.add(0, "boil the water in the kettle first")
        if (notes.isEmpty()) return s
        val body = s.trimEnd().removeSuffix(".")
        return "$body (" + notes.joinToString("; ") + ")."
    }
}
