package uk.matty77o.leanline.engine

/**
 * How the medicines you've listed can affect weight. Two sources, never mixed up:
 *  - Trial evidence built into the app (Domecq et al., J Clin Endocrinol Metab 2015, a meta-analysis of 257 placebo
 *    trials, plus well-established effects such as insulin and steroids).
 *  - For everything else, the official US medicine label from openFDA, searched only when you tap to look them up.
 *    That only says the label lists it as a possible side effect, not that it's likely.
 * Information only: Leanline never suggests stopping or changing a medicine.
 */
object MedWeight {
    enum class Effect(val label: String) { GAIN("can cause weight gain"), LOSS("can cause weight loss"), FLUID("can cause fluid retention"),
        MIXED("can change weight either way"), NEUTRAL("not linked to weight change"), UNKNOWN("no weight effect found") }

    data class Known(val effect: Effect, val detail: String)
    data class Info(val name: String, val effect: Effect, val detail: String, val source: String)

    private const val D = "Domecq 2015 meta-analysis"
    private val KNOWN: Map<String, Known> = buildMap {
        fun k(e: Effect, d: String, vararg names: String) = names.forEach { put(it, Known(e, d)) }
        k(Effect.GAIN, "Insulin often causes some weight gain, partly because glucose that was lost in urine is kept and used.", "insulin", "fiasp", "novorapid", "humalog", "lyumjev", "apidra", "tresiba", "lantus", "toujeo", "abasaglar", "levemir", "semglee", "humulin", "insuman", "novomix")
        k(Effect.GAIN, "About 1.8–2.8 kg over placebo in trials ($D).", "gliclazide", "glimepiride", "glipizide", "glibenclamide", "glyburide", "tolbutamide")
        k(Effect.GAIN, "About 2.6 kg over placebo in trials, partly fluid ($D).", "pioglitazone")
        k(Effect.GAIN, "Small gain, about 0.5 kg over placebo ($D).", "sitagliptin")
        k(Effect.LOSS, "About 1.1 kg less than placebo in trials ($D).", "metformin")
        k(Effect.LOSS, "Weight loss; the first kilo or so is often fluid.", "dapagliflozin", "empagliflozin", "canagliflozin", "ertugliflozin", "forxiga", "jardiance", "invokana")
        k(Effect.LOSS, "Reduces appetite: usually clear weight loss (GLP-1 medicines).", "semaglutide", "ozempic", "wegovy", "rybelsus", "liraglutide", "victoza", "saxenda", "dulaglutide", "trulicity", "exenatide", "byetta", "bydureon", "tirzepatide", "mounjaro")
        k(Effect.LOSS, "Mild weight loss in trials ($D).", "acarbose")
        k(Effect.LOSS, "Weight loss: about 3.8 kg less than placebo in trials ($D).", "topiramate")
        k(Effect.LOSS, "Weight loss: about 7.7 kg less than placebo in trials ($D).", "zonisamide")
        k(Effect.LOSS, "About 1.3 kg less than placebo in trials ($D).", "bupropion", "fluoxetine")
        k(Effect.LOSS, "Reduces fat absorbed from food.", "orlistat", "alli", "xenical")
        k(Effect.GAIN, "About 1.8 kg over placebo in trials ($D).", "amitriptyline")
        k(Effect.GAIN, "About 1.5 kg over placebo, often through increased appetite ($D).", "mirtazapine")
        k(Effect.GAIN, "About 2.4 kg over placebo in short trials, often more over time ($D).", "olanzapine")
        k(Effect.GAIN, "About 1.1 kg over placebo, more at higher doses ($D).", "quetiapine")
        k(Effect.GAIN, "About 0.8 kg over placebo ($D).", "risperidone")
        k(Effect.GAIN, "Commonly causes weight gain.", "clozapine")
        k(Effect.GAIN, "About 2.2 kg over placebo in trials ($D).", "gabapentin")
        k(Effect.GAIN, "Listed among medicines linked to weight gain.", "pregabalin", "lyrica", "sodium valproate", "valproate", "valproic acid", "epilim", "depakote")
        k(Effect.GAIN, "Possible small gain (about 1 kg, low-confidence evidence; $D).", "carbamazepine", "tegretol")
        k(Effect.GAIN, "Steroid tablets: weight gain is common with longer courses (4–8% in pooled trials; $D).", "prednisolone", "prednisone", "dexamethasone", "hydrocortisone", "methylprednisolone")
        k(Effect.GAIN, "Beta blockers can cause a small weight gain.", "propranolol", "atenolol", "metoprolol", "bisoprolol")
        k(Effect.NEUTRAL, "Trials show little or no weight change (conflicting evidence; rare reports of loss).", "levetiracetam", "keppra", "brivaracetam")
        k(Effect.NEUTRAL, "No significant weight change in trials ($D).", "lamotrigine", "sertraline", "citalopram", "escitalopram", "venlafaxine", "duloxetine")
        k(Effect.MIXED, "Weight changes as thyroid levels settle; at the right dose it shouldn't cause gain or loss.", "levothyroxine", "liothyronine")
        k(Effect.FLUID, "Water tablets: the scales drop from fluid, not fat.", "furosemide", "bumetanide", "bendroflumethiazide", "indapamide", "spironolactone")
    }

    /** UK names to the US names used on openFDA labels. */
    val US = mapOf("paracetamol" to "acetaminophen", "salbutamol" to "albuterol", "adrenaline" to "epinephrine", "glibenclamide" to "glyburide",
        "co-codamol" to "acetaminophen and codeine", "sodium valproate" to "valproate", "levothyroxine sodium" to "levothyroxine",
        "frusemide" to "furosemide", "beclometasone" to "beclomethasone", "ciclosporin" to "cyclosporine", "colecalciferol" to "cholecalciferol")

    /** "Levetiracetam 500mg twice daily, Fiasp; tresiba" → ["levetiracetam", "fiasp", "tresiba"]. */
    fun names(text: String): List<String> = text.replace(Regex("(?i)\\(?\\s*since\\s*\\d{1,2}/\\d{1,2}/\\d{4}\\s*\\)?"), " ").split(Regex("[,;/+&\\n]|\\band\\b", RegexOption.IGNORE_CASE))
        .map { part -> part.lowercase().replace(Regex("\\(.*?\\)"), " ").replace(Regex("since\\s*[\\d/]+"), " ")
            .replace(Regex("\\b\\d+(\\.\\d+)?\\s*(mg|mcg|µg|ug|g|ml|units?|iu|%)?\\b"), " ")
            .replace(Regex("\\b(tablets?|tabs?|capsules?|caps|injections?|pens?|once|twice|daily|a day|at night|morning|evening|nightly|weekly|as needed|prn|modified release|mr|xl|sr|er|cr|oral|liquid|solution)\\b"), " ")
            .replace(Regex("[^a-z\\- ]"), " ").replace(Regex("\\s+"), " ").trim() }
        .filter { it.length >= 3 }.distinct()

    /** One medicine as you've listed it. Insulin never has a dose: Leanline doesn't record or use insulin doses. */
    data class Entry(val name: String, val dose: String = "", val often: String = "", /** Started (or last changed), dd/mm/yyyy. */ val since: String = "") {
        val insulin get() = isInsulin(name)
        fun text() = listOf(name, if (insulin) "" else dose, if (insulin) "" else often, since.takeIf { sinceDay() != null }?.let { "(since $it)" } ?: "")
            .filter { it.isNotBlank() }.joinToString(" ")
        fun sinceDay(): Long? = runCatching { java.time.LocalDate.parse(since.trim(), java.time.format.DateTimeFormatter.ofPattern("d/M/yyyy")).toEpochDay() }.getOrNull()
    }
    private val SINCE = Regex("(?i)since\\s*(\\d{1,2}/\\d{1,2}/\\d{4})")
    private val DOSE = Regex("(?i)\\b\\d+(?:[.,]\\d+)?\\s*(?:mg|mcg|µg|ug|g|ml|units?|iu|%)")
    private val OFTEN = Regex("(?i)\\b(once|twice|three times|four times|1x|2x|3x|4x)\\s*(a|per)?\\s*(day|daily|week|weekly)\\b|\\b(daily|weekly|at night|in the morning|nightly|as needed|when needed|prn)\\b")

    /** "Lamotrigine 100mg twice a day, Humalog" → entries with name, dose and how often. */
    fun entries(text: String): List<Entry> = text.split(Regex("[,;\\n]")).map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { part ->
        val name = names(part).firstOrNull() ?: return@mapNotNull null
        Entry(name.replaceFirstChar { it.uppercase() }, DOSE.find(part.replace(SINCE, ""))?.value.orEmpty(), OFTEN.find(part)?.value.orEmpty(),
            SINCE.find(part)?.groupValues?.get(1).orEmpty())
    }
    fun format(list: List<Entry>) = list.filter { it.name.isNotBlank() }.joinToString(", ") { it.text() }

    fun isInsulin(name: String) = name.lowercase().let { n -> n.contains("insulin") || KNOWN[n]?.detail?.startsWith("Insulin") == true }

    /** Every medicine in the health profile: the medicines list, insulin types and type 2 medicines. */
    fun allNames(h: HealthProfile, usesInsulin: Boolean): List<String> = (names(h.medications) + names(h.type1.insulinTypes) + names(h.type2.otherMeds) +
        (if (h.type2.metformin == true) listOf("metformin") else emptyList()) +
        (if ((usesInsulin || h.type2.insulin == true) && names(h.type1.insulinTypes).none { isInsulin(it) }) listOf("insulin") else emptyList())).distinct()

    /** Where the evidence says the amount matters. Daily mg worked out from dose × times a day, only when both are clear. */
    fun doseNote(e: Entry): String? {
        val mg = Regex("(?i)(\\d+(?:[.,]\\d+)?)\\s*mg").find(e.dose)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() ?: return null
        val times = when { e.often.contains("twice", true) || e.often.contains("2x") -> 2; e.often.contains("three", true) || e.often.contains("3x") -> 3
            e.often.contains("four", true) || e.often.contains("4x") -> 4; e.often.isNotBlank() -> 1; else -> return null }
        val daily = mg * times
        return when (e.name.lowercase()) {
            "quetiapine" -> if (daily > 450) "At ${daily.toInt()} mg a day, trials found more weight gain than at lower doses (over 450 mg a day; Domecq 2015)." else null
            else -> null
        }
    }

    fun known(name: String): Known? = KNOWN[name] ?: KNOWN.entries.firstOrNull { (k, _) -> name.split(' ').contains(k) || (k.contains(' ') && name.contains(k)) }?.value

    // ---- openFDA label text ----
    private val GAIN = Regex("(?i)\\b(weight (gain|increase[d]?)|increased weight|increased appetite|appetite increased)\\b")
    private val LOSS = Regex("(?i)\\b(weight (loss|decrease[d]?)|decreased weight|decreased appetite|appetite decreased|anorexia)\\b")
    private val FLUID = Regex("(?i)(?<!angio)\\b(o?edema|fluid retention)\\b")

    /** What a label's side-effect sections say about weight, as short phrases. */
    fun fromLabel(text: String): Pair<Effect, List<String>> {
        val g = GAIN.findAll(text).map { it.value.lowercase() }.toSet()
        val l = LOSS.findAll(text).map { it.value.lowercase() }.toSet()
        val f = FLUID.findAll(text).map { it.value.lowercase().replace("oedema", "edema") }.toSet()
        val effect = when {
            g.isNotEmpty() && l.isNotEmpty() -> Effect.MIXED
            g.isNotEmpty() -> Effect.GAIN
            l.isNotEmpty() -> Effect.LOSS
            f.isNotEmpty() -> Effect.FLUID
            else -> Effect.UNKNOWN
        }
        return effect to (g + l + f).take(5)
    }

    /** Everything we know offline: trial evidence first; the rest marked for an online label check. */
    fun offline(meds: List<String>): List<Info> = meds.map { n ->
        known(n)?.let { Info(n, it.effect, it.detail, "Leanline (trial evidence)") }
            ?: Info(n, Effect.UNKNOWN, "Not in Leanline's list. Tap Look up to check its official label.", "")
    }

    /** One line for notes and Lemy: "Insulin and gliclazide can cause weight gain". */
    fun summary(infos: List<Info>): String? {
        val gain = infos.filter { it.effect == Effect.GAIN }.map { it.name }
        val loss = infos.filter { it.effect == Effect.LOSS }.map { it.name }
        val parts = listOfNotNull(gain.takeIf { it.isNotEmpty() }?.let { join(it) + " can cause weight gain" },
            loss.takeIf { it.isNotEmpty() }?.let { join(it) + " can cause weight loss" })
        return parts.takeIf { it.isNotEmpty() }?.joinToString("; ")
    }
    private fun join(l: List<String>) = l.map { it.replaceFirstChar { c -> c.uppercase() } }.let { if (it.size <= 1) it.joinToString() else it.dropLast(1).joinToString(", ") + " and " + it.last() }
}
