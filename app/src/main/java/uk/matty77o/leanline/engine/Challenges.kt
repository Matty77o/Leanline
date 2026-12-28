package uk.matty77o.leanline.engine

/**
 * Household challenges, from the daily steps each phone shares through household sync (only if that person opts in).
 *  - Step race: most steps this week (Monday to Sunday) wins.
 *  - Today: who's ahead today.
 *  - 10K days: who hits 10,000 steps on the most days this week.
 *  - Team goal: everyone's steps added up towards one weekly target.
 */
object Challenges {
    data class Member(val id: String, val name: String, val steps: Map<Long, Int>, val me: Boolean = false)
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

    /** Last week's race winner, if anyone walked at all. A draw has no winner. */
    fun lastWeekWinner(members: List<Member>, today: Long): Member? {
        val start = weekStart(today) - 7
        val r = race(members, start, start + 6)
        if (r.isEmpty() || r[0].value == 0) return null
        if (r.size > 1 && r[1].value == r[0].value) return null
        return r[0].member
    }
}
