package uk.matty77o.leanline.glucose

import android.content.Context

/**
 * What Leanline knows about CamAPS FX's notification, for the banner on Today. Kept on the phone only.
 * The last unreadable text is kept so the banner can show what Leanline saw (it never leaves the phone).
 */
object CamApsStatus {
    private fun p(ctx: Context) = ctx.getSharedPreferences("camaps_status", Context.MODE_PRIVATE)
    fun seen(ctx: Context) = p(ctx).edit().putLong("seen", System.currentTimeMillis()).apply()
    fun parsed(ctx: Context) = p(ctx).edit().putLong("parsed", System.currentTimeMillis()).remove("raw").apply()
    fun unreadable(ctx: Context, raw: String) = p(ctx).edit().putLong("unreadable", System.currentTimeMillis()).putString("raw", raw).apply()
    fun setActive(ctx: Context, active: Boolean?) { if (active != null) p(ctx).edit().putBoolean("active", active).putLong("active_at", System.currentTimeMillis()).apply() }
    fun connected(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("connected", on).apply()

    enum class State { NO_ACCESS, NOT_RUNNING, NO_NOTIFICATION, UNREADABLE, NO_VALUE, STALE, OK, WAITING }
    data class Status(val state: State, val minutesSinceReading: Long?, val raw: String?)

    fun status(ctx: Context, lastReadingMs: Long?): Status {
        val s = p(ctx); val now = System.currentTimeMillis()
        val mins = lastReadingMs?.let { (now - it) / 60_000L }
        if (!CamApsListener.accessGranted(ctx)) return Status(State.NO_ACCESS, mins, null)
        val parsed = s.getLong("parsed", 0); val unreadable = s.getLong("unreadable", 0)
        if (unreadable > parsed && now - unreadable < 30 * 60_000L) {
            val raw = s.getString("raw", null)
            // CamAPS FX shows "---" (or similar) when it has no reading: sensor warming up or signal lost. Not a fault.
            val noValue = raw != null && Regex("""(?i)mmol|mg/dl""").containsMatchIn(raw) && Regex("""[-–—]{2,}""").containsMatchIn(raw)
            return Status(if (noValue) State.NO_VALUE else State.UNREADABLE, mins, raw)
        }
        if (mins != null && mins <= 12) return Status(State.OK, mins, null)
        if (CamApsListener.instance == null && !s.getBoolean("connected", false)) return Status(State.NOT_RUNNING, mins, null)
        if (s.contains("active") && !s.getBoolean("active", true)) return Status(State.NO_NOTIFICATION, mins, null)
        if (mins == null) return Status(State.WAITING, null, null)
        return Status(State.STALE, mins, null)
    }
}
