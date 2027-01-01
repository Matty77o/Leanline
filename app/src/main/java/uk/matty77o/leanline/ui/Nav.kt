package uk.matty77o.leanline.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.FoodEntity
import uk.matty77o.leanline.engine.Meal

/** Pages that open on top of the tabs, each with a back arrow. */
sealed interface Route {
    data class AddFood(val meal: Meal, val day: Long, val scan: Boolean = false, val recipeId: Long? = null) : Route
    data class Portion(val food: FoodEntity, val meal: Meal, val day: Long, val recipeId: Long? = null) : Route
    data class ManualFood(val meal: Meal, val day: Long, val prefill: FoodEntity?, val note: String?, val blanks: Set<String> = emptySet(), val recipeId: Long? = null) : Route
    data class AddExercise(val day: Long) : Route
    data class ExerciseDetail(val id: Long, val askScreenshot: Boolean = false) : Route
    data object Track : Route
    data class ToiletEdit(val day: Long, val id: Long? = null, val urine: Boolean = true, val bowel: Boolean = false) : Route
    data class RecipeEditor(val id: Long) : Route
    data object Recipes : Route
    data object Reminders : Route
    data object Goals : Route
    data object Connections : Route
    data object Layout : Route
    data object Data : Route
    data object About : Route
    data object Assistant : Route
    data object Cravings : Route
    data class CofidFoods(val meal: Meal, val day: Long) : Route
    data object ProductCompare : Route
    data object Lemy : Route
    data object Shopping : Route
    data object Takeaway : Route
    data object Report : Route
    data class GpView(val days: Long) : Route
    data object InRange : Route
    data object FoodInsights : Route
    data object Restaurant : Route
    data object TreatScheduler : Route
    data object Rewards : Route
    data object FeastDays : Route
    data object Battery : Route
    data class Plus(val feature: uk.matty77o.leanline.plus.PlusFeature? = null) : Route
    data object LemyDesigner : Route
    data object Habits : Route
    data object WorldRecipes : Route
    data object WeekPlan : Route
    data object RecipeLink : Route
    data object NeedMore : Route
    data object Dance : Route
    data object Body : Route
    data object Achievements : Route
    data object Challenges : Route
    data object SoundVoice : Route
    data object MealPlan : Route
    data object WhatsNew : Route
    data object Setup : Route
    data object Pantry : Route
    data object Health : Route
    data object Strength : Route
    data object Insights : Route
    data object LemyPoints : Route
    data class LemyPointsRecipe(val recipe: uk.matty77o.leanline.net.LemyPointsCloud.Recipe, val community: Boolean) : Route
    data class EarnCalories(val kcal: Int, val quick: Boolean = false, val wanted: Int = kcal, /** Burning off grams of the focus (sugar, fat…) instead. */ val burnGrams: Double? = null) : Route
}

enum class Tab(val label: String) { TODAY("Today"), DIARY("Diary"), MOVE("Move"), PROGRESS("Progress"), ME("Me") }

class Nav {
    val stack = mutableStateListOf<Route>()
    var tab: Tab by mutableStateOf(Tab.TODAY)
    fun push(r: Route) { stack.add(r) }
    fun pop(): Boolean = if (stack.isNotEmpty()) { stack.removeAt(stack.size - 1); true } else false
    /** Replace the top page (e.g. search → portion → back to diary). */
    fun replace(r: Route) { if (stack.isNotEmpty()) stack.removeAt(stack.size - 1); stack.add(r) }
    fun home(tab: Tab) { stack.clear(); this.tab = tab }
}

val LocalNav = staticCompositionLocalOf<Nav> { error("No Nav") }

fun mealForNow(): Meal {
    val m = Dates.nowMinute()
    return when { m < 10 * 60 + 30 -> Meal.BREAKFAST; m < 15 * 60 -> Meal.LUNCH; m < 17 * 60 -> Meal.SNACKS; m < 21 * 60 -> Meal.DINNER; else -> Meal.SNACKS }
}

val Meal.emoji get() = when (this) { Meal.BREAKFAST -> "🍳"; Meal.LUNCH -> "🥗"; Meal.DINNER -> "🍝"; Meal.SNACKS -> "🍎" }

val Meal.tint get() = when (this) { Meal.BREAKFAST -> OneUi.Amber; Meal.LUNCH -> OneUi.Green; Meal.DINNER -> OneUi.Purple; Meal.SNACKS -> OneUi.Pink }
