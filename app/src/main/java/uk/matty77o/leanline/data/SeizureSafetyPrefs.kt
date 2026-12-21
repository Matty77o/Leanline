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
    private const val KEY_EXTENDED_END = "extended_end_ms"

    @Synchronized fun load(ctx: Context): List<SeizureEvent> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EVENTS, "[]") ?: "[]"
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val at = o.optLong("recordedAtMs", 0L)
                if (at <= 0L) null else SeizureEvent(at, o.optString("notes", ""))
            }.sortedBy { it.recordedAtMs }
        }.getOrDefault(emptyList())
    }

    @Synchronized fun record(ctx: Context, atMs: Long = System.currentTimeMillis(), notes: String = ""): List<SeizureEvent> {
        val events = (load(ctx) + SeizureEvent(atMs, notes.trim())).sortedBy { it.recordedAtMs }
        val a = JSONArray()
        events.forEach { e -> a.put(JSONObject().put("recordedAtMs", e.recordedAtMs).put("notes", e.notes)) }
        check(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_EVENTS, a.toString()).commit())
        return events
    }

    @Synchronized fun extend(ctx: Context, nowMs: Long = System.currentTimeMillis()): Long {
        val end = maxOf(restrictionEndMs(ctx), nowMs + SeizureSafety.RESTRICTION_MS)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_EXTENDED_END, end).commit()
        return end
    }

    @Synchronized fun updateNotes(ctx: Context, atMs: Long, notes: String): List<SeizureEvent> {
        val updated = load(ctx).map { if (it.recordedAtMs == atMs) it.copy(notes = notes.trim()) else it }
        val a = JSONArray()
        updated.forEach { e -> a.put(JSONObject().put("recordedAtMs", e.recordedAtMs).put("notes", e.notes)) }
        check(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_EVENTS, a.toString()).commit())
        return updated
    }

    fun restrictionEndMs(ctx: Context): Long = maxOf(
        SeizureSafety.restrictionEndMs(load(ctx)),
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_EXTENDED_END, 0L)
    )
    fun isRestricted(ctx: Context, nowMs: Long = System.currentTimeMillis()): Boolean = nowMs < restrictionEndMs(ctx)
}
