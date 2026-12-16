package uk.matty77o.leanline.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** UK formats: DD/MM/YYYY, 24-hour time, Europe/London. */
object Dates {
    val zone: ZoneId = ZoneId.of("Europe/London")
    private val ukDate = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.UK)
    private val nice = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)

    fun today(): Long = LocalDate.now(zone).toEpochDay()
    fun nowMinute(): Int = LocalTime.now(zone).let { it.hour * 60 + it.minute }
    fun uk(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(ukDate)
    fun friendly(epochDay: Long): String = when (epochDay - today()) {
        0L -> "Today"; -1L -> "Yesterday"; 1L -> "Tomorrow"
        else -> LocalDate.ofEpochDay(epochDay).format(nice)
    }
    fun time(minute: Int): String = String.format(Locale.UK, "%02d:%02d", minute / 60, minute % 60)
    fun clock(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().let { String.format(Locale.UK, "%02d:%02d", it.hour, it.minute) }
    fun ago(ms: Long): String {
        if (ms <= 0) return "never"
        val min = (System.currentTimeMillis() - ms) / 60000
        return when { min < 1 -> "just now"; min < 60 -> "$min min ago"; min < 1440 -> "${min / 60} h ago"; else -> uk(java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()) + " " + clock(ms) }
    }
    fun age(birthYear: Int): Int = LocalDate.now(zone).year - birthYear
}
