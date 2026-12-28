package uk.matty77o.leanline.engine

/**
 * Household challenges, from the daily steps each phone shares through household sync (only if that person opts in).
 *  - Step race: most steps this week (Monday to Sunday) wins.
 *  - Today: who's ahead today.
 *  - 10K days: who hits 10,000 steps on the most days this week.
 *  - Team goal: everyone's steps added up towards one weekly target.
 */
object Challenges {
    /** A person's days: steps, activity calories burnt (steps and workouts), active minutes, distance and workouts. */
    data class Member(val id: String, val name: String, val steps: Map<Long, Int>, val me: Boolean = false,
                      val burn: Map<Long, Int> = emptyMap(), val minutes: Map<Long, Int> = emptyMap(),
                      val metres: Map<Long, Int> = emptyMap(), val workouts: Map<Long, Int> = emptyMap())

    /** What a challenge counts. */
    enum class Metric(val unit: String) {
        STEPS("steps"), BURN("kcal"), MINUTES("min"), DISTANCE("km"), WORKOUTS("workouts");
        fun of(m: Member, day: Long): Int = when (this) {
            STEPS -> m.steps[day]; BURN -> m.burn[day]; MINUTES -> m.minutes[day]; DISTANCE -> m.metres[day]; WORKOUTS -> m.workouts[day]
        } ?: 0
    }

    /** Most of [metric] between [from] and [to]. Distance is in metres. */
    fun total(members: List<Member>, metric: Metric, from: Long, to: Long) =
        members.map { m -> Standing(m, (from..to).sumOf { metric.of(m, it) }) }.sortedWith(compareByDescending<Standing> { it.value }.thenBy { it.member.name })
    data class Standing(val member: Member, val value: Int)

    const val TEAM_PER_PERSON_DAY = 8_000
    const val TEN_K = 10_000

    /** Monday of the week [day] is in (epoch day 0 was a Thursday). */
    fun weekStart(day: Long) = day - Math.floorMod(day + 3, 7L)

    private fun sum(m: Member, from: Long, to: Long) = (from..to).sumOf { m.steps[it] ?: 0 }

    fun race(members: List<Member>, from: Long, to: Long) =
        members.map { Standing(it, sum(it, from, to)) }.sortedWith(compareByDescending<Standing> { it.value }.thenBy { it.member.name })

    fun today(members: List<Member>, day: Long) =
        members.map { Standing(it, it.steps[day] ?: 0) }.sortedWith(compareByDescending<Standing> { it.value }.thenBy { it.member.name })

    fun tenKDays(members: List<Member>, from: Long, to: Long) =
        members.map { m -> Standing(m, (from..to).count { (m.steps[it] ?: 0) >= TEN_K }) }.sortedWith(compareByDescending<Standing> { it.value }.thenBy { it.member.name })

    /** Combined steps and the week's team target. */
    fun team(members: List<Member>, from: Long, to: Long): Pair<Int, Int> =
        members.sumOf { sum(it, from, to) } to members.size * 7 * TEAM_PER_PERSON_DAY

    /** Saturday and Sunday of this week. */
    fun weekend(members: List<Member>, today: Long): List<Standing> { val s = weekStart(today); return race(members, s + 5, s + 6) }

    /** Each person's best single day this week. */
    fun bestDay(members: List<Member>, from: Long, to: Long) =
        members.map { m -> Standing(m, (from..to).maxOf { m.steps[it] ?: 0 }) }.sortedWith(compareByDescending<Standing> { it.value }.thenBy { it.member.name })

    /**
     * Most improved: this week's finished days against the same days last week, as a percentage (whole numbers).
     * Someone with no steps last week isn't ranked (there's nothing to improve on).
     */
    fun improved(members: List<Member>, today: Long): List<Standing> {
        // Whole days only (up to yesterday), so a morning doesn't look like a collapse. Nothing on a Monday.
        val s = weekStart(today); val days = (today - s).toInt() - 1
        if (days < 0) return emptyList()
        return members.mapNotNull { m ->
            val now = (s..s + days).sumOf { m.steps[it] ?: 0 }; val before = (s - 7..s - 7 + days).sumOf { m.steps[it] ?: 0 }
            if (before <= 0) null else Standing(m, ((now - before) * 100.0 / before).toInt())
        }.sortedWith(compareByDescending<Standing> { it.value }.thenBy { it.member.name })
    }

    /** Days in a row at [goal] or more, counting back from today (today only counts once it's reached). */
    fun streak(members: List<Member>, today: Long, goal: Int = TEAM_PER_PERSON_DAY) = members.map { m ->
        var d = if ((m.steps[today] ?: 0) >= goal) today else today - 1
        var n = 0
        while ((m.steps[d] ?: 0) >= goal) { n++; d-- }
        Standing(m, n)
    }.sortedWith(compareByDescending<Standing> { it.value }.thenBy { it.member.name })

    /** The last 14 days added up. */
    fun fortnight(members: List<Member>, today: Long) = race(members, today - 13, today)

    /** Last week's race winner, if anyone walked at all. A draw has no winner. */
    fun lastWeekWinner(members: List<Member>, today: Long): Member? {
        val start = weekStart(today) - 7
        val r = race(members, start, start + 6)
        if (r.isEmpty() || r[0].value == 0) return null
        if (r.size > 1 && r[1].value == r[0].value) return null
        return r[0].member
    }
}
