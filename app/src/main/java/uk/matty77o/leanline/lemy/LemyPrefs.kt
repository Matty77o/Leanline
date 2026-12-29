package uk.matty77o.leanline.lemy

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.ui.DashboardModel

/** Small on-device store for Lemy: on/off, where you dragged him, and today's numbers. */
object LemyPrefs {
    private const val PREFS = "lemy"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(ctx: Context) = prefs(ctx).getBoolean("enabled", true)
    fun setEnabled(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("enabled", on).apply()

    fun offsetY(ctx: Context, density: Float) = prefs(ctx).getInt("offset_y", (170 * density).toInt())
    fun saveOffsetY(ctx: Context, y: Int) = prefs(ctx).edit().putInt("offset_y", y).apply()

    /** Why Lemy is staying out of other apps right now even though switched on (a feast day), or null. */
    fun offTodayReason(): String? = if (uk.matty77o.leanline.data.SeizureSafetyPrefs.feastNow())
        uk.matty77o.leanline.engine.FeastDays.on(Dates.today())?.let { "Having ${it.name} off, so not popping up in other apps today. Back tomorrow." }
            ?: "Having the day off, so not popping up in other apps today." else null

    /** Is Lemy switched on in Android's accessibility settings? */
    fun serviceOn(ctx: Context): Boolean {
        val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(ctx, LemyService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    /**
     * The calorie target a past day really had: what Lemy last worked out that day, plus the calories from any steps
     * that were counted after that (a walk home after the app was last opened). Null if Lemy wasn't opened that day.
     */
    fun targetFor(ctx: Context, day: Long, finalSteps: Int?): Double? {
        val p = prefs(ctx)
        val t = p.getFloat("kcal_target_d$day", 0f).toDouble().takeIf { it > 0 } ?: return null
        val extra = ((finalSteps ?: 0) - p.getInt("steps_d$day", 0)).coerceAtLeast(0) * p.getFloat("kcal_per_step_d$day", 0f).toDouble()
        return t + extra
    }

    fun save(ctx: Context, m: DashboardModel) {
        val week = m.trend.takeIf { it.size >= 2 }?.let { t ->
            val last = t.last()
            val ref = t.lastOrNull { it.epochDay <= last.epochDay - 7 } ?: return@let null
            last.trend - ref.trend
        }
        // Each day's own target (it goes up as you move), kept for 40 days so summaries of past days use the right one.
        val today = Dates.today()
        val steps = m.day?.steps ?: 0
        val stepKcal = m.expenditure.kcalOf(uk.matty77o.leanline.engine.Expenditure.STEPS)
        prefs(ctx).edit()
            .putFloat("kcal_target_d$today", m.targets.kcal.toFloat())
            .putInt("steps_d$today", steps)
            .putFloat("kcal_per_step_d$today", if (steps > 500) (stepKcal / steps).toFloat() else 0f)
            .remove("kcal_target_d${today - 40}").remove("steps_d${today - 40}").remove("kcal_per_step_d${today - 40}")
            .apply()
        prefs(ctx).edit()
            .putLong("day", Dates.today())
            .putFloat("kcal_target", m.targets.kcal.toFloat())
            .putFloat("protein_target", m.targets.protein.toFloat())
            .putFloat("sugars_target", m.targets.sugars.toFloat()).putFloat("fat_target", m.targets.fat.toFloat())
            .putFloat("satfat_target", m.targets.satFat.toFloat()).putFloat("salt_target", m.targets.salt.toFloat()).putFloat("fibre_target", m.targets.fibre.toFloat())
            .putString("focus", uk.matty77o.leanline.ui.RingPrefs.focus(ctx).name)
            .apply {
                val (fe, ft) = when (uk.matty77o.leanline.ui.RingPrefs.focus(ctx)) {
                    uk.matty77o.leanline.engine.TodayRings.Metric.CARBS -> m.eaten.carbs to m.targets.carbs; uk.matty77o.leanline.engine.TodayRings.Metric.SUGARS -> m.eaten.sugars to m.targets.sugars
                    uk.matty77o.leanline.engine.TodayRings.Metric.FAT -> m.eaten.fat to m.targets.fat; uk.matty77o.leanline.engine.TodayRings.Metric.SAT_FAT -> m.eaten.satFat to m.targets.satFat
                    uk.matty77o.leanline.engine.TodayRings.Metric.SALT -> m.eaten.salt to m.targets.salt; uk.matty77o.leanline.engine.TodayRings.Metric.PROTEIN -> m.eaten.protein to m.targets.protein
                    uk.matty77o.leanline.engine.TodayRings.Metric.FIBRE -> m.eaten.fibre to m.targets.fibre; else -> -1.0 to 0.0 }
                putFloat("focus_eaten", fe.toFloat()).putFloat("focus_target", ft.toFloat())
            }
            .putFloat("protein_eaten", m.eaten.protein.toFloat())
            .putInt("water_target", uk.matty77o.leanline.remind.WaterPrefs.get(ctx).targetMl)
            .putInt("step_goal", 10_000)
            .putFloat("kcal_eaten", m.eaten.kcal.toFloat())
            .putFloat("carbs_target", m.targets.carbs.toFloat())
            .putFloat("carbs_eaten", m.eaten.carbs.toFloat())
            .apply { if (week != null) putFloat("week_change", week.toFloat()) else remove("week_change") }
            .putFloat("weight", m.trendKg.toFloat())
            .apply {
                val tonight = uk.matty77o.leanline.data.TakeawayPrefs.all(ctx).firstOrNull { it.day == Dates.today() }
                if (tonight != null) putFloat("takeaway_tonight", tonight.extraKcal.toFloat()) else remove("takeaway_tonight")
            }
            .apply {
                val g = m.glucose?.latest
                if (g != null) putFloat("glucose_mmol", g.mmol.toFloat()).putLong("glucose_ms", g.epochMs).putString("glucose_dir", g.direction ?: "")
            }
            .apply()
    }

    /** Lemy logged something himself: keep his numbers right until the app next refreshes them. */
    fun addEaten(ctx: Context, kcal: Double) {
        val p = prefs(ctx)
        if (p.getLong("day", 0) == Dates.today()) p.edit().putFloat("kcal_eaten", p.getFloat("kcal_eaten", 0f) + kcal.toFloat()).apply()
    }

    fun weightKg(ctx: Context) = prefs(ctx).getFloat("weight", 90f).toDouble()

    /**
     * Is it OK to ask for a burst of exercise right now? Not when the latest CGM reading (from the last 30 minutes)
     * is low-ish or dropping, because jumping about can push a falling glucose lower.
     */
    /** The latest reading (CamAPS FX or Nightscout), saved as each one arrives. */
    fun saveGlucose(ctx: Context, mmol: Double, ms: Long, dir: String?) =
        prefs(ctx).edit().putFloat("glucose_mmol", mmol.toFloat()).putLong("glucose_ms", ms).putString("glucose_dir", dir ?: "").apply()

    fun glucoseGate(ctx: Context, nowMs: Long = System.currentTimeMillis()): uk.matty77o.leanline.engine.GlucoseGate.Gate {
        val p = prefs(ctx)
        if (!p.contains("glucose_ms")) return uk.matty77o.leanline.engine.GlucoseGate.Gate.NORMAL
        return uk.matty77o.leanline.engine.GlucoseGate.decide(p.getFloat("glucose_mmol", 7f).toDouble(), p.getString("glucose_dir", null),
            (nowMs - p.getLong("glucose_ms", 0L)) / 60_000L)
    }

    fun glucoseOkForExercise(ctx: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        glucoseGate(ctx, nowMs) != uk.matty77o.leanline.engine.GlucoseGate.Gate.BLOCK

    fun snapshot(ctx: Context): DaySnapshot? {
        val p = prefs(ctx)
        if (!p.contains("day")) return null
        return DaySnapshot(
            kcalTarget = p.getFloat("kcal_target", 0f).toDouble(),
            kcalEaten = p.getFloat("kcal_eaten", 0f).toDouble(),
            carbsTarget = p.getFloat("carbs_target", 0f).toDouble(),
            carbsEaten = p.getFloat("carbs_eaten", 0f).toDouble(),
            weekChangeKg = if (p.contains("week_change")) p.getFloat("week_change", 0f).toDouble() else null,
            isToday = p.getLong("day", 0) == Dates.today(),
            takeawayTonight = if (p.contains("takeaway_tonight")) p.getFloat("takeaway_tonight", 0f).toDouble() else null,
            focus = p.getString("focus", null), focusEaten = p.getFloat("focus_eaten", 0f).toDouble(), focusTarget = p.getFloat("focus_target", 0f).toDouble()
        )
    }
}
