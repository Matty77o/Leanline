package uk.matty77o.leanline.data

import android.content.Context

/**
 * Hypo lock: while glucose is low (or under 5 and falling), and for 30 minutes after it's back up, no exercise. The
 * exercise lock, hourly move alarm, walk prompts and blocked workout apps are all held back, the same as after a
 * seizure. Unlike a seizure, the calorie target and everything else carry on as normal.
 */
object HypoLock {
    private const val PREFS = "hypo_lock"
    const val RECOVER_MS = 30L * 60_000L

    fun enabled(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", true)
    fun setEnabled(ctx: Context, on: Boolean) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()

    fun active(ctx: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!enabled(ctx)) return false
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val low = runCatching { !uk.matty77o.leanline.lemy.LemyPrefs.glucoseOkForExercise(ctx, nowMs) }.getOrDefault(false)
        if (low) { p.edit().putLong("last_low", nowMs).apply(); return true }
        return nowMs - p.getLong("last_low", 0L) in 0 until RECOVER_MS
    }
}

/** Anything that stops exercise right now: the 48 hours after a seizure, or a hypo lock. */
object ExerciseGate {
    fun blocked(ctx: Context, nowMs: Long = System.currentTimeMillis()) = SeizureSafetyPrefs.isRestricted(ctx, nowMs) || HypoLock.active(ctx, nowMs)
    fun reason(ctx: Context): String = if (SeizureSafetyPrefs.feastNow() && SeizureSafetyPrefs.restrictionEndMs(ctx) <= System.currentTimeMillis())
        "for the holiday (" + (uk.matty77o.leanline.engine.FeastDays.on(Dates.today())?.name ?: "feast day") + ")"
        else if (BreakPrefs.active(ctx)) "while you're on a break" else if (SeizureSafetyPrefs.isRestricted(ctx)) "following your reported seizure" else "while your sugar is low"
}
