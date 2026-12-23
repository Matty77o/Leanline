package uk.matty77o.leanline.data

import android.content.Context
import uk.matty77o.leanline.engine.Rewards

/** Spent rewards, today's forfeit and the calorie changes they make. Kept on this phone only. */
object RewardsPrefs {
    private const val PREFS = "rewards"
    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Everyone gets one break with the update; after that, breaks are earned. */
    fun starter(kind: Rewards.Kind): Int = if (kind == Rewards.Kind.DAY_OFF) 1 else 0
    fun spent(ctx: Context, kind: Rewards.Kind) = p(ctx).getInt("spent_${kind.name}", 0)
    fun spend(ctx: Context, kind: Rewards.Kind) = p(ctx).edit().putInt("spent_${kind.name}", spent(ctx, kind) + 1).commit()

    fun forfeitsOn(ctx: Context) = p(ctx).getBoolean("forfeits", true)
    fun setForfeitsOn(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("forfeits", on).apply()

    data class Forfeit(val day: Long, val reason: String, val status: Rewards.Status)
    fun forfeit(ctx: Context): Forfeit? {
        val d = p(ctx).getLong("forfeit_day", -1L); if (d < 0) return null
        return Forfeit(d, p(ctx).getString("forfeit_reason", "").orEmpty(),
            runCatching { Rewards.Status.valueOf(p(ctx).getString("forfeit_status", "PENDING")!!) }.getOrDefault(Rewards.Status.PENDING))
    }
    fun setForfeit(ctx: Context, f: Forfeit) {
        p(ctx).edit().putLong("forfeit_day", f.day).putString("forfeit_reason", f.reason).putString("forfeit_status", f.status.name).commit()
        setAdjust(ctx, f.day, "forfeit", if (f.status == Rewards.Status.APPLIED) -Rewards.FORFEIT_KCAL else 0.0)
    }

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
    fun treatOn(ctx: Context, day: Long) = entries(ctx).any { it.first == day && it.second == "treat" }
}
