package uk.matty77o.leanline.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import uk.matty77o.leanline.engine.SeizureEvent
import uk.matty77o.leanline.engine.SeizureSafety

/** Local event history survives app restarts and sign-out; independent of diabetes/profile mode. */
object SeizureSafetyPrefs {
    private const val PREFS = "seizure_safety"
    private const val KEY_EVENTS = "events"
    private const val KEY_TIMER = "timer_start_ms"
    private const val KEY_EXTENDED_END = "extended_end_ms"

    @Synchronized fun load(ctx: Context): List<SeizureEvent> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EVENTS, "[]") ?: "[]"
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val at = o.optLong("recordedAtMs", 0L)
                if (at <= 0L) null else SeizureEvent(at, o.optString("notes", ""),
                    o.optInt("durationSec", 0).takeIf { it > 0 }, if (o.has("convulsive")) o.optBoolean("convulsive") else null,
                    o.optLong("restrictionStartedAtMs", at))
            }.sortedBy { it.recordedAtMs }
        }.getOrDefault(emptyList())
    }

    /** Adds an event, or replaces [old] when it's being corrected. */
    @Synchronized fun record(ctx: Context, event: SeizureEvent, old: SeizureEvent? = null): List<SeizureEvent> {
        val pauseStart = old?.restrictionStartedAtMs ?: System.currentTimeMillis()
        return store(ctx, load(ctx).filter { it != old } + event.copy(notes = event.notes.trim(), restrictionStartedAtMs = pauseStart))
    }

    /** For an entry made by mistake. */
    @Synchronized fun remove(ctx: Context, event: SeizureEvent): List<SeizureEvent> = store(ctx, load(ctx).filter { it != event })

    private fun store(ctx: Context, list: List<SeizureEvent>): List<SeizureEvent> {
        val events = list.sortedBy { it.recordedAtMs }
        val a = JSONArray()
        events.forEach { e ->
            val o = JSONObject().put("recordedAtMs", e.recordedAtMs).put("notes", e.notes)
                .put("restrictionStartedAtMs", e.restrictionStartedAtMs)
            e.durationSec?.let { o.put("durationSec", it) }
            e.convulsive?.let { o.put("convulsive", it) }
            a.put(o)
        }
        check(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_EVENTS, a.toString()).commit())
        return events
    }

    /** Start of a seizure being timed right now, or 0. Kept on disk so closing the app doesn't lose it. */
    fun timerStart(ctx: Context): Long = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_TIMER, 0L)
    fun setTimerStart(ctx: Context, ms: Long) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_TIMER, ms).commit() }

    @Synchronized fun extend(ctx: Context, nowMs: Long = System.currentTimeMillis()): Long {
        val end = maxOf(restrictionEndMs(ctx), nowMs + SeizureSafety.RESTRICTION_MS)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_EXTENDED_END, end).commit()
        return end
    }

    fun restrictionEndMs(ctx: Context): Long = maxOf(
        SeizureSafety.restrictionEndMs(load(ctx)),
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_EXTENDED_END, 0L)
    )
    /** True during a seizure pause or a "take a break" day: both stop exercise, alarms and calorie logging. */
    fun isRestricted(ctx: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs < restrictionEndMs(ctx) || BreakPrefs.active(ctx, nowMs) || feastNow(nowMs)
    /** When everything starts again: the later of the seizure pause, a break and today's feast days. */
    fun pauseEndMs(ctx: Context): Long = maxOf(restrictionEndMs(ctx), BreakPrefs.endMs(ctx), feastEndMs())

    /** Feast days are a whole day off: no exercise, lock, move alarm, nudges or reminders (glucose alerts carry on). */
    fun feastNow(nowMs: Long = System.currentTimeMillis()): Boolean =
        uk.matty77o.leanline.engine.FeastDays.isFeast(java.time.Instant.ofEpochMilli(nowMs).atZone(Dates.zone).toLocalDate().toEpochDay())
    /** Midnight after the last feast day in a row starting today, or 0 when today isn't one. */
    fun feastEndMs(nowMs: Long = System.currentTimeMillis()): Long {
        var d = java.time.Instant.ofEpochMilli(nowMs).atZone(Dates.zone).toLocalDate().toEpochDay()
        if (!uk.matty77o.leanline.engine.FeastDays.isFeast(d)) return 0L
        while (uk.matty77o.leanline.engine.FeastDays.isFeast(d)) d++
        return java.time.LocalDate.ofEpochDay(d).atStartOfDay(Dates.zone).toInstant().toEpochMilli()
    }
}
