package uk.matty77o.leanline.engine

/**
 * Fits today's moves (the hourly move alarm, the exercise lock, the Move tab) to what's been logged today: food,
 * drinks, water and toilet visits. Pure Kotlin so it can be tested.
 *
 * It only ever makes things gentler or nudges towards a walk or a drink. Gentler always wins over "more". It never
 * names a condition: it only says what was logged and what it changed.
 */
object MoveTailor {
    enum class Level { GENTLE, NO_JUMPING, NORMAL, MORE }
    /** Which hourly job to prefer, if any. */
    enum class Prefer { NONE, WATER, WALK_AFTER_MEAL, STAY_NEAR_LOO }

    data class Meal(val minuteOfDay: Int, val kcal: Double)
    data class Visit(val minuteOfDay: Int, val urine: Boolean, val bowel: Boolean, val bristol: Int?, val urineColour: Int?, val urgency: Int?)

    data class Today(
        val minuteOfDay: Int,
        val kcalTarget: Double,
        val meals: List<Meal>,
        val waterMl: Int,
        val waterTargetMl: Int,
        val alcoholUnits: Double,
        val caffeineMg: Double,
        val toilet: List<Visit>,
        /** "day 3 of 9" while burning off a holiday season, or null. */
        val feastRecovery: String? = null
    )

    data class Plan(
        val level: Level,
        val stepFactor: Double,
        val lockFactor: Double,
        val prefer: Prefer,
        val reasons: List<String>
    ) {
        val tailored get() = reasons.isNotEmpty()
    }

    val PLAIN = Plan(Level.NORMAL, 1.0, 1.0, Prefer.NONE, emptyList())

    const val BIG_MEAL_KCAL = 600.0

    fun plan(t: Today): Plan {
        val reasons = mutableListOf<String>()
        var gentle = false
        var noJump = false
        var more = false
        var prefer = Prefer.NONE
        var factor = 1.0
        val now = t.minuteOfDay
        val eaten = t.meals.sumOf { it.kcal }

        // Toilet: loose or urgent bowel visits in the last 6 hours mean staying close to home and going gently.
        val recentLoose = t.toilet.filter { it.bowel && now - it.minuteOfDay in 0..360 && ((it.bristol ?: 0) >= 6 || (it.urgency ?: 0) >= 2) }
        if (recentLoose.size >= 2 || recentLoose.any { (it.urgency ?: 0) >= 2 }) {
            gentle = true; prefer = Prefer.STAY_NEAR_LOO; factor = minOf(factor, 0.6)
            reasons += "Loose or urgent toilet trips logged: gentler moves you can do near the loo, and keep sipping water"
        }

        // Alcohol: no jumping about (balance), and a glass of water is a good job to give.
        if (t.alcoholUnits >= 2.0) {
            noJump = true
            if (t.alcoholUnits >= 4.0) { gentle = true; factor = minOf(factor, 0.8) }
            if (prefer == Prefer.NONE) prefer = Prefer.WATER
            reasons += "%.0f units of alcohol logged: no jumping, and water jobs first".format(java.util.Locale.UK, t.alcoholUnits)
        }

        // Water: behind where you'd expect by now (pro rata from 8am to 10pm), or the last wee was dark.
        val expected = t.waterTargetMl * ((now - 8 * 60).coerceIn(0, 14 * 60) / (14.0 * 60))
        val lastWee = t.toilet.filter { it.urine && it.urineColour != null }.maxByOrNull { it.minuteOfDay }
        val dark = lastWee != null && lastWee.urineColour!! >= 6 && now - lastWee.minuteOfDay <= 240
        if (t.waterTargetMl > 0 && expected >= 500 && t.waterMl < expected * 0.5 || dark) {
            if (prefer == Prefer.NONE) prefer = Prefer.WATER
            reasons += if (dark) "Your last wee was logged as dark: the alarm will send you for a drink"
                       else "Only ${t.waterMl} ml of water so far: the alarm will send you for a drink"
        }

        // Food: very little eaten by the afternoon means going easier until you've had something.
        if (t.kcalTarget > 0 && now >= 13 * 60 && eaten < t.kcalTarget * 0.25) {
            gentle = true; factor = minOf(factor, 0.7)
            reasons += if (eaten <= 0.0) "No food logged yet today: gentler moves until you've eaten something"
                       else "Not much food logged yet (${eaten.toInt()} kcal): gentler moves until you've eaten"
        }

        // A big meal in the last two hours: a walk is the best thing, but no jumping straight after eating.
        val lastBig = t.meals.filter { it.kcal >= BIG_MEAL_KCAL && now - it.minuteOfDay in 0..120 }.maxByOrNull { it.minuteOfDay }
        if (lastBig != null) {
            if (now - lastBig.minuteOfDay < 60) noJump = true
            if (prefer == Prefer.NONE) prefer = Prefer.WALK_AFTER_MEAL
            reasons += "Big meal logged (${lastBig.kcal.toInt()} kcal): a walk after it, and no jumping for an hour"
        }

        // Over today's calories: a bit more moving, unless anything above asked for gentler.
        if (t.kcalTarget > 0 && eaten > t.kcalTarget * 1.05 && !gentle) {
            more = true
            reasons += "Over today's calories by ${(eaten - t.kcalTarget).toInt()} kcal: a bit more moving to help balance it"
        }

        // After a holiday season: more moving, unless anything above asked for gentler.
        if (t.feastRecovery != null && !gentle) {
            more = true
            reasons += "Burning off the holidays (${t.feastRecovery}): more steps and a bigger lock workout"
        }

        // Lots of caffeine: fine to move, just add a drink of water.
        if (t.caffeineMg >= 400 && prefer == Prefer.NONE) {
            prefer = Prefer.WATER
            reasons += "Lots of caffeine today (${t.caffeineMg.toInt()} mg): water jobs first"
        }

        val level = when { gentle -> Level.GENTLE; noJump -> Level.NO_JUMPING; more -> Level.MORE; else -> Level.NORMAL }
        if (level == Level.MORE) factor = 1.5
        val lock = when (level) { Level.GENTLE -> 0.5; Level.NO_JUMPING -> 1.0; Level.NORMAL -> 1.0; Level.MORE -> 1.3 }
        return Plan(level, factor, lock, prefer, reasons)
    }

    /** Steps for an hourly job, scaled and kept sensible. */
    fun steps(base: Int, p: Plan): Int = (base * p.stepFactor).toInt().coerceIn(40, 300)

    /** One line for the Move tab. */
    fun headline(p: Plan): String = when (p.level) {
        Level.GENTLE -> "Going gentle today"
        Level.NO_JUMPING -> "No jumping for now"
        Level.MORE -> "A bit more moving today"
        Level.NORMAL -> if (p.prefer == Prefer.WATER) "Drinks first" else if (p.prefer == Prefer.WALK_AFTER_MEAL) "Time for a walk" else "Normal moves"
    }
}
