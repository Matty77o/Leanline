package uk.matty77o.leanline.lemy

import android.content.Context

/** After a seizure calories are off, so Lemy doesn't talk about calories, budgets or deficits until the pause ends. */
object CalorieQuiet {
    private val CALORIE = Regex("(?i)kcal|calorie|budget|deficit|burn (it )?off|room for")
    fun on(ctx: Context) = uk.matty77o.leanline.data.SeizureSafetyPrefs.isRestricted(ctx)
    fun mentionsCalories(text: String) = CALORIE.containsMatchIn(text)
    val restLine = Line("Calories are off for now after your seizure, so no numbers from me. Eat what you fancy, have a drink, and keep an eye on your sugars.", Mood.HAPPY)
    /** The line as it is, or Lemy's rest line instead when it's about calories and calories are off. */
    fun filter(ctx: Context, line: Line): Line = if (on(ctx) && mentionsCalories(line.text)) restLine else line
}
