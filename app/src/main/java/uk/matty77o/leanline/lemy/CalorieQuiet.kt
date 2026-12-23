package uk.matty77o.leanline.lemy

import android.content.Context

/** After a seizure, on a break and on feast days calories are off, so Lemy doesn't talk about calories, budgets or deficits until the pause ends. */
object CalorieQuiet {
    private val CALORIE = Regex("(?i)kcal|calorie|budget|deficit|burn (it )?off|room for")
    fun on(ctx: Context) = uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx) || feast() != null
    private fun feast() = uk.matty77o.leanline.engine.FeastDays.on(uk.matty77o.leanline.data.Dates.today())
    fun mentionsCalories(text: String) = CALORIE.containsMatchIn(text)
    val restLine: Line get() = feast()?.let { Line("It's ${it.name}! Calories are off today, so no numbers from me. Enjoy it.", Mood.HAPPY) }
        ?: Line("Calories are off for now while you rest, so no numbers from me. Eat what you fancy and have a drink.", Mood.HAPPY)
    /** The line as it is, or Lemy's rest line instead when it's about calories and calories are off. */
    fun filter(ctx: Context, line: Line): Line = if (on(ctx) && mentionsCalories(line.text)) restLine else line
}
