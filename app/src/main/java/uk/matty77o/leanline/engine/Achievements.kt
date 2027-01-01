package uk.matty77o.leanline.engine

/** Badges and streaks, worked out from what's already in the diary. Nothing extra is tracked. */
object Achievements {
    data class Stats(
        val today: Long,
        val loggedDays: Set<Long>,          // days with a reasonably full food log (800 kcal+)
        val weighInDays: Set<Long>,
        val waterTargetDays: Set<Long>,     // days the water target was hit
        val lockWorkouts: Int,              // Lemy's lock sets done
        val earnWorkouts: Int,              // "I need more calories" sets done
        val workoutDays: Set<Long>,         // days with any logged exercise
        val kgLostOnTrend: Double,
        val pepTalkStreak: Int,
        val measurements: Int,
        val photos: Int,
        val stepDays10k: Set<Long>,
        val goalKg: Double,                 // start weight minus target
        val lpMealDays: Set<Long> = emptySet(),   // days with a LemyPoints meal
        val lpMeals: Int = 0,                      // LemyPoints meals logged
        val lpShared: Int = 0,                     // recipes you've shared to LemyPoints
        val lpBestRatings: Int = 0                 // most ratings any of your shared recipes has had
    )

    data class Badge(val id: String, val title: String, val detail: String, val emoji: String, val earned: Boolean, val progress: Double)
    data class Streak(val current: Int, val best: Int)

    /** Consecutive days ending today (or yesterday, if today isn't done yet), and the longest run ever. */
    fun streak(days: Set<Long>, today: Long): Streak {
        if (days.isEmpty()) return Streak(0, 0)
        val sorted = days.sorted()
        var best = 1; var run = 1
        for (i in 1 until sorted.size) { run = if (sorted[i] == sorted[i - 1] + 1) run + 1 else 1; best = maxOf(best, run) }
        var cur = 0; var d = if (today in days) today else today - 1
        while (d in days) { cur++; d-- }
        return Streak(cur, best)
    }

    fun badges(s: Stats): List<Badge> {
        val log = streak(s.loggedDays, s.today)
        val weigh = streak(s.weighInDays, s.today)
        val water = streak(s.waterTargetDays, s.today)
        fun b(id: String, title: String, detail: String, emoji: String, have: Double, need: Double) =
            Badge(id, title, detail, emoji, have >= need, (have / need).coerceIn(0.0, 1.0))
        val out = mutableListOf<Badge>()
        listOf(3, 7, 14, 30, 60, 100).forEach { n -> out += b("log$n", "$n-day logging streak", "Log your food $n days in a row", "📒", log.best.toDouble(), n.toDouble()) }
        listOf(1, 2, 3, 5, 10, 15, 20).filter { it < s.goalKg - 0.3 }.forEach { kg ->
            out += b("kg$kg", "$kg kg down", "Trend weight down $kg kg", "⚖️", s.kgLostOnTrend, kg.toDouble())
        }
        if (s.goalKg > 0) out += b("goal", "Goal reached!", "Lose ${"%.1f".format(java.util.Locale.UK, s.goalKg)} kg on the trend", "🏆", s.kgLostOnTrend, s.goalKg)
        listOf(10, 50, 100, 250).forEach { n -> out += b("lock$n", "$n lock workouts", "Earn your phone back from ${uk.matty77o.leanline.lemy.LemyName.value} $n times", "🐆", s.lockWorkouts.toDouble(), n.toDouble()) }
        out += b("earn1", "Earned it", "Earn extra calories with a workout", "💪", s.earnWorkouts.toDouble(), 1.0)
        listOf(7, 30).forEach { n -> out += b("water$n", "$n days hydrated", "Hit your water target $n days in a row", "💧", water.best.toDouble(), n.toDouble()) }
        listOf(7, 30).forEach { n -> out += b("weigh$n", "$n-day weigh-in streak", "Weigh in $n days in a row", "📈", weigh.best.toDouble(), n.toDouble()) }
        listOf(10, 50).forEach { n -> out += b("move$n", "$n active days", "Log exercise on $n different days", "🏃", s.workoutDays.size.toDouble(), n.toDouble()) }
        listOf(7, 30).forEach { n -> out += b("pep$n", "$n pep talks in a row", "Read ${uk.matty77o.leanline.lemy.LemyName.value}'s pep talk $n days running", "📣", s.pepTalkStreak.toDouble(), n.toDouble()) }
        out += b("tape", "Tape measure out", "Log your waist", "📏", s.measurements.toDouble(), 1.0)
        out += b("photo4", "Then and now", "Take 4 progress photos", "📸", s.photos.toDouble(), 4.0)
        listOf(1, 10).forEach { n -> out += b("10k$n", if (n == 1) "10,000 steps" else "10k steps x10", "Walk 10,000 steps in a day" + if (n > 1) " $n times" else "", "👟", s.stepDays10k.size.toDouble(), n.toDouble()) }
        out += b("lp1", "First LemyPoints meal", "Have a LemyPoints meal", "🟢", s.lpMeals.toDouble(), 1.0)
        listOf(10, 50).forEach { n -> out += b("lp$n", "$n LemyPoints meals", "Have $n LemyPoints meals", "🥗", s.lpMeals.toDouble(), n.toDouble()) }
        // A LemyPoints week: a LemyPoints meal on 5 days out of 7.
        val bestWeek = s.lpMealDays.maxOfOrNull { d -> (d - 6..d).count { it in s.lpMealDays } } ?: 0
        out += b("lpweek", "LemyPoints week", "Have a LemyPoints meal on 5 days in a week", "📅", bestWeek.toDouble(), 5.0)
        out += b("lpshare", "Recipe sharer", "Share a recipe to LemyPoints", "🍲", s.lpShared.toDouble(), 1.0)
        out += b("lprated", "Crowd pleaser", "Get 10 ratings on a recipe you shared", "⭐", s.lpBestRatings.toDouble(), 10.0)
        return out
    }
}
