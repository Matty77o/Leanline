package uk.matty77o.leanline.engine

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import uk.matty77o.leanline.engine.LemyStory.Effect
import uk.matty77o.leanline.engine.LemyStory.Page
import uk.matty77o.leanline.engine.LemyStory.Sound
import uk.matty77o.leanline.engine.LemyStory.Tone

/**
 * Lemy Wrapped: the person's year in Leanline, like a music app's year in review.
 * Every number comes from their own records. Nothing is estimated or compared with made-up values.
 */
object LemyYear {
    data class Input(
        val year: Int, val name: String?, val firstDay: Long, val lastDay: Long,
        val daysLogged: Int, val mealsLogged: Int, val kcalLogged: Double,
        val topFoods: List<Pair<String, Int>>, val favouriteMeal: String?,
        val avgKcal: Double?, val onTargetDays: Int, val proteinAvg: Double?, val proteinTarget: Double?,
        val breakfastProteinAvg: Double?, val lateShare: Double?,
        val totalSteps: Long, val stepDays: Int, val bestSteps: Pair<Long, Int>?, val distanceKm: Double?,
        val workouts: Int, val exerciseMin: Double, val topExercise: String?, val strengthSets: Int,
        val weightFirst: Pair<Long, Double>?, val weightLast: Pair<Long, Double>?,
        val avgSleep: Double?, val bestSleep: Pair<Long, Double>?,
        val moodCheckins: Int, val topMood: Pair<String, String>?,   // emoji to label
        val longestStreak: Int, val drinksLitres: Double,
        val glucose: Boolean, val avgTir: Double?,
        val pattern: Patterns.Pattern?, val nextFocus: String?
    )

    data class Persona(val title: String, val emoji: String, val why: String)

    private val dm = DateTimeFormatter.ofPattern("d MMMM", Locale.UK)
    private fun f0(v: Double) = String.format(Locale.UK, "%,.0f", v)
    private fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)
    private fun day(d: Long) = LocalDate.ofEpochDay(d).format(dm)
    private fun hi(n: String?) = n?.trim()?.takeIf { it.isNotEmpty() }?.let { ", $it" } ?: ""

    /** A fun title from how the year actually went. */
    fun persona(i: Input): Persona {
        val avgSteps = if (i.stepDays > 0) i.totalSteps.toDouble() / i.stepDays else 0.0
        val weeks = ((i.lastDay - i.firstDay + 1) / 7.0).coerceAtLeast(1.0)
        return when {
            i.longestStreak >= 14 -> Persona("The Steady Logger", "📒", "You logged ${i.longestStreak} days in a row. That kind of habit is what changes things.")
            i.proteinAvg != null && i.proteinTarget != null && i.proteinAvg >= i.proteinTarget * 0.9 -> Persona("The Protein Pro", "🥚", "You averaged ${f0(i.proteinAvg)} g of protein a day. Your muscles thank you.")
            i.workouts / weeks >= 3 -> Persona("The Mover", "🏃", "${i.workouts} workouts: more than three a week on average.")
            avgSteps >= 9000 -> Persona("The Wanderer", "🥾", "You averaged ${f0(avgSteps)} steps a day.")
            (i.breakfastProteinAvg ?: 0.0) >= 20 -> Persona("The Early Bird", "🌅", "Your breakfasts averaged ${f0(i.breakfastProteinAvg!!)} g of protein. Great start to the day.")
            (i.lateShare ?: 0.0) >= 0.25 -> Persona("The Night Owl", "🦉", "About ${f0(i.lateShare!! * 100)}% of your food came after 8pm. Next year: let's move a bit of that earlier.")
            else -> Persona("The Fresh Starter", "🌱", "You've started something new this year, and that's the hardest bit.")
        }
    }

    fun story(i: Input): LemyStory.Story {
        val pages = mutableListOf<Page>()
        val since = if (i.firstDay > LocalDate.of(i.year, 1, 1).toEpochDay()) "Since ${day(i.firstDay)}" else "This year"
        pages += Page(Tone.CHRISTMAS, "🎄", "${uk.matty77o.leanline.lemy.LemyName.value} Wrapped ${i.year}", "Your ${i.year}${hi(i.name)}!",
            "$since you've been busy. Let's look back at it together. Turn your sound on 🔔", effect = Effect.SNOW, sound = Sound.JINGLE)
        if (i.daysLogged > 0) pages += Page(Tone.FOOD, "📒", "You showed up", "${i.daysLogged} days logged",
            "${f0(i.mealsLogged.toDouble())} things logged in all, adding up to ${f0(i.kcalLogged)} kcal tracked." +
                (i.avgKcal?.let { " On full days you averaged ${f0(it)} kcal." } ?: ""),
            stat = i.daysLogged.toString(), statLabel = "days", sound = Sound.CHIME)
        if (i.topFoods.isNotEmpty()) pages += Page(Tone.FOOD, "🍽️", "Your top foods", "Your number one: ${i.topFoods.first().first}",
            "The foods you logged most:", bullets = i.topFoods.take(5).mapIndexed { n, (f, c) -> "${n + 1}. $f · $c time${if (c == 1) "" else "s"}" }, sound = Sound.SPARKLE)
        if (i.onTargetDays > 0 || i.proteinAvg != null) pages += Page(Tone.FOOD, "🎯", "On target", "${i.onTargetDays} days within your calories",
            (i.proteinAvg?.let { p -> "Protein averaged ${f0(p)} g a day" + (i.proteinTarget?.let { " against ${f0(it)} g" } ?: "") + ". " } ?: "") +
                (i.favouriteMeal?.let { "Your most-logged meal was $it." } ?: ""), sound = Sound.CHIME)
        if (i.stepDays > 0) pages += Page(Tone.MOVE, "👟", "On the move", "${f0(i.totalSteps.toDouble())} steps",
            (i.distanceKm?.takeIf { it >= 1 }?.let { km -> "That's about ${f0(km)} km" + (if (km >= 42.195) ", or ${f1(km / 42.195)} marathons. " else ". ") } ?: "") +
                (i.bestSteps?.let { (d, s) -> "Your biggest day: ${f0(s.toDouble())} steps on ${day(d)}." } ?: ""),
            stat = f0(i.totalSteps.toDouble()), statLabel = "steps", effect = Effect.SPARKLE, sound = Sound.SPARKLE)
        if (i.workouts > 0) pages += Page(Tone.MOVE, "💪", "Workouts", "${i.workouts} workout${if (i.workouts == 1) "" else "s"}",
            "${f0(i.exerciseMin)} minutes of exercise in all." + (i.topExercise?.let { " Your favourite: $it." } ?: "") +
                if (i.strengthSets > 0) " Plus ${i.strengthSets} strength sets." else "", stat = f0(i.exerciseMin), statLabel = "minutes", sound = Sound.CHIME)
        if (i.weightFirst != null && i.weightLast != null && i.weightLast.first > i.weightFirst.first) {
            val ch = i.weightLast.second - i.weightFirst.second
            pages += Page(Tone.WEIGHT, "⚖️", "Your scales", if (ch <= -0.1) "${String.format(Locale.UK, "%.1f", -ch)} kg lighter" else if (ch >= 0.1) "${String.format(Locale.UK, "%.1f", ch)} kg up" else "Holding steady",
                "From ${String.format(Locale.UK, "%.1f", i.weightFirst.second)} kg on ${day(i.weightFirst.first)} to ${String.format(Locale.UK, "%.1f", i.weightLast.second)} kg on ${day(i.weightLast.first)}. " +
                    if (ch <= -0.1) "That's real progress, and it's all yours." else "The scales are only one part of the story. Look at everything else you did.",
                stat = (if (ch <= 0) "−" else "+") + String.format(Locale.UK, "%.1f kg", kotlin.math.abs(ch)),
                effect = if (ch <= -0.1) Effect.CONFETTI else Effect.NONE, sound = if (ch <= -0.1) Sound.FANFARE else Sound.CHIME)
        }
        if (i.avgSleep != null) pages += Page(Tone.SLEEP, "😴", "Sleep", "${Hm.of(i.avgSleep)} a night",
            i.bestSleep?.let { (d, h) -> "Your best night: ${Hm.of(h, true)} on ${day(d)}." } ?: "", sound = Sound.CHIME)
        if (i.moodCheckins > 0) pages += Page(Tone.MOOD, i.topMood?.first ?: "💛", "How you felt", "${i.moodCheckins} mood check-ins",
            (i.topMood?.let { "You said \"${it.second}\" most often. " } ?: "") + "Thanks for telling me how you feel. It really does help.", sound = Sound.CHIME)
        if (i.drinksLitres >= 1) pages += Page(Tone.DRINK, "💧", "Drinks", "${f0(i.drinksLitres)} litres", "That's how much you logged drinking. Hydrated and proud.", sound = Sound.CHIME)
        if (i.glucose && i.avgTir != null) pages += Page(Tone.GLUCOSE, "🩸", "Glucose", "${f0(i.avgTir)}% time in range",
            "Your average across the days with readings. Shown for context only: your diabetes team guide any treatment changes.", sound = Sound.CHIME)
        if (i.longestStreak >= 2) pages += Page(Tone.WIN, "🔥", "Longest streak", "${i.longestStreak} days in a row", "Your longest run of logging without a break.",
            stat = i.longestStreak.toString(), statLabel = "days", effect = Effect.CONFETTI, sound = Sound.SPARKLE)
        i.pattern?.let { p -> pages += Page(Tone.PATTERN, "🔍", "${uk.matty77o.leanline.lemy.LemyName.value} noticed", p.title, p.detail, bullets = listOf(p.tip), sound = Sound.CHIME) }
        val per = persona(i)
        pages += Page(Tone.PERSONA, per.emoji, "Your ${i.year} title", per.title, per.why, effect = Effect.SPARKLE, sound = Sound.FANFARE)
        pages += Page(Tone.CHRISTMAS, "🎅", "From me to you", "Merry Christmas${hi(i.name)}!",
            "Enjoy every bit of it: the food, the people, the rest. One day off plan never undoes a year of effort. I'll be right here when you're ready.", effect = Effect.SNOW, sound = Sound.JINGLE)
        pages += Page(Tone.NEW_YEAR, "🎆", "Here's to ${i.year + 1}", "Happy New Year!",
            "Let's make ${i.year + 1} your best yet. " + (i.nextFocus?.let { "One thing to carry into ${i.year + 1}: $it" } ?: "My wish for you: keep logging, keep moving, and keep being kind to yourself."),
            effect = Effect.FIREWORKS, sound = Sound.FIREWORKS)
        pages += Page(Tone.OUTRO, "🐆", "That's a wrap", "Proud of you${hi(i.name)} 🧡", "Save your Wrapped as a PDF or share it.", effect = Effect.CONFETTI, sound = Sound.FANFARE)
        return LemyStory.Story(LemyStory.Kind.YEAR, "${uk.matty77o.leanline.lemy.LemyName.value} Wrapped ${i.year}", if (i.firstDay > LocalDate.of(i.year, 1, 1).toEpochDay()) "${day(i.firstDay)} – ${day(i.lastDay)}" else "Your ${i.year}", pages)
    }

    /** Wrapped is shown from 1 December to 15 January (in January, for the year just gone). */
    fun yearFor(today: LocalDate): Int? = when {
        today.monthValue == 12 -> today.year
        today.monthValue == 1 && today.dayOfMonth <= 15 -> today.year - 1
        else -> null
    }
}
