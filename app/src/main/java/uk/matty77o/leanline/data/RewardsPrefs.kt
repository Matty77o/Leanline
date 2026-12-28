package uk.matty77o.leanline.data

import android.content.Context
import uk.matty77o.leanline.engine.Rewards

/** Spent rewards, today's forfeit, shielded days and the calorie changes they make. Kept on this phone only. */
object RewardsPrefs {
    private const val PREFS = "rewards"
    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Everyone gets one break with the update; after that, breaks are earned. */
    fun starter(kind: Rewards.Kind): Int = if (kind == Rewards.Kind.DAY_OFF) 1 else 0
    fun spent(ctx: Context, kind: Rewards.Kind) = p(ctx).getInt("spent_${kind.name}", 0)
    fun spend(ctx: Context, kind: Rewards.Kind) = p(ctx).edit().putInt("spent_${kind.name}", spent(ctx, kind) + 1).commit()

    /** How many of each the reveal animation has already shown. */
    fun seen(ctx: Context, kind: Rewards.Kind) = p(ctx).getInt("seen_${kind.name}", 0)
    fun setSeen(ctx: Context, kind: Rewards.Kind, n: Int) = p(ctx).edit().putInt("seen_${kind.name}", n).apply()
    fun forfeitSeen(ctx: Context) = p(ctx).getLong("forfeit_seen", -1L)
    fun setForfeitSeen(ctx: Context, day: Long) = p(ctx).edit().putLong("forfeit_seen", day).apply()

    // No forfeits or penalties at all for under-18s or eating-disorder history.
    fun forfeitsOn(ctx: Context) = p(ctx).getBoolean("forfeits", true) && !uk.matty77o.leanline.engine.Safeguards.on(ctx)
    fun setForfeitsOn(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("forfeits", on).apply()

    data class Forfeit(val day: Long, val reason: String, val task: Rewards.Task, val penalty: Rewards.Penalty, val status: Rewards.Status)
    fun forfeit(ctx: Context): Forfeit? {
        val d = p(ctx).getLong("forfeit_day", -1L); if (d < 0) return null
        fun <E : Enum<E>> e(key: String, values: Array<E>, def: E) = values.firstOrNull { it.name == p(ctx).getString(key, null) } ?: def
        return Forfeit(d, p(ctx).getString("forfeit_reason", "").orEmpty(),
            e("forfeit_task", Rewards.Task.entries.toTypedArray(), Rewards.Task.WALK_5K),
            e("forfeit_penalty", Rewards.Penalty.entries.toTypedArray(), Rewards.Penalty.CARRY_OVER),
            e("forfeit_status", Rewards.Status.entries.toTypedArray(), Rewards.Status.PENDING))
    }

    /**
     * Saves the forfeit and carries out what its status means: the penalty when it's APPLIED (once), and calorie
     * penalties taken back when a pass or shield cancels it.
     */
    fun setForfeit(ctx: Context, f: Forfeit) {
        val old = forfeit(ctx)?.takeIf { it.day == f.day }
        p(ctx).edit().putLong("forfeit_day", f.day).putString("forfeit_reason", f.reason).putString("forfeit_task", f.task.name)
            .putString("forfeit_penalty", f.penalty.name).putString("forfeit_status", f.status.name).commit()
        val nowApplied = f.status == Rewards.Status.APPLIED && old?.status != Rewards.Status.APPLIED
        when (f.penalty) {
            Rewards.Penalty.CARRY_OVER -> setOwed(ctx, if (f.status == Rewards.Status.APPLIED) f.day + 1 else -1L)
            Rewards.Penalty.EXTRA_LOCK -> if (nowApplied && !ExerciseGate.blocked(ctx) && uk.matty77o.leanline.lock.LockPrefs.enabled(ctx))
                runCatching { uk.matty77o.leanline.lock.LockPrefs.lockNow(ctx) }
            Rewards.Penalty.LOSE_TREAT -> if (nowApplied) spend(ctx, Rewards.Kind.TREAT)
        }
    }

    /** A walking task carried over to this day (or -1). */
    fun owed(ctx: Context) = p(ctx).getLong("owed_day", -1L)
    fun setOwed(ctx: Context, day: Long) = p(ctx).edit().putLong("owed_day", day).apply()

    /** Calorie penalties were dropped: take back any still waiting on today or later. */
    fun dropOldCaloriePenalties(ctx: Context, today: Long) {
        if (p(ctx).getBoolean("no_kcal_penalties", false)) return
        entries(ctx).filter { (it.second == "forfeit" || it.second == "forfeit2") && it.first >= today }.forEach { setAdjust(ctx, it.first, it.second, 0.0) }
        p(ctx).edit().putBoolean("no_kcal_penalties", true).apply()
    }

    /** Days covered by a streak shield: skipped, like pause days. */
    fun shieldDays(ctx: Context): Set<Long> = p(ctx).getString("shield", "").orEmpty().split(';').mapNotNull { it.toLongOrNull() }.toSet()
    fun addShield(ctx: Context, day: Long) = p(ctx).edit().putString("shield", (shieldDays(ctx) + day).sorted().takeLast(60).joinToString(";")).commit()

    /** Calorie changes by day: "day:kind:kcal;…". */
    fun adjust(ctx: Context): Map<Long, Double> = entries(ctx).groupBy({ it.first }, { it.third }).mapValues { it.value.sum() }
    private fun entries(ctx: Context) = p(ctx).getString("adjust", "").orEmpty().split(';').mapNotNull { e ->
        val a = e.split(':'); if (a.size != 3) null else Triple(a[0].toLongOrNull() ?: return@mapNotNull null, a[1], a[2].toDoubleOrNull() ?: return@mapNotNull null)
    }
    fun setAdjust(ctx: Context, day: Long, kind: String, kcal: Double) {
        val keep = entries(ctx).filter { !(it.first == day && it.second == kind) && it.first >= day - 120 } +
            (if (kcal != 0.0) listOf(Triple(day, kind, kcal)) else emptyList())
        p(ctx).edit().putString("adjust", keep.joinToString(";") { "${it.first}:${it.second}:${it.third}" }).commit()
    }
    fun extraOn(ctx: Context, day: Long, kind: String) = entries(ctx).any { it.first == day && it.second == kind }
}

/** Reads today's log for checking a forfeit task. */
object RewardsData {
    suspend fun check(ctx: Context, day: Long, task: Rewards.Task): Rewards.TaskCheck {
        val dao = LeanDb.get(ctx).dao()
        val dl = task.deadlineMin
        val logs = dao.logsRange(day, day).filter { it.minuteOfDay < dl }
        return Rewards.TaskCheck(
            steps = dao.daysRange(day, day).firstOrNull()?.steps ?: 0,
            waterMl = dao.waterRange(day, day).filter { it.minuteOfDay < dl }.sumOf { it.ml },
            snackEntriesBeforeDeadline = logs.count { it.meal == "SNACKS" },
            breakfast = logs.any { it.meal == "BREAKFAST" }, lunch = logs.any { it.meal == "LUNCH" },
            workoutMin = dao.exercisesRange(day, day).filter { it.minuteOfDay < dl }.sumOf { it.minutes })
    }
}
