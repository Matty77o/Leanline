package uk.matty77o.leanline.data

import android.content.Context

/**
 * "I want a break": 24 hours off. Exercise, the exercise lock, the hourly move alarm, walk prompts and calorie
 * logging all stop, the same way they do after a seizure (it uses the same pause), but without any of the seizure
 * wording. Days touched by a break never break a streak or count towards the weekly balance.
 */
object BreakPrefs {
    private const val PREFS = "take_a_break"
    const val HOURS = 24
    const val MS = HOURS * 3_600_000L

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun endMs(ctx: Context): Long = p(ctx).getLong("end", 0L)
    fun active(ctx: Context, nowMs: Long = System.currentTimeMillis()) = nowMs < endMs(ctx)

    /** Starts a 24-hour break now and returns when it ends. */
    fun start(ctx: Context, nowMs: Long = System.currentTimeMillis()): Long {
        val end = nowMs + MS
        val past = p(ctx).getString("history", "").orEmpty()
        p(ctx).edit().putLong("start", nowMs).putLong("end", end)
            .putString("history", (past.split(';').filter { it.isNotBlank() }.takeLast(60) + "$nowMs-$end").joinToString(";")).commit()
        // Anything already running steps aside straight away.
        runCatching { if (uk.matty77o.leanline.lock.LockPrefs.locked(ctx)) uk.matty77o.leanline.lock.LockPrefs.unlock(ctx) }
        runCatching { ctx.stopService(android.content.Intent(ctx, uk.matty77o.leanline.move.MoveAlarmService::class.java)) }
        return end
    }

    /** Ends the break early. Today still counts as a break day. */
    fun stop(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
        if (!active(ctx, nowMs)) return
        val hist = p(ctx).getString("history", "").orEmpty().split(';').filter { it.isNotBlank() }.toMutableList()
        if (hist.isNotEmpty()) { val s = hist.last().substringBefore('-'); hist[hist.size - 1] = "$s-$nowMs" }
        p(ctx).edit().putLong("end", nowMs).putString("history", hist.joinToString(";")).commit()
        runCatching { uk.matty77o.leanline.lock.LockPrefs.scheduleNext(ctx, nowMs) }
    }

    /** Every day touched by a break, so it's never counted against you. */
    fun days(ctx: Context, zone: java.time.ZoneId = Dates.zone): Set<Long> =
        p(ctx).getString("history", "").orEmpty().split(';').filter { it.isNotBlank() }.flatMap { r ->
            val a = r.substringBefore('-').toLongOrNull() ?: return@flatMap emptyList()
            val b = r.substringAfter('-').toLongOrNull() ?: return@flatMap emptyList()
            val d0 = java.time.Instant.ofEpochMilli(a).atZone(zone).toLocalDate().toEpochDay()
            val d1 = java.time.Instant.ofEpochMilli(b).atZone(zone).toLocalDate().toEpochDay()
            (d0..d1).toList()
        }.toSet()
}
