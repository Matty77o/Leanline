package uk.matty77o.leanline.setup

import android.content.Context
import uk.matty77o.leanline.engine.GlucoseWatch

/** What this person mainly wants from Leanline, and where their glucose comes from. Set by the setup wizard. */
object AppSetup {
    enum class Focus(val title: String, val detail: String) {
        WEIGHT("Lose weight and get fit", "Calories, weight trend, workouts and ${uk.matty77o.leanline.lemy.LemyName.value}'s challenges up front"),
        SUGAR_SLEEP("Sugar, exercise and sleep", "Glucose, activity and the sleep coach up front"),
        BOTH("A bit of everything", "Weight, sugar, activity and sleep together")
    }
    enum class GlucoseSource(val title: String, val detail: String) {
        NIGHTSCOUT("Nightscout", "Readings synced from your Nightscout site"),
        CAMAPS("CamAPS FX notification", "Read on the phone from CamAPS FX's ongoing notification"),
        NONE("No glucose monitor", "Skip glucose")
    }

    private fun p(ctx: Context) = ctx.getSharedPreferences("app_setup", Context.MODE_PRIVATE)
    fun done(ctx: Context) = p(ctx).getBoolean("done", false)
    fun focus(ctx: Context) = runCatching { Focus.valueOf(p(ctx).getString("focus", null)!!) }.getOrDefault(Focus.WEIGHT)
    fun source(ctx: Context) = runCatching { GlucoseSource.valueOf(p(ctx).getString("source", null)!!) }.getOrDefault(GlucoseSource.NIGHTSCOUT)
    fun save(ctx: Context, focus: Focus, source: GlucoseSource) =
        p(ctx).edit().putString("focus", focus.name).putString("source", source.name).putBoolean("done", true).apply()

    /** Where the setup wizard was left, so a trip to Settings never restarts it. */
    fun wizardStep(ctx: Context) = p(ctx).getInt("wizard_step", 0)
    fun setWizardStep(ctx: Context, step: Int) = p(ctx).edit().putInt("wizard_step", step).apply()
    /** Open the wizard at a named page (e.g. "SLEEP") next time, once. */
    fun setWizardGoto(ctx: Context, name: String) = p(ctx).edit().putString("wizard_goto", name).apply()
    fun takeWizardGoto(ctx: Context): String? = p(ctx).getString("wizard_goto", null)?.also { p(ctx).edit().remove("wizard_goto").apply() }
    fun draftFocus(ctx: Context) = runCatching { Focus.valueOf(p(ctx).getString("draft_focus", null)!!) }.getOrNull()
    fun draftSource(ctx: Context) = runCatching { GlucoseSource.valueOf(p(ctx).getString("draft_source", null)!!) }.getOrNull()
    fun saveDraft(ctx: Context, focus: Focus?, source: GlucoseSource?) =
        p(ctx).edit().putString("draft_focus", focus?.name).putString("draft_source", source?.name).apply()

    fun sleepFirst(ctx: Context) = focus(ctx) != Focus.WEIGHT
    fun glucoseFirst(ctx: Context) = focus(ctx) == Focus.SUGAR_SLEEP

    /** The hypo plan typed in from the diabetes team. Leanline only ever shows it back. */
    fun hypoPlan(ctx: Context): GlucoseWatch.HypoPlan? = p(ctx).let { s ->
        val f = s.getString("hypo_fast", "").orEmpty(); val sl = s.getString("hypo_slow", "").orEmpty()
        if (f.isBlank() && sl.isBlank()) null else GlucoseWatch.HypoPlan(f, sl)
    }
    fun saveHypoPlan(ctx: Context, fast: String, slow: String) = p(ctx).edit().putString("hypo_fast", fast.trim()).putString("hypo_slow", slow.trim()).apply()
    fun fallingAlerts(ctx: Context) = p(ctx).getBoolean("falling_alerts", true)
    fun setFallingAlerts(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("falling_alerts", on).apply()
}
