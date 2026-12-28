package uk.matty77o.leanline.engine

import android.content.Context

/**
 * Extra protection for under-18s and anyone who has told Lemy about a past or current eating disorder.
 * Features that push restriction, compensating for food, body checking or punishment are locked for them,
 * not just switched off, and can't be turned back on while the reason applies.
 *
 * Locked for both:
 *  - the exercise lock (phone locked until you exercise) and every "penalty" for going over
 *  - "Meal & exercise" (planning exercise to make up for a meal), feast burn-off and borrowing calories from tomorrow
 *  - snack pattern alerts
 *  - progress photos and body measurements
 *  - fasting windows and the fasting timer
 * Under-18s also: no weight-loss deficit at all (the target is what your body needs) and no alcohol tracking.
 * Eating-disorder history: weight loss no faster than the gentle pace (about ½ lb a week).
 * Safety features (like the not eaten enough warning) are never locked.
 */
object Safeguards {
    private const val P = "safeguards"
    const val GENTLE_KG_PER_WEEK = 0.25

    fun isMinor(birthYear: Int?, now: Int = java.time.LocalDate.now().year) = birthYear != null && now - birthYear < 18

    /** Called whenever the profile changes, so background parts of the app (alarms, notifications) know too. */
    fun update(ctx: Context, minor: Boolean, eatingDisorder: Boolean) {
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putBoolean("minor", minor).putBoolean("ed", eatingDisorder).apply()
        if (minor || eatingDisorder) runCatching { uk.matty77o.leanline.lock.LockPrefs.setEnabled(ctx, false) }
    }
    fun minor(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getBoolean("minor", false)
    fun eatingDisorder(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getBoolean("ed", false)
    fun on(ctx: Context) = minor(ctx) || eatingDisorder(ctx)

    /** The weight-loss pace actually used. */
    fun pace(goalKgPerWeek: Double, minor: Boolean, eatingDisorder: Boolean) = when {
        minor -> 0.0
        eatingDisorder -> goalKgPerWeek.coerceAtMost(GENTLE_KG_PER_WEEK)
        else -> goalKgPerWeek
    }

    /** Plain words for a locked screen or switch. */
    fun reason(ctx: Context) = reason(minor(ctx))
    fun reason(minor: Boolean) = if (minor)
        "This is switched off for under-18s. Growing bodies need regular meals, so Lemy keeps things to healthy habits rather than cutting back."
    else "This is switched off because you've told Lemy about an eating disorder. It can make rules about food and exercise harder, so Lemy leaves it out. You can change this in Me → Health."
}
