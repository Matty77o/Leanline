package uk.matty77o.leanline.engine

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lemy's stories: short full-screen "tours" built only from the person's own records.
 * Daily: one at the start of the day (yesterday + today's focus) and one at the end (today + tomorrow).
 * Weekly: a detailed look back at the last 7 days.
 * Nothing here gives insulin, medication or treatment advice.
 */
object LemyStory {
    enum class Tone { WELCOME, FOOD, MOVE, SLEEP, DRINK, MOOD, WEIGHT, GLUCOSE, PATTERN, WIN, FOCUS, OUTRO, CHRISTMAS, NEW_YEAR, PERSONA }
    /** Moving decorations drawn over a page. */
    enum class Effect { NONE, SNOW, CONFETTI, FIREWORKS, SPARKLE }
    /** Sounds the app makes itself (no recordings): a soft chime, a rising sparkle, sleigh bells with Jingle Bells, a fanfare, fireworks. */
    enum class Sound { NONE, CHIME, SPARKLE, JINGLE, FANFARE, FIREWORKS }
    data class Page(val tone: Tone, val emoji: String, val kicker: String, val headline: String, val body: String,
                    val stat: String? = null, val statLabel: String? = null, val bullets: List<String> = emptyList(),
                    val effect: Effect = Effect.NONE, val sound: Sound = Sound.NONE)
    data class Story(val kind: Kind, val title: String, val subtitle: String, val pages: List<Page>)
    enum class Kind { MORNING, EVENING, WEEK, YEAR }

    private val dm = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)
    private fun f0(v: Double) = String.format(Locale.UK, "%,.0f", v)
    private fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)
    private fun kg(v: Double) = String.format(Locale.UK, "%.2f kg", v)
    private fun hm(min: Int) = ((min % 1440 + 1440) % 1440).let { "%02d:%02d".format(it / 60, it % 60) }
    private fun hi(name: String?) = name?.trim()?.takeIf { it.isNotEmpty() }?.let { ", $it" } ?: ""

    data class Context(
        val name: String?, val proteinTarget: Double?, val waterTarget: Int?, val stepGoal: Int = 10_000,
        val glucose: Boolean, val patterns: List<Patterns.Pattern>, val tips: List<DataTips.Tip>, val bedPlan: Int? = null,
        val focus: String? = null, val focusTarget: Double? = null,     // what's in the big ring on Today (e.g. "SUGARS")
        /** Every weigh-in as (day, kg), oldest first, for "On this day". */
        val weighIns: List<Pair<Long, Double>> = emptyList()
    )

    // ---------- Morning ----------
    fun morning(days: List<DayData>, today: Long, c: Context): Story {
        val by = days.associateBy { it.day }
        val y = by[today - 1]; val t = by[today]
        val pages = mutableListOf<Page>()
        pages += Page(Tone.WELCOME, "🌅", "Good morning", "Morning${hi(c.name)}!", "Here's how yesterday went, what I've noticed in your data, and one thing to focus on today.")
        pages += foodPage(y, c, "Yesterday", past = true)
        t?.sleepH?.let { h ->
            val avg = days.filter { it.day in today - 7 until today }.mapNotNull { it.sleepH }.takeIf { it.size >= 3 }?.average()
            pages += Page(Tone.SLEEP, "😴", "Last night", when { h >= 7 -> "A good night's sleep"; h >= 6 -> "A bit short on sleep"; else -> "A short night" },
                (if (h < 6.5) "Short nights tend to make hunger louder the next day, so have something with protein for breakfast and keep snacks you're happy with to hand. " else "Well rested days are usually easier food days. ") +
                    (avg?.let { "Your 7-day average is ${Hm.of(it, true)}." } ?: ""), stat = Hm.of(h), statLabel = "sleep")
        }
        y?.let { d -> movePage(d, c, "Yesterday")?.let { pages += it } }
        weightPage(days, today)?.let { pages += it }
        onThisDay(c.weighIns, today)?.let { pages += it }
        c.patterns.firstOrNull()?.let { p -> pages += patternPage(p) }
        val focus = c.tips.firstOrNull { it.slot == LemyTips.Slot.MORNING } ?: c.tips.firstOrNull { it.slot == LemyTips.Slot.ANY } ?: c.tips.firstOrNull()
        pages += Page(Tone.FOCUS, "🎯", "Today's focus", focus?.let { "One thing for today" } ?: "Keep it simple today",
            focus?.text ?: "Log your meals as you go and get some daylight early. The more you log, the more I can tailor this to you.")
        pages += Page(Tone.OUTRO, "🐆", "That's your morning", "Have a good day${hi(c.name)}", "I'll be back this evening with how today went.")
        return Story(Kind.MORNING, "${uk.matty77o.leanline.lemy.LemyName.value}'s morning insights", LocalDate.ofEpochDay(today).format(dm), pages)
    }

    // ---------- Evening ----------
    fun evening(days: List<DayData>, today: Long, c: Context): Story {
        val by = days.associateBy { it.day }
        val t = by[today]
        val pages = mutableListOf<Page>()
        pages += Page(Tone.WELCOME, "🌙", "Good evening", "Evening${hi(c.name)}", "Here's your day in numbers, what went well, and a plan for tomorrow.")
        pages += foodPage(t, c, "Today", past = false)
        t?.let { d -> movePage(d, c, "Today")?.let { pages += it } }
        t?.takeIf { it.waterMl > 0 }?.let { d ->
            val target = c.waterTarget
            pages += Page(Tone.DRINK, "💧", "Drinks", if (target != null && d.waterMl >= target) "Drinks target reached" else "Drinks today",
                if (target != null && d.waterMl < target) "A glass with dinner gets you closer to ${f0(target.toDouble())} ml. Not too much right before bed." else "Nice work keeping hydrated.",
                stat = "${f0(d.waterMl.toDouble())} ml", statLabel = target?.let { "of ${f0(it.toDouble())} ml" })
        }
        t?.takeIf { it.moodCheckins > 0 }?.let { d ->
            pages += Page(Tone.MOOD, if (d.lowMoods > 0) "💛" else "😊", "How you felt",
                if (d.lowMoods > 0) "A tougher day" else "Feeling okay today",
                if (d.lowMoods > 0) "You told me you felt low, stressed or anxious ${if (d.lowMoods == 1) "once" else "${d.lowMoods} times"} today. Be kind to yourself tonight. Saying how you feel out loud really does help."
                else "Thanks for checking in ${d.moodCheckins} time${if (d.moodCheckins == 1) "" else "s"}.")
        }
        val wins = dayWins(t, c)
        pages += Page(Tone.WIN, "🏆", "What went well", if (wins.isEmpty()) "You showed up" else "Today's wins",
            if (wins.isEmpty()) "Even opening the app and checking in counts. Tomorrow's a fresh start." else "", bullets = wins)
        val tip = c.tips.firstOrNull { it.slot == LemyTips.Slot.EVENING || it.slot == LemyTips.Slot.BEDTIME } ?: c.tips.firstOrNull()
        pages += Page(Tone.FOCUS, "🗓️", "For tomorrow", "One thing to try", tip?.text ?: gapTip(days, today, c))
        val bed = c.bedPlan ?: days.filter { it.day in today - 7..today }.mapNotNull { it.bedtimeMin }.takeIf { it.size >= 3 }?.average()?.roundToInt()?.minus(15)
        pages += Page(Tone.SLEEP, "🛏️", "Wind down", bed?.let { "Aim for bed around ${hm(it)}" } ?: "Wind down soon",
            "Stop eating a couple of hours before bed, dim the lights and put the phone down 30 minutes before. Better sleep makes tomorrow's food easier.")
        pages += Page(Tone.OUTRO, "🐆", "That's your day", "Night${hi(c.name)}", "See you in the morning.")
        return Story(Kind.EVENING, "${uk.matty77o.leanline.lemy.LemyName.value}'s evening insights", LocalDate.ofEpochDay(today).format(dm), pages)
    }

    // ---------- Week ----------
    fun week(days: List<DayData>, w: WeekSummary.Week, c: Context): Story {
        val pages = mutableListOf<Page>()
        val range = "${LocalDate.ofEpochDay(w.from).format(dm)} – ${LocalDate.ofEpochDay(w.to).format(dm)}"
        pages += Page(Tone.WELCOME, "📅", "Your week", "${uk.matty77o.leanline.lemy.LemyName.value}'s week${hi(c.name)}", "A look back at $range from everything you logged: food, movement, weight, sleep and mood${if (c.glucose) ", plus glucose" else ""}.",
            stat = "${w.loggedDays}/7", statLabel = "days logged")
        if (w.avgKcal != null) {
            val vs = w.prev?.avgKcal?.let { p -> val d = w.avgKcal - p; if (abs(d) >= 30) " That's ${f0(abs(d))} kcal ${if (d < 0) "less" else "more"} a day than the week before." else " About the same as the week before." } ?: ""
            pages += Page(Tone.FOOD, "🍽️", "Food", "${w.onTargetDays} of ${w.loggedDays} days on target",
                (w.targetKcal?.let { "You averaged ${f0(w.avgKcal)} kcal a day against a target of about ${f0(it)}." } ?: "You averaged ${f0(w.avgKcal)} kcal a day.") + vs,
                stat = f0(w.avgKcal), statLabel = "kcal a day")
        } else pages += Page(Tone.FOOD, "🍽️", "Food", "Not much food logged", "Log at least a few full days next week and I can show you much more.")
        w.bestDay?.let { b ->
            pages += Page(Tone.WIN, "⭐", "Best day", LocalDate.ofEpochDay(b.day).format(DateTimeFormatter.ofPattern("EEEE", Locale.UK)),
                "${f0(b.kcal ?: 0.0)} kcal${b.targetKcal?.let { " (target ${f0(it)})" } ?: ""} with ${f0(b.protein)} g protein" +
                    (b.steps?.let { " and ${f0(it.toDouble())} steps" } ?: "") + ". Whatever you did that day is worth repeating.")
        }
        if (w.avgProtein != null) {
            val tp = w.targetProtein
            pages += Page(Tone.FOOD, "🥚", "Protein and fibre",
                if (tp != null && w.avgProtein >= tp * 0.9) "Protein on point" else "Protein could go higher",
                (tp?.let { "Protein averaged ${f0(w.avgProtein)} g a day against ${f0(it)} g. " } ?: "Protein averaged ${f0(w.avgProtein)} g a day. ") +
                    (w.avgFibre?.let { "Fibre averaged ${f0(it)} g (aim for 30 g)." } ?: ""),
                stat = "${f0(w.avgProtein)} g", statLabel = "protein a day")
        }
        if (w.stepDays > 0 || w.workouts > 0) {
            val bullets = buildList {
                if (w.stepDays > 0) add("${f0(w.totalSteps.toDouble())} steps (${f0(w.totalSteps.toDouble() / w.stepDays)} a day)")
                w.prev?.takeIf { it.stepDays > 0 && w.stepDays > 0 }?.let { p -> val d = w.totalSteps / w.stepDays - p.totalSteps / p.stepDays
                    if (abs(d) >= 300) add("${f0(abs(d).toDouble())} ${if (d > 0) "more" else "fewer"} steps a day than the week before") }
                if (w.workouts > 0) add("${w.workouts} day${if (w.workouts == 1) "" else "s"} with exercise, ${f0(w.exerciseMin)} minutes in all")
                if (w.strengthSets > 0) add("${w.strengthSets} strength sets")
                w.bestStepsDay?.let { add("Most steps: ${LocalDate.ofEpochDay(it.day).format(DateTimeFormatter.ofPattern("EEEE", Locale.UK))} (${f0(it.steps!!.toDouble())})") }
            }
            pages += Page(Tone.MOVE, "👟", "Movement", if (w.workouts >= 3) "An active week" else "Your movement", "", bullets = bullets)
        }
        w.weightChange?.let { ch ->
            pages += Page(Tone.WEIGHT, "⚖️", "Weight", when { ch <= -0.1 -> "Down ${kg(-ch)}"; ch >= 0.1 -> "Up ${kg(ch)}"; else -> "Holding steady" },
                "From ${kg(w.weightStart!!)} to ${kg(w.weightEnd!!)} on your scales (empty-stomach weigh-ins where you told me). " +
                    if (ch > 0.1) "Day-to-day weight moves with water, salt and food still in you, so one week up isn't a reason to worry." else "Keep it going.",
                stat = (if (ch <= 0) "−" else "+") + kg(abs(ch)))
        }
        if (w.avgSleep != null || w.moodCheckins > 0) {
            pages += Page(Tone.SLEEP, "😴", "Sleep and mood", w.avgSleep?.let { "${Hm.of(it)} a night" } ?: "How you felt",
                (w.avgSleep?.let { if (it < 7) "A little under the 7 hours most adults need. Even 15 minutes earlier helps. " else "Good going on sleep. " } ?: "") +
                    if (w.moodCheckins > 0) "You checked in ${w.moodCheckins} times and felt low, stressed or anxious ${w.lowMoods} time${if (w.lowMoods == 1) "" else "s"}." else "")
        }
        if (c.glucose && (w.avgTir != null || w.avgGlucose != null)) {
            pages += Page(Tone.GLUCOSE, "🩸", "Glucose", w.avgTir?.let { "${f0(it)}% time in range" } ?: "Glucose this week",
                (w.avgGlucose?.let { "Average ${f1(it)} mmol/L. " } ?: "") + (w.prev?.avgTir?.let { p -> w.avgTir?.let { "Last week: ${f0(p)}%. " } } ?: "") +
                    "Shown for context only. Talk to your diabetes team about any changes to your treatment.")
        }
        c.patterns.take(2).forEach { pages += patternPage(it) }
        val wins = buildList {
            if (w.loggedDays >= 5) add("Logged ${w.loggedDays} days")
            if (w.onTargetDays >= 4) add("${w.onTargetDays} days on target")
            if (w.avgProtein != null && w.targetProtein != null && w.avgProtein >= w.targetProtein * 0.9) add("Hit your protein")
            if (w.workouts >= 3) add("${w.workouts} exercise days")
            w.weightChange?.takeIf { it <= -0.1 }?.let { add("${kg(-it)} down on the scales") }
            w.prev?.let { p -> if (w.avgKcal != null && p.avgKcal != null && w.avgKcal < p.avgKcal - 50) add("Ate less than the week before") }
        }
        pages += Page(Tone.WIN, "🏆", "Wins", if (wins.isEmpty()) "You kept going" else "This week's wins", if (wins.isEmpty()) "Showing up is the hardest part, and you did." else "", bullets = wins)
        val next = c.tips.take(3).map { it.text }
        pages += Page(Tone.FOCUS, "🎯", "Next week", "Focus for next week", if (next.isEmpty()) gapTip(days, w.to, c) else "", bullets = next)
        pages += Page(Tone.OUTRO, "🐆", "That's your week", "Proud of you${hi(c.name)}", "Export this as a PDF or share it, and I'll have a new one next Sunday.")
        return Story(Kind.WEEK, "${uk.matty77o.leanline.lemy.LemyName.value}'s week", range, pages)
    }

    // ---------- Shared pieces ----------
    private fun foodPage(d: DayData?, c: Context, label: String, past: Boolean): Page {
        if (d == null || d.kcal == null) return Page(Tone.FOOD, "🍽️", label, if (past) "Not fully logged" else "Not much logged yet",
            if (past) "No problem. The more days you log, the better I can spot what helps you." else "Log what you've eaten today and I'll fill in the picture.")
        // Main focus isn't calories: lead with that instead.
        val fv = c.focus?.let { d.amount(it) }; val ft = c.focusTarget
        if (fv != null && ft != null && ft > 0) {
            val name = when (c.focus) { "SUGARS" -> "Sugar"; "SAT_FAT" -> "Saturates"; else -> c.focus.lowercase().replaceFirstChar { it.uppercase() } }
            val goal = c.focus in setOf("PROTEIN", "FIBRE")
            val head = when { goal && fv >= ft * 0.9 -> "$name target hit"; goal -> "$name: ${f0(fv)} of ${f0(ft)} g"
                fv <= ft -> "$name within your limit"; else -> "${f0(fv - ft)} g ${name.lowercase()} over" }
            return Page(Tone.FOOD, "🍽️", label, head, "${f0(d.kcal)} kcal" + (d.targetKcal?.let { " of ${f0(it)}" } ?: "") + " in all." +
                (if (d.lateKcal >= 300) " About ${f0(d.lateKcal)} kcal came after 8pm." else ""),
                stat = "${f0(fv)} g", statLabel = "${name.lowercase()} of ${f0(ft)} g")
        }
        val tgt = d.targetKcal
        val head = when {
            tgt == null -> "${f0(d.kcal)} kcal"
            d.kcal <= tgt * 1.05 -> if (past) "On target" else "Within your target"
            else -> "${f0(d.kcal - tgt)} kcal over"
        }
        val protein = c.proteinTarget?.let { p -> if (d.protein >= p * 0.9) " Protein was great at ${f0(d.protein)} g." else " Protein was ${f0(d.protein)} g of ${f0(p)} g." } ?: ""
        val late = if (d.lateKcal >= 300) " About ${f0(d.lateKcal)} kcal came after 8pm." else ""
        return Page(Tone.FOOD, "🍽️", label, head, (protein + late).trim().ifEmpty { if (tgt != null && d.kcal <= tgt) "${f0(tgt - d.kcal)} kcal to spare." else "" },
            stat = f0(d.kcal), statLabel = tgt?.let { "of ${f0(it)} kcal" } ?: "kcal")
    }

    private fun movePage(d: DayData, c: Context, label: String): Page? {
        if (d.steps == null && d.exerciseMin <= 0) return null
        val s = d.steps ?: 0
        return Page(Tone.MOVE, "👟", label, when { s >= c.stepGoal -> "Step goal smashed"; s >= c.stepGoal * 0.7 -> "Nearly at your step goal"; d.exerciseMin > 0 -> "You got moving"; else -> "A quieter day" },
            (if (d.exerciseMin > 0) "${f0(d.exerciseMin)} minutes of exercise. " else "") + if (s < c.stepGoal * 0.7) "A 10-minute walk adds about 1,000 steps." else "",
            stat = d.steps?.let { f0(it.toDouble()) }, statLabel = d.steps?.let { "of ${f0(c.stepGoal.toDouble())} steps" })
    }

    private fun weightPage(days: List<DayData>, today: Long): Page? {
        val w = days.filter { it.weightKg != null && it.day <= today }.sortedBy { it.day }
        val last = w.lastOrNull() ?: return null
        if (last.day < today - 1) return null
        val ref = w.lastOrNull { it.day <= last.day - 6 } ?: return null
        val ch = last.weightKg!! - ref.weightKg!!
        return Page(Tone.WEIGHT, "⚖️", "Your scales", when { ch <= -0.1 -> "Down ${kg(-ch)} in a week"; ch >= 0.1 -> "Up ${kg(ch)} on last week"; else -> "Steady this week" },
            "Latest ${kg(last.weightKg)}, compared with ${kg(ref.weightKg)} on ${LocalDate.ofEpochDay(ref.day).format(dm)}." +
                if (ch > 0.1) " Water and food still in you can easily move this; look at the trend over a few weeks." else "", stat = kg(last.weightKg))
    }

    /**
     * "On this day": your weight a year, six months or a month ago today (within 3 days), next to your latest.
     * Only when there's a recent weigh-in to compare with, and never with a scolding tone if it's gone up.
     */
    fun onThisDay(weighIns: List<Pair<Long, Double>>, today: Long): Page? {
        val latest = weighIns.lastOrNull { it.first <= today }?.takeIf { it.first >= today - 7 } ?: return null
        val anchors = listOf(365 to "A year ago today", 182 to "Six months ago today", 91 to "Three months ago today", 30 to "A month ago today")
        for ((back, label) in anchors) {
            val then = weighIns.filter { kotlin.math.abs(it.first - (today - back)) <= 3 }.minByOrNull { kotlin.math.abs(it.first - (today - back)) } ?: continue
            val ch = latest.second - then.second
            return Page(Tone.WEIGHT, "📅", "On this day", label,
                "You weighed ${kg(then.second)} on ${LocalDate.ofEpochDay(then.first).format(dm)}. Your latest weigh-in is ${kg(latest.second)}. " +
                    when {
                        ch <= -0.5 -> "That's ${kg(-ch)} lighter. Look how far you've come."
                        ch >= 0.5 -> "That's ${kg(ch)} more. Weight goes up and down over months; what matters is where the trend heads from here."
                        else -> "Steady over that time, which counts as a win too."
                    },
                stat = if (kotlin.math.abs(ch) >= 0.5) (if (ch < 0) "−" else "+") + kg(kotlin.math.abs(ch)) else kg(latest.second),
                statLabel = if (kotlin.math.abs(ch) >= 0.5) "since then" else "now",
                effect = if (ch <= -2.0) Effect.SPARKLE else Effect.NONE)
        }
        return null
    }

    private fun patternPage(p: Patterns.Pattern) = Page(Tone.PATTERN, "🔍", "A pattern in your data", p.title, p.detail, bullets = listOf(p.tip))

    private fun dayWins(d: DayData?, c: Context): List<String> {
        d ?: return emptyList()
        return buildList {
            if (d.kcal != null && d.targetKcal != null && d.kcal <= d.targetKcal * 1.05) add("Stayed within your calories")
            c.proteinTarget?.let { if (d.protein >= it * 0.9) add("Hit your protein (${f0(d.protein)} g)") }
            if ((d.steps ?: 0) >= c.stepGoal) add("${f0(d.steps!!.toDouble())} steps") else if ((d.steps ?: 0) >= 7000) add("${f0(d.steps!!.toDouble())} steps, a good active day")
            if (d.exerciseMin > 0) add("${f0(d.exerciseMin)} minutes of exercise")
            c.waterTarget?.let { if (d.waterMl >= it) add("Drinks target reached") }
            if (d.fibre >= 25) add("${f0(d.fibre)} g fibre")
            if (d.kcal != null && d.lateKcal < 100) add("Nothing much after 8pm")
        }
    }

    private fun gapTip(days: List<DayData>, today: Long, c: Context): String {
        val recent = days.filter { it.day in today - 6..today }
        val logged = recent.filter { it.logged }
        return when {
            logged.size < 3 -> "Log every meal tomorrow, even the small bits. It's the quickest way to see what's working."
            c.proteinTarget != null && logged.map { it.protein }.average() < c.proteinTarget * 0.85 -> "Add a protein food to breakfast: eggs, Greek yoghurt or skyr."
            recent.mapNotNull { it.steps }.let { it.isNotEmpty() && it.average() < 7000 } -> "Take a 10-minute walk after lunch."
            else -> "Plan tomorrow's meals tonight so the easy choice is the right one."
        }
    }
}
