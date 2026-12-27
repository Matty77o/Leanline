package uk.matty77o.leanline.engine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Feast days: the big eating days of the UK year (plus both Eids). On these days calories are blocked off: the
 * target is never cut for them, nothing eaten counts against the weekly balance, no forfeits, and every reward run
 * carries on. Anything eaten above a normal day is shared out gently over the week after (at most 10% of a day's
 * budget a day, and only if "Balance going over" is on); whatever doesn't fit in that week is let go.
 *
 * Every date is worked out for any year: Easter by the calendar rule, Eid from the Umm al-Qura calendar. The UK
 * often marks Eid a day later after a moon sighting, so each Eid covers two days.
 */
object FeastDays {
    data class Feast(val name: String, val emoji: String, val day: Long, val id: String = "")

    const val RECOVERY_DAYS = 7
    const val CAP_SHARE = 0.10

    /** Easter Sunday (anonymous Gregorian algorithm). */
    fun easter(y: Int): LocalDate {
        val a = y % 19; val b = y / 100; val c = y % 100; val d = b / 4; val e = b % 4
        val f = (b + 8) / 25; val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31; val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(y, month, day)
    }

    /** Gregorian dates of a Hijri month/day falling in year [y]. */
    private fun hijri(y: Int, month: Int, day: Int): List<LocalDate> = runCatching {
        val h0 = java.time.chrono.HijrahDate.from(LocalDate.of(y, 1, 1)).get(java.time.temporal.ChronoField.YEAR)
        (h0..h0 + 1).mapNotNull { hy -> runCatching { LocalDate.from(java.time.chrono.HijrahDate.of(hy, month, day)) }.getOrNull() }
            .filter { it.year == y }
    }.getOrDefault(emptyList())

    /** Lunar New Year from the phone's Chinese calendar (Android only; none where it isn't available). */
    private fun lunarNewYear(y: Int): List<LocalDate> = runCatching {
        val cal = Class.forName("android.icu.util.ChineseCalendar").getDeclaredConstructor().newInstance() as android.icu.util.Calendar
        val g = android.icu.util.GregorianCalendar(android.icu.util.TimeZone.getTimeZone("Asia/Shanghai"))
        g.set(y, 1, 28, 12, 0, 0)                      // 28 Feb is always after it
        cal.timeInMillis = g.timeInMillis
        cal.set(android.icu.util.Calendar.MONTH, 0); cal.set(android.icu.util.Calendar.DAY_OF_MONTH, 1)
        cal.set(android.icu.util.Calendar.IS_LEAP_MONTH, 0)
        val d = java.time.Instant.ofEpochMilli(cal.timeInMillis).atZone(java.time.ZoneId.of("Asia/Shanghai")).toLocalDate()
        listOf(d).filter { it.year == y }
    }.getOrDefault(emptyList())

    private val MUSLIM = setOf("TR", "AE", "SA", "EG", "MA", "DZ", "TN", "PK", "BD", "ID", "MY", "JO", "KW", "QA", "BH", "OM", "IQ", "AZ", "SN", "NG")
    private val LUNAR = setOf("CN", "HK", "TW", "SG", "MY", "VN", "KR", "MO")
    private val UK = setOf("GB", "IM", "JE", "GG")

    /** A holiday people can tick or untick. [regions] are the phone regions it's on by default for ("*" = everywhere). */
    data class Holiday(val id: String, val name: String, val emoji: String, val regions: Set<String>, val note: String = "",
                       val except: Set<String> = emptySet(), val dates: (Int) -> List<LocalDate>)

    val CATALOGUE: List<Holiday> = listOf(
        Holiday("new_year", "New Year's Day", "🌅", setOf("*")) { listOf(LocalDate.of(it, 1, 1)) },
        Holiday("burns", "Burns Night", "🏴󠁧󠁢󠁳󠁣󠁴󠁿", UK) { listOf(LocalDate.of(it, 1, 25)) },
        Holiday("lunar_new_year", "Lunar New Year", "🧧", UK + LUNAR + setOf("US", "CA", "AU", "NZ")) { lunarNewYear(it) },
        Holiday("valentines", "Valentine's Day", "💘", setOf("*")) { listOf(LocalDate.of(it, 2, 14)) },
        Holiday("pancake", "Pancake Day", "🥞", UK + setOf("IE", "AU", "NZ", "CA")) { listOf(easter(it).minusDays(47)) },
        Holiday("st_patricks", "St Patrick's Day", "☘️", UK + setOf("IE", "US", "CA", "AU", "NZ")) { listOf(LocalDate.of(it, 3, 17)) },
        Holiday("mothers_uk", "Mother's Day", "💐", UK + setOf("IE")) { listOf(easter(it).minusDays(21)) },
        Holiday("mothers_may", "Mother's Day (May)", "💐", setOf("US", "CA", "AU", "NZ", "DE", "TR", "IT", "JP", "CN")) {
            listOf(LocalDate.of(it, 5, 1).with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.SUNDAY))) },
        Holiday("easter", "Easter", "🐣", setOf("*"), "Sunday and Monday", except = MUSLIM) { listOf(easter(it), easter(it).plusDays(1)) },
        Holiday("eid_fitr", "Eid al-Fitr", "🌙", UK + MUSLIM + setOf("IE", "FR", "DE", "NL", "BE", "SE", "US", "CA", "AU"),
            "Two days, as the date depends on the moon") { y -> hijri(y, 10, 1).flatMap { listOf(it, it.plusDays(1)) } },
        Holiday("eid_adha", "Eid al-Adha", "🐑", UK + MUSLIM + setOf("IE", "FR", "DE", "NL", "BE", "SE", "US", "CA", "AU"),
            "Two days, as the date depends on the moon") { y -> hijri(y, 12, 10).flatMap { listOf(it, it.plusDays(1)) } },
        Holiday("fathers", "Father's Day", "👔", UK + setOf("IE", "US", "CA", "TR", "JP", "CN")) {
            listOf(LocalDate.of(it, 6, 1).with(TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.SUNDAY))) },
        Holiday("july_4", "Independence Day", "🎆", setOf("US")) { listOf(LocalDate.of(it, 7, 4)) },
        Holiday("thanksgiving", "Thanksgiving (US)", "🦃", setOf("US")) {
            listOf(LocalDate.of(it, 11, 1).with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY))) },
        Holiday("thanksgiving_ca", "Thanksgiving (Canada)", "🦃", setOf("CA")) {
            listOf(LocalDate.of(it, 10, 1).with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.MONDAY))) },
        Holiday("st_andrews", "St Andrew's Day", "🏴󠁧󠁢󠁳󠁣󠁴󠁿", UK) { listOf(LocalDate.of(it, 11, 30)) },
        Holiday("christmas_eve", "Christmas Eve", "🎄", setOf("*"), except = MUSLIM) { listOf(LocalDate.of(it, 12, 24)) },
        Holiday("christmas", "Christmas Day", "🎅", setOf("*"), except = MUSLIM) { listOf(LocalDate.of(it, 12, 25)) },
        Holiday("boxing", "Boxing Day", "🎁", UK + setOf("IE", "AU", "NZ", "CA", "DE", "NL", "PL")) { listOf(LocalDate.of(it, 12, 26)) },
        Holiday("hogmanay", "Hogmanay / New Year's Eve", "🥂", setOf("*")) { listOf(LocalDate.of(it, 12, 31)) },
        // Set by religion (Me → Feast days → Your religion), or on by default where they're national holidays.
        Holiday("passover", "Passover", "🍷", setOf("IL"), "First two days") { y -> hebrew(y + 3760, android.icu.util.HebrewCalendar.NISAN, 15, 2) },
        Holiday("rosh_hashanah", "Rosh Hashanah", "🍎", setOf("IL"), "Two days") { y -> hebrew(y + 3761, android.icu.util.HebrewCalendar.TISHRI, 1, 2) },
        Holiday("hanukkah", "Hanukkah", "🕎", setOf("IL"), "First day") { y -> hebrew(y + 3761, android.icu.util.HebrewCalendar.KISLEV, 25, 1) },
        Holiday("vaisakhi", "Vaisakhi", "🌾", setOf("IN"), "Dates up to 2030") { y -> VAISAKHI[y]?.let { listOf(it) } ?: emptyList() },
        Holiday("diwali", "Diwali", "🪔", setOf("IN"), "Main day; dates up to 2030") { y -> DIWALI[y]?.let { listOf(it) } ?: emptyList() },
    )

    /** The holidays on by default for a phone region (two-letter country code). */
    // Diwali (main day, Lakshmi Puja) and Vaisakhi follow Hindu calendars, so they're listed from published
    // almanac dates (Drik Panchang via several sources agreeing). Years after 2030 need adding when published.
    private val DIWALI = mapOf(2026 to LocalDate.of(2026, 11, 8), 2027 to LocalDate.of(2027, 10, 29), 2028 to LocalDate.of(2028, 10, 17),
        2029 to LocalDate.of(2029, 11, 5), 2030 to LocalDate.of(2030, 10, 26))
    private val VAISAKHI = mapOf(2027 to LocalDate.of(2027, 4, 14), 2028 to LocalDate.of(2028, 4, 13),
        2029 to LocalDate.of(2029, 4, 14), 2030 to LocalDate.of(2030, 4, 14))

    /** A Hebrew-calendar date (worked out exactly by Android's calendar) and the [days] after it. */
    private fun hebrew(hebrewYear: Int, month: Int, day: Int, days: Int): List<LocalDate> = runCatching {
        val h = android.icu.util.HebrewCalendar(android.icu.util.TimeZone.GMT_ZONE)
        h.clear(); h.set(hebrewYear, month, day, 12, 0, 0)
        val g = android.icu.util.GregorianCalendar(android.icu.util.TimeZone.GMT_ZONE); g.timeInMillis = h.timeInMillis
        val first = LocalDate.of(g.get(android.icu.util.Calendar.YEAR), g.get(android.icu.util.Calendar.MONTH) + 1, g.get(android.icu.util.Calendar.DAY_OF_MONTH))
        (0 until days).map { first.plusDays(it.toLong()) }
    }.getOrDefault(emptyList())

    /** Religion or beliefs, used only to choose feast days (kept on the phone). */
    enum class Faith(val label: String) {
        NOT_SAID("Prefer not to say"), NONE("No religion"), CHRISTIAN("Christian"), MUSLIM("Muslim"), JEWISH("Jewish"),
        HINDU("Hindu"), SIKH("Sikh"), OTHER("Something else")
    }

    /** Holidays that belong to a religion: picked by [Faith] rather than by region once a religion is chosen. */
    val RELIGIOUS = setOf("christmas_eve", "christmas", "easter", "pancake", "eid_fitr", "eid_adha", "passover", "rosh_hashanah", "hanukkah", "vaisakhi", "diwali")
    private val CHRISTIAN = setOf("christmas_eve", "christmas", "easter", "pancake")

    /** The feast days someone gets without choosing their own: their region's, with the religious ones for their faith. */
    fun preset(region: String, faith: Faith): Set<String> {
        val byRegion = defaultsFor(region)
        if (faith == Faith.NOT_SAID) return byRegion
        val add = when (faith) {
            Faith.CHRISTIAN -> CHRISTIAN
            Faith.NONE, Faith.OTHER -> CHRISTIAN intersect byRegion        // Christmas and Easter as part of local culture
            Faith.MUSLIM -> setOf("eid_fitr", "eid_adha")
            Faith.JEWISH -> setOf("passover", "rosh_hashanah", "hanukkah")
            Faith.HINDU -> setOf("diwali")
            Faith.SIKH -> setOf("vaisakhi", "diwali")                   // Diwali is also Bandi Chhor Divas
            Faith.NOT_SAID -> emptySet()
        }
        return (byRegion - RELIGIOUS) + add
    }

    fun defaultsFor(region: String): Set<String> {
        val r = region.uppercase().ifBlank { "GB" }
        return CATALOGUE.filter { ("*" in it.regions || r in it.regions) && r !in it.except }.map { it.id }.toSet()
    }

    /** "Burn it off after the holidays" (Me → Feast days). On unless switched off on this phone. */
    @Volatile var recoveryOn: Boolean = true

    /** Which holidays count on this phone. Null means the defaults for the phone's region. */
    @Volatile var chosen: Set<String>? = null
        set(v) { field = v; cache.clear() }
    fun enabled(): Set<String> = chosen ?: defaultsFor(java.util.Locale.getDefault().country)

    fun forYear(y: Int, enabled: Set<String> = enabled()): List<Feast> =
        CATALOGUE.filter { it.id in enabled }.flatMap { h -> h.dates(y).map { Feast(h.name, h.emoji, it.toEpochDay(), h.id) } }
            .distinctBy { it.day }.sortedBy { it.day }

    private val cache = java.util.concurrent.ConcurrentHashMap<Int, List<Feast>>()
    private fun year(y: Int) = cache.getOrPut(y) { forYear(y) }

    /** The feast on [epochDay], or null. */
    fun on(epochDay: Long): Feast? {
        val y = LocalDate.ofEpochDay(epochDay).year
        return year(y).firstOrNull { it.day == epochDay }
    }
    fun isFeast(epochDay: Long) = on(epochDay) != null

    /** Feast days between two days, inclusive. */
    fun between(from: Long, to: Long): List<Feast> =
        (LocalDate.ofEpochDay(from).year..LocalDate.ofEpochDay(to).year).flatMap { year(it) }.filter { it.day in from..to }

    /** The next feast from [epochDay] on. */
    fun next(epochDay: Long): Feast? = between(epochDay, epochDay + 400).firstOrNull()

    /** A feast day nobody logged is assumed to be this much over a normal day. Logged days use the higher of the two. */
    const val ASSUMED_FACTOR = 1.5
    /** At most this much less food a day while recovering, at the start; it tapers off from there. */
    const val GENTLE_CUT = 200.0
    /** Extra a day to burn by moving more while recovering, at the start (about 3,000 extra steps). */
    const val EXTRA_BURN = 150.0
    const val MAX_RECOVERY_DAYS = 14
    /** With insulin, food changes stay smaller (at most 10% a day): bigger swings can upset sugars. */
    const val INSULIN_CUT_SHARE = 0.10

    /** What a feast day counts as: what was logged, or 1.5 × a normal day, whichever is more. */
    fun assumedEaten(d: Long, eatenByDay: Map<Long, Double>, baselineKcal: Double): Double =
        maxOf(eatenByDay[d] ?: 0.0, baselineKcal * ASSUMED_FACTOR)

    /**
     * The feast days (one holiday season) whose recovery could cover [day]: feasts within a week of each other count
     * as one season, and recovery only starts once the season is over. Empty on a feast day or mid-season.
     */
    fun season(day: Long): List<Long> {
        if (isFeast(day)) return emptyList()
        val recent = between(day - 90, day - 1).map { it.day }
        if (recent.isEmpty()) return emptyList()
        val cluster = mutableListOf(recent.last())
        for (d in recent.dropLast(1).reversed()) { if (cluster.last() - d <= 7) cluster += d else break }
        val last = cluster.first()
        // A gap between feasts a few days apart (27–30 Dec) isn't recovery yet: it waits until after the last one.
        val nextFeast = between(day + 1, day + 7).firstOrNull()
        if (nextFeast != null && nextFeast.day - last <= 7) return emptyList()
        return cluster.sorted()
    }

    data class Recovery(val cutKcal: Double, val extraBurnKcal: Double, val dayNo: Int, val days: Int, val overKcal: Double,
                        val feastNames: List<String>)

    /**
     * After a holiday season: a gentle taper, not a crash. Food comes down a little (at most 200 kcal, never below
     * [floorKcal]) and moving goes up a little, both easing off day by day to half by the end. It doesn't chase every
     * extra calorie: it lasts as long as it takes at that pace, at most two weeks. With insulin the food change is
     * capped at 10% a day.
     */
    fun recovery(day: Long, eatenByDay: Map<Long, Double>, baselineKcal: Double, floorKcal: Double, insulin: Boolean = false): Recovery? {
        val feasts = season(day); if (feasts.isEmpty()) return null
        val over = feasts.sumOf { (assumedEaten(it, eatenByDay, baselineKcal) - baselineKcal).coerceAtLeast(0.0) }
        if (over < 1.0) return null
        var cut = minOf(GENTLE_CUT, (baselineKcal - floorKcal).coerceAtLeast(0.0))
        if (insulin) cut = minOf(cut, baselineKcal * INSULIN_CUT_SHARE)
        // The taper averages three quarters of the starting amounts
        val days = kotlin.math.ceil(over / ((cut + EXTRA_BURN) * 0.75)).toInt().coerceIn(1, MAX_RECOVERY_DAYS)
        val dayNo = (day - feasts.last()).toInt()
        if (dayNo !in 1..days) return null
        val ease = taper(dayNo, days)
        return Recovery(cut * ease, EXTRA_BURN * ease, dayNo, days, over, feasts.mapNotNull { on(it)?.name }.distinct())
    }

    /** 1.0 on the first day, easing to 0.5 on the last. */
    fun taper(dayNo: Int, days: Int): Double = if (days <= 1) 1.0 else 1.0 - 0.5 * (dayNo - 1) / (days - 1).toDouble()

    /** Old name: today's food cut while recovering. */
    fun recoveryKcal(day: Long, eatenByDay: Map<Long, Double>, baselineKcal: Double, floorKcal: Double = 0.0, insulin: Boolean = false): Double =
        recovery(day, eatenByDay, baselineKcal, floorKcal, insulin)?.cutKcal ?: 0.0
}
