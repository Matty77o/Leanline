package uk.matty77o.leanline.engine

import kotlin.math.abs
import uk.matty77o.leanline.engine.LemyTips.Slot as S
import kotlin.math.roundToInt

/** One day of the person's own records, as used by patterns, data-based tips, the weekly story and the widget. */
data class DayData(
    val day: Long,
    val kcal: Double?,              // null = not logged (under 800 kcal recorded)
    val protein: Double = 0.0, val carbs: Double = 0.0, val sugars: Double = 0.0, val fibre: Double = 0.0, val satFat: Double = 0.0, val salt: Double = 0.0,
    val lateKcal: Double = 0.0,     // eaten from 20:00
    val snackKcal: Double = 0.0,
    val breakfastProtein: Double = 0.0,
    val kcalByHour: Map<Int, Double> = emptyMap(),
    val steps: Int? = null,
    val sleepH: Double? = null,
    val bedtimeMin: Int? = null,    // night clock: can be over 1440 after midnight
    val waterMl: Int = 0,
    val exerciseMin: Double = 0.0,
    val strengthSets: Int = 0,
    val weightKg: Double? = null,   // that day's normal (not after-eating) weigh-in
    val lowMoods: Int = 0, val moodCheckins: Int = 0,
    val glucoseMean: Double? = null, val tirPct: Double? = null,
    val targetKcal: Double? = null,
    val dayOfWeek: Int = 1,         // 1 = Monday
    val fat: Double = 0.0
) {
    /** Today's amount of a focus nutrient by its TodayRings name (CARBS, SUGARS, FAT, SAT_FAT, SALT, PROTEIN, FIBRE). */
    fun amount(metric: String): Double? = when (metric) { "CARBS" -> carbs; "SUGARS" -> sugars; "FAT" -> fat; "SAT_FAT" -> satFat; "SALT" -> salt
        "PROTEIN" -> protein; "FIBRE" -> fibre; else -> null } val logged get() = kcal != null }

/**
 * Patterns in the person's own data: comparisons between kinds of days (after short sleep vs normal, active vs quiet,
 * weekends vs weekdays…). Only reported with enough days on both sides and a meaningful difference, and always worded
 * as "linked with", never as cause and effect.
 */
object Patterns {
    data class Pattern(val id: String, val title: String, val detail: String, val tip: String, val strength: Double)

    private fun f0(v: Double) = String.format(java.util.Locale.UK, "%,.0f", v)
    private fun f1(v: Double) = String.format(java.util.Locale.UK, "%.1f", v)

    /** Mean of [value] on days matching [a] vs days matching [b]; null without at least [minN] days each. */
    private fun compare(days: List<DayData>, a: (DayData) -> Boolean, b: (DayData) -> Boolean, value: (DayData) -> Double?, minN: Int = 4): Triple<Double, Double, Pair<Int, Int>>? {
        val va = days.filter(a).mapNotNull(value); val vb = days.filter(b).mapNotNull(value)
        if (va.size < minN || vb.size < minN) return null
        return Triple(va.average(), vb.average(), va.size to vb.size)
    }

    fun find(days: List<DayData>, glucose: Boolean): List<Pattern> {
        val out = mutableListOf<Pattern>()
        val byDay = days.associateBy { it.day }
        fun prev(d: DayData) = byDay[d.day - 1]
        val logged = days.filter { it.logged }

        // Sleep → next day's eating
        compare(logged, { prev(it)?.sleepH?.let { s -> s < 6.5 } == true }, { prev(it)?.sleepH?.let { s -> s >= 7 } == true }, { it.kcal })?.let { (a, b, n) ->
            if (a - b >= 150) out += Pattern("sleep_kcal", "Short nights, bigger days",
                "After nights under 6½ hours' sleep you ate about ${f0(a - b)} kcal more (${f0(a)} vs ${f0(b)} kcal, ${n.first} vs ${n.second} days).",
                "On days after a short night, have your snacks ready and get some daylight early: tiredness tends to come out as hunger.", a - b)
        }
        compare(logged, { prev(it)?.sleepH?.let { s -> s < 6.5 } == true }, { prev(it)?.sleepH?.let { s -> s >= 7 } == true }, { it.snackKcal })?.let { (a, b, n) ->
            if (a - b >= 100 && out.none { it.id == "sleep_kcal" }) out += Pattern("sleep_snacks", "Tired days, more snacks",
                "Snacks were about ${f0(a - b)} kcal higher after short nights (${n.first} vs ${n.second} days).",
                "Protein at breakfast after a bad night can take the edge off snack cravings later.", a - b)
        }
        // Steps
        compare(days, { (it.steps ?: -1) >= 8000 && it.logged }, { it.steps != null && it.steps < 5000 && it.logged }, { it.snackKcal })?.let { (a, b, n) ->
            if (b - a >= 100) out += Pattern("steps_snacks", "Busy legs, fewer snacks",
                "On 8,000+ step days you snacked about ${f0(b - a)} kcal less than on days under 5,000 (${n.first} vs ${n.second} days).",
                "A walk when you feel snacky might do double duty.", b - a)
        }
        // Weekend vs weekday
        compare(logged, { it.dayOfWeek >= 6 }, { it.dayOfWeek <= 5 }, { it.kcal }, minN = 3)?.let { (a, b, n) ->
            if (a - b >= 250) out += Pattern("weekend", "Weekends run higher",
                "Weekend days averaged ${f0(a - b)} kcal more than weekdays (${f0(a)} vs ${f0(b)}).",
                "Plan one weekend treat rather than grazing all weekend: decide it on Friday.", a - b)
        }
        // Late eating → next morning's weight change
        val weighPairs = days.mapNotNull { d -> val n = byDay[d.day + 1]; if (d.logged && d.weightKg != null && n?.weightKg != null) Triple(d, n.weightKg - d.weightKg, d.kcal!!) else null }
        val late = weighPairs.filter { it.first.lateKcal >= 0.25 * it.third }.map { it.second }
        val early = weighPairs.filter { it.first.lateKcal < 0.1 * it.third }.map { it.second }
        if (late.size >= 3 && early.size >= 3 && late.average() - early.average() >= 0.2)
            out += Pattern("late_weight", "Late eating shows on the scales",
                "After evenings with a quarter or more of your food from 8pm, the next morning's weigh-in was ${f1(late.average() - early.average())} kg higher on average than after earlier eating.",
                "Most of that is water and food still in you, not fat, but finishing earlier makes mornings easier to read.", (late.average() - early.average()) * 500)
        // Mood → snacks
        compare(logged, { it.lowMoods > 0 }, { it.moodCheckins > 0 && it.lowMoods == 0 }, { it.snackKcal }, minN = 3)?.let { (a, b, n) ->
            if (a - b >= 100) out += Pattern("mood_snacks", "Low moods and snacks",
                "On days you checked in feeling low, stressed or anxious, snacks were about ${f0(a - b)} kcal higher (${n.first} vs ${n.second} days).",
                "When a low moment hits, try ${uk.matty77o.leanline.lemy.LemyName.value}'s movement suggestion first: it gives the same lift without the snack.", a - b)
        }
        // Breakfast protein → snacks
        compare(logged, { it.breakfastProtein >= 20 }, { it.breakfastProtein < 10 }, { it.snackKcal })?.let { (a, b, n) ->
            if (b - a >= 80) out += Pattern("breakfast_protein", "Protein breakfasts, calmer afternoons",
                "When breakfast had 20 g+ protein, you snacked about ${f0(b - a)} kcal less than with under 10 g (${n.first} vs ${n.second} days).",
                "Eggs, Greek yoghurt or beans on toast at breakfast seem to work for you.", b - a)
        }
        // Water → snacks
        compare(logged, { it.waterMl >= 1500 }, { it.waterMl in 1 until 1000 }, { it.snackKcal })?.let { (a, b, n) ->
            if (b - a >= 80) out += Pattern("water", "Drinking more, snacking less",
                "On days with 1.5 L+ of drinks logged, snacks were about ${f0(b - a)} kcal lower than on days under 1 L.",
                "Have a glass of water before reaching for a snack: thirst can feel like hunger.", b - a)
        }
        // Exercise compensation
        compare(logged, { it.exerciseMin >= 20 }, { it.exerciseMin == 0.0 }, { it.kcal })?.let { (a, b, n) ->
            if (a - b >= 300) out += Pattern("exercise_eat", "Workout days, hungrier days",
                "On days with a workout you ate about ${f0(a - b)} kcal more. That's fine if your target went up too, but check it's not wiping out the workout.",
                "Plan a protein-rich meal after training so the extra hunger has somewhere to go.", (a - b) / 2)
        }
        // Snack peak time
        val hourly = logged.flatMap { it.kcalByHour.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() / logged.size.coerceAtLeast(1) }
        hourly.filterKeys { it in 14..23 }.maxByOrNull { it.value }?.takeIf { it.value >= 150 && logged.size >= 7 }?.let { (h, v) ->
            out += Pattern("peak_hour", "Your hungriest hour",
                "You eat most outside meals around ${"%02d".format(h)}:00, about ${f0(v)} kcal on average.",
                "Have a planned, lighter snack ready for ${"%02d".format(h)}:00 so it isn't a decision.", v / 3)
        }
        // Glucose (only for people it applies to)
        if (glucose) {
            compare(days, { (it.steps ?: -1) >= 8000 && it.tirPct != null }, { it.steps != null && it.steps < 5000 && it.tirPct != null }, { it.tirPct })?.let { (a, b, n) ->
                if (a - b >= 5) out += Pattern("steps_tir", "Active days, steadier glucose",
                    "Time in range was ${f0(a - b)} points higher on 8,000+ step days (${f0(a)}% vs ${f0(b)}%).",
                    "A walk after your biggest meal is one of the easiest ways to keep that going.", (a - b) * 20)
            }
            compare(logged, { it.lateKcal >= 0.25 * (it.kcal ?: 1.0) && it.glucoseMean != null }, { it.lateKcal < 0.1 * (it.kcal ?: 1.0) && it.glucoseMean != null }, { it.glucoseMean }, minN = 3)?.let { (a, b, _) ->
                if (a - b >= 0.5) out += Pattern("late_glucose", "Late eating and glucose",
                    "Your average glucose was ${f1(a - b)} mmol/L higher on days with lots of late eating.",
                    "Bringing your evening meal earlier may help; follow your diabetes team's advice on carbs and insulin.", (a - b) * 200)
            }
        }
        return out.sortedByDescending { it.strength }
    }
}

/**
 * Lemy's tips from the person's own data, matched to the time of day. Each tip uses their real numbers;
 * when there isn't enough data yet the general tip library is used instead.
 */
object DataTips {
    data class Tip(val id: String, val text: String, val slot: LemyTips.Slot)

    private fun f0(v: Double) = String.format(java.util.Locale.UK, "%,.0f", v)

    /**
     * [limits] are daily targets by TodayRings name ("SUGARS" to 30.0 …). [focus] is what's in the big ring on Today:
     * tips about it are made for any time of day and come first.
     */
    fun make(days: List<DayData>, proteinTarget: Double?, patterns: List<Patterns.Pattern>, today: DayData?,
             limits: Map<String, Double> = emptyMap(), focus: String? = null): List<Tip> {
        val out = mutableListOf<Tip>()
        val logged = days.filter { it.logged }
        if (logged.size >= 3) {
            fun avg(k: String) = logged.mapNotNull { it.amount(k) }.average()
            limits["SUGARS"]?.let { t -> val a = avg("SUGARS"); if (a > t || focus == "SUGARS") out += Tip("d_sugar",
                "Sugar's averaged ${f0(a)} g a day against your ${f0(t)} g. " + if (a > t) "Swapping one sugary drink or snack for fruit, nuts or yoghurt is the quickest win." else "Nicely under. Keep it up.",
                if (focus == "SUGARS") S.ANY else S.AFTERNOON) }
            limits["FAT"]?.let { t -> val a = avg("FAT"); if (a > t || focus == "FAT") out += Tip("d_fat",
                "Fat's averaged ${f0(a)} g a day against your ${f0(t)} g. " + if (a > t) "Grilling or air-frying instead of frying, and leaner mince, make a big difference." else "Well within. Nice.",
                if (focus == "FAT") S.ANY else S.BEFORE_MEAL) }
            limits["SAT_FAT"]?.let { t -> val a = avg("SAT_FAT"); if (a > t || focus == "SAT_FAT") out += Tip("d_satfat",
                "Saturates have averaged ${f0(a)} g a day against ${f0(t)} g. " + if (a > t) "Butter, cheese, fatty meat and pastry are the usual sources: try a little less of one." else "Under your limit. Good.",
                if (focus == "SAT_FAT") S.ANY else S.BEFORE_MEAL) }
            limits["SALT"]?.let { t -> val a = avg("SALT"); if (a > t || focus == "SALT") out += Tip("d_salt",
                "Salt's averaged ${String.format(java.util.Locale.UK, "%.1f", a)} g a day against ${String.format(java.util.Locale.UK, "%.1f", t)} g. " + if (a > t) "Stock, gravy, sauces and ready meals hide a lot: taste before adding more." else "Under your limit. Good.",
                if (focus == "SALT") S.ANY else S.BEFORE_MEAL) }
            limits["CARBS"]?.let { t -> if (focus == "CARBS") { val a = avg("CARBS"); out += Tip("d_carbs",
                "Carbs have averaged ${f0(a)} g a day against your ${f0(t)} g target. Pairing carbs with protein or fibre helps you stay full for longer.", S.ANY) } }
        }
        if (logged.size >= 3) {
            val prot = logged.map { it.protein }.average()
            if (proteinTarget != null && prot < proteinTarget * 0.85) {
                val bp = logged.map { it.breakfastProtein }.average()
                out += Tip("d_prot_morning", "You've averaged ${f0(prot)} g protein a day against ${f0(proteinTarget)} g. Breakfast has been about ${f0(bp)} g: an egg or Greek yoghurt would close a lot of that gap.", S.MORNING)
            }
            val fib = logged.map { it.fibre }.average()
            if (fib < 20) out += Tip("d_fibre", "Fibre's been about ${f0(fib)} g a day (aim 30 g). Adding beans, lentils or a second veg to tonight's meal is an easy win.", S.BEFORE_MEAL)
            val late = logged.map { it.lateKcal }.average()
            if (late >= 250) out += Tip("d_late", "You've been eating about ${f0(late)} kcal after 8pm on average. Decide now what (if anything) you'll have later.", S.EVENING)
            val snacks = logged.map { it.snackKcal }.average()
            if (snacks >= 300) out += Tip("d_snacks", "Snacks have averaged ${f0(snacks)} kcal a day. Swapping one for fruit or a yoghurt could save around ${f0(snacks / 3)} kcal.", S.AFTERNOON)
            val over = logged.count { d -> d.targetKcal != null && d.kcal!! > d.targetKcal * 1.1 }
            if (over >= 3) out += Tip("d_over", "You went over your target on $over of the last ${logged.size} logged days. Planning tomorrow's meals tonight helps most people.", S.EVENING)
        }
        val steps = days.mapNotNull { it.steps }
        if (steps.size >= 3) {
            val avg = steps.average()
            if (avg < 7000) out += Tip("d_steps", "Your steps have averaged ${f0(avg)} a day. A 10-minute walk after lunch adds about 1,000.", S.AFTERNOON)
        }
        val sleep = days.mapNotNull { it.sleepH }
        if (sleep.size >= 3 && sleep.average() < 7) {
            val bed = days.mapNotNull { it.bedtimeMin }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()?.let { (it % 1440 + 1440) % 1440 }
            out += Tip("d_sleep", "You've averaged ${Hm.of(sleep.average(), true)} of sleep" +
                (bed?.let { ", usually in bed around ${"%02d:%02d".format(it / 60, it % 60)}" } ?: "") + ". Even 15 minutes earlier tonight helps.", S.BEDTIME)
        }
        val water = days.filter { it.waterMl > 0 }.map { it.waterMl }
        if (water.size >= 3 && water.average() < 1500) out += Tip("d_water", "Drinks have averaged ${f0(water.average())} ml a day. A glass now gets you ahead.", S.MORNING)
        patterns.take(3).forEach { p ->
            val slot = when (p.id) { "sleep_kcal", "sleep_snacks", "breakfast_protein", "water" -> S.MORNING; "peak_hour", "steps_snacks", "mood_snacks" -> S.AFTERNOON
                "late_weight", "late_glucose", "weekend" -> S.EVENING; "exercise_eat" -> S.BEFORE_MEAL; else -> S.ANY }
            out += Tip("p_${p.id}", "${p.detail} ${p.tip}", slot)
        }
        // Tips about the main focus first.
        val key = mapOf("SUGARS" to "sugar", "FAT" to "_fat", "SAT_FAT" to "satfat", "SALT" to "salt", "CARBS" to "carbs", "PROTEIN" to "prot", "FIBRE" to "fibre", "STEPS" to "steps", "WATER" to "water")[focus]
        return if (key == null) out else out.sortedBy { if (it.id.contains(key)) 0 else 1 }
    }

    /** The tip for now: a data tip for this time of day if there is one (rotating), otherwise null (use the library). */
    fun pick(tips: List<Tip>, slot: LemyTips.Slot, recent: Collection<String>, seed: Long): Tip? {
        val c = tips.filter { it.slot == slot || it.slot == LemyTips.Slot.ANY }.let { l ->
            // Focus tips (made for any time of day) get picked half the time, so the main focus comes up often.
            val any = l.filter { it.slot == LemyTips.Slot.ANY && it.id.startsWith("d_") }; if (any.isNotEmpty() && seed % 2 == 0L) any else l }
        val fresh = c.filter { it.id !in recent }.ifEmpty { c }
        if (fresh.isEmpty()) return null
        return fresh[((seed % fresh.size) + fresh.size).toInt() % fresh.size]
    }
}

/** Everything Lemy's weekly story needs, from one week of the person's own data. */
object WeekSummary {
    data class Week(
        val from: Long, val to: Long,
        val loggedDays: Int, val avgKcal: Double?, val targetKcal: Double?, val onTargetDays: Int,
        val bestDay: DayData?, val avgProtein: Double?, val targetProtein: Double?, val avgFibre: Double?,
        val totalSteps: Int, val stepDays: Int, val bestStepsDay: DayData?, val exerciseMin: Double, val workouts: Int, val strengthSets: Int,
        val weightStart: Double?, val weightEnd: Double?, val avgSleep: Double?, val moodCheckins: Int, val lowMoods: Int,
        val avgTir: Double?, val avgGlucose: Double?, val waterAvg: Double?,
        val prev: Week? = null
    ) {
        val weightChange get() = if (weightStart != null && weightEnd != null) weightEnd - weightStart else null
    }

    fun build(days: List<DayData>, from: Long, to: Long, targetProtein: Double?, prevDays: List<DayData> = emptyList()): Week {
        val w = days.filter { it.day in from..to }
        val logged = w.filter { it.logged }
        val weighs = w.filter { it.weightKg != null }.sortedBy { it.day }
        val prev = if (prevDays.isNotEmpty()) build(prevDays, from - 7, to - 7, targetProtein) else null
        return Week(from, to, logged.size, logged.map { it.kcal!! }.takeIf { it.isNotEmpty() }?.average(),
            logged.mapNotNull { it.targetKcal }.takeIf { it.isNotEmpty() }?.average(),
            logged.count { d -> d.targetKcal != null && abs(d.kcal!! - d.targetKcal) <= d.targetKcal * 0.1 || (d.targetKcal != null && d.kcal!! < d.targetKcal) },
            // Best day: closest to target with good protein
            logged.filter { it.targetKcal != null }.minByOrNull { d -> abs(d.kcal!! - d.targetKcal!!) - (targetProtein?.let { p -> minOf(d.protein, p) } ?: 0.0) },
            logged.map { it.protein }.takeIf { it.isNotEmpty() }?.average(), targetProtein, logged.map { it.fibre }.takeIf { it.isNotEmpty() }?.average(),
            w.sumOf { it.steps ?: 0 }, w.count { it.steps != null }, w.filter { it.steps != null }.maxByOrNull { it.steps!! },
            w.sumOf { it.exerciseMin }, w.count { it.exerciseMin > 0 }, w.sumOf { it.strengthSets },
            weighs.firstOrNull()?.weightKg, weighs.lastOrNull()?.takeIf { weighs.size >= 2 }?.weightKg,
            w.mapNotNull { it.sleepH }.takeIf { it.isNotEmpty() }?.average(), w.sumOf { it.moodCheckins }, w.sumOf { it.lowMoods },
            w.mapNotNull { it.tirPct }.takeIf { it.isNotEmpty() }?.average(), w.mapNotNull { it.glucoseMean }.takeIf { it.isNotEmpty() }?.average(),
            w.filter { it.waterMl > 0 }.map { it.waterMl.toDouble() }.takeIf { it.isNotEmpty() }?.average(), prev)
    }
}
