package uk.matty77o.leanline.engine

import java.time.LocalDate
import java.time.MonthDay

/**
 * Holiday seasons, worked out from the feast days this phone celebrates (Me → Feast days). Used for Lemy's
 * holiday outfits and, with Plus, the app's seasonal colours. Halloween isn't a feast day, so it's always on.
 */
object Seasons {
    /** [primary] is the main accent; [second] a supporting colour; both as 0xRRGGBB. */
    data class Season(val id: String, val name: String, val emoji: String, val primary: Int, val second: Int)

    val CHRISTMAS = Season("christmas", "Christmas", "🎄", 0xC62828, 0x2E7D32)
    val HOGMANAY = Season("hogmanay", "Hogmanay", "🥂", 0x283593, 0xC9A227)
    val BURNS = Season("burns", "Burns Night", "🏴", 0x1565C0, 0x2E7D32)
    val ST_ANDREWS = Season("st_andrews", "St Andrew's Day", "🏴", 0x0065BD, 0x90CAF9)
    val VALENTINES = Season("valentines", "Valentine's Day", "💘", 0xD81B60, 0xF48FB1)
    val PANCAKE = Season("pancake", "Pancake Day", "🥞", 0xEF8F00, 0x8D6E63)
    val ST_PATRICKS = Season("st_patricks", "St Patrick's Day", "☘️", 0x2E7D32, 0xF9A825)
    val EASTER = Season("easter", "Easter", "🐣", 0x8E6CC9, 0xF2C94C)
    val EID = Season("eid", "Eid", "🌙", 0x00796B, 0xC9A227)
    val LUNAR = Season("lunar_new_year", "Lunar New Year", "🧧", 0xC62828, 0xF2B23E)
    val DIWALI = Season("diwali", "Diwali", "🪔", 0xE65100, 0x7B1FA2)
    val HANUKKAH = Season("hanukkah", "Hanukkah", "🕎", 0x1E5AAE, 0xB0BEC5)
    val PASSOVER = Season("passover", "Passover", "🍷", 0x6A1B9A, 0xC9A227)
    val ROSH = Season("rosh_hashanah", "Rosh Hashanah", "🍎", 0xC62828, 0xF2B23E)
    val VAISAKHI = Season("vaisakhi", "Vaisakhi", "🌾", 0xF57F17, 0x1565C0)
    val MOTHERS = Season("mothers", "Mother's Day", "💐", 0xC2185B, 0xF8BBD0)
    val FATHERS = Season("fathers", "Father's Day", "👔", 0x1565C0, 0x546E7A)
    val THANKSGIVING = Season("thanksgiving", "Thanksgiving", "🦃", 0xBF6A1F, 0x6D4C41)
    val JULY_4 = Season("july_4", "Independence Day", "🎆", 0x1565C0, 0xC62828)
    val HALLOWEEN = Season("halloween", "Halloween", "🎃", 0xEF6C00, 0x6A1B9A)

    /** The season for a date, given the feast days that are turned on. Earlier rules win. */
    fun on(d: LocalDate, enabled: Set<String>, dates: (String, Int) -> List<LocalDate> = ::datesOf): Season? {
        val y = d.year
        val md = MonthDay.from(d)
        fun between(a: MonthDay, b: MonthDay) = !md.isBefore(a) && !md.isAfter(b)
        fun near(id: String, before: Int, after: Int) = id in enabled && (dates(id, y) + dates(id, y + 1) + dates(id, y - 1)).any { f ->
            !d.isBefore(f.minusDays(before.toLong())) && !d.isAfter(f.plusDays(after.toLong())) }
        return when {
            near("eid_fitr", 1, 1) || near("eid_adha", 1, 1) -> EID
            near("diwali", 3, 1) -> DIWALI
            near("hanukkah", 0, 7) -> HANUKKAH
            near("passover", 0, 7) -> PASSOVER
            near("rosh_hashanah", 1, 1) -> ROSH
            near("vaisakhi", 1, 0) -> VAISAKHI
            near("lunar_new_year", 2, 3) -> LUNAR
            near("pancake", 0, 0) -> PANCAKE
            near("easter", 2, 0) -> EASTER
            near("st_patricks", 2, 0) -> ST_PATRICKS
            near("mothers_uk", 1, 0) || near("mothers_may", 1, 0) -> MOTHERS
            near("fathers", 1, 0) -> FATHERS
            near("valentines", 4, 0) -> VALENTINES
            near("burns", 4, 0) -> BURNS
            near("st_andrews", 4, 0) -> ST_ANDREWS
            near("thanksgiving", 2, 0) || near("thanksgiving_ca", 2, 0) -> THANKSGIVING
            near("july_4", 1, 0) -> JULY_4
            ("christmas" in enabled || "christmas_eve" in enabled) && between(MonthDay.of(12, 1), MonthDay.of(12, 26)) -> CHRISTMAS
            ("hogmanay" in enabled || "new_year" in enabled) && (between(MonthDay.of(12, 27), MonthDay.of(12, 31)) || between(MonthDay.of(1, 1), MonthDay.of(1, 2))) -> HOGMANAY
            between(MonthDay.of(10, 24), MonthDay.of(10, 31)) -> HALLOWEEN
            else -> null
        }
    }

    fun datesOf(id: String, y: Int): List<LocalDate> =
        runCatching { FeastDays.CATALOGUE.first { it.id == id }.dates(y) }.getOrDefault(emptyList())

    fun now(d: LocalDate = LocalDate.now()): Season? = on(d, runCatching { FeastDays.enabled() }.getOrDefault(emptySet()))
}
