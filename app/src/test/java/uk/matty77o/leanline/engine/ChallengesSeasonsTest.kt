package uk.matty77o.leanline.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ChallengesSeasonsTest {
    private val mon = LocalDate.of(2026, 12, 28).toEpochDay()   // a Monday

    @Test fun weekStartsMonday() {
        (0..6).forEach { assertEquals(mon, Challenges.weekStart(mon + it)) }
        assertEquals(mon - 7, Challenges.weekStart(mon - 1))
    }
    @Test fun raceAndTeam() {
        val a = Challenges.Member("a", "Matt", mapOf(mon to 12_000, mon + 1 to 3_000), me = true)
        val b = Challenges.Member("b", "Sev", mapOf(mon to 9_000, mon + 1 to 9_000))
        val r = Challenges.race(listOf(a, b), mon, mon + 6)
        assertEquals("Sev", r[0].member.name); assertEquals(18_000, r[0].value)
        assertEquals(1, Challenges.tenKDays(listOf(a, b), mon, mon + 6).first { it.member.id == "a" }.value)
        assertEquals(33_000 to 2 * 7 * Challenges.TEAM_PER_PERSON_DAY, Challenges.team(listOf(a, b), mon, mon + 6))
    }
    @Test fun moreChallenges() {
        val a = Challenges.Member("a", "A", mapOf(mon - 7 to 4000, mon to 8000, mon + 5 to 3000, mon + 6 to 9000))
        val b = Challenges.Member("b", "B", mapOf(mon - 7 to 8000, mon to 6000, mon + 1 to 9000, mon + 2 to 8500))
        assertEquals("A", Challenges.weekend(listOf(a, b), mon + 6)[0].member.name)
        assertEquals(9000, Challenges.bestDay(listOf(a, b), mon, mon + 6)[0].value)
        assertEquals(0, Challenges.improved(listOf(a, b), mon).size)   // nothing on a Monday
        val imp = Challenges.improved(listOf(a, b), mon + 1)
        assertEquals("A", imp[0].member.name); assertEquals(100, imp[0].value); assertEquals(-25, imp[1].value)
        assertEquals(2, Challenges.streak(listOf(b), mon + 2).first().value)   // 9000 and 8500 (6000 breaks it)
        assertEquals(1, Challenges.streak(listOf(a), mon + 1).first().value)   // today not reached yet, yesterday was
    }
    @Test fun otherMeasures() {
        val a = Challenges.Member("a", "A", emptyMap(), burn = mapOf(mon to 300, mon + 1 to 250), minutes = mapOf(mon to 30), metres = mapOf(mon to 5200), workouts = mapOf(mon to 1))
        val b = Challenges.Member("b", "B", emptyMap(), burn = mapOf(mon to 600), minutes = mapOf(mon to 45, mon + 2 to 20), metres = mapOf(mon to 3000), workouts = mapOf(mon to 1, mon + 2 to 1))
        val l = listOf(a, b)
        assertEquals("B", Challenges.total(l, Challenges.Metric.BURN, mon, mon + 6)[0].member.name)
        assertEquals(65, Challenges.total(l, Challenges.Metric.MINUTES, mon, mon + 6)[0].value)
        assertEquals("A", Challenges.total(l, Challenges.Metric.DISTANCE, mon, mon + 6)[0].member.name)
        assertEquals(2, Challenges.total(l, Challenges.Metric.WORKOUTS, mon, mon + 6)[0].value)
    }
    @Test fun drawHasNoWinner() {
        val a = Challenges.Member("a", "A", mapOf(mon - 7 to 5000)); val b = Challenges.Member("b", "B", mapOf(mon - 6 to 5000))
        assertNull(Challenges.lastWeekWinner(listOf(a, b), mon))
    }
    @Test fun seasonsFollowChosenFeastDays() {
        val dates: (String, Int) -> List<LocalDate> = { id, y -> if (id == "christmas") listOf(LocalDate.of(y, 12, 25)) else emptyList() }
        assertEquals(Seasons.CHRISTMAS, Seasons.on(LocalDate.of(2026, 12, 10), setOf("christmas"), dates))
        assertNull(Seasons.on(LocalDate.of(2026, 12, 10), emptySet(), dates))
        assertEquals(Seasons.HALLOWEEN, Seasons.on(LocalDate.of(2026, 10, 30), emptySet(), dates))
    }
}
