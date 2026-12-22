package uk.matty77o.leanline.data

import kotlin.math.roundToInt

/**
 * Chooses a week of meals. Rules, in order:
 * 1. Nobody gets a dish with something they don't like in it.
 * 2. Nothing repeats in the week. If a shared meal runs out of dishes everyone likes, each person gets their own.
 * 3. Only as a last resort a dish comes back, never on the same day and as far apart as possible (and the plan says so).
 * 4. The chosen cuisines first, mixed fairly; other cuisines only before anything repeats.
 * Portions are then set per person and day to get near their calories, if they gave a number.
 */
object WeekPlanner {
    data class Result(val days: List<WeekPlanStore.Day>, val repeated: Set<String>, val widened: Boolean)

    fun plan(all0: List<WorldRecipes.Recipe>, chosen: Set<String>, eaters: List<PlanPeople.Person>, splitLunch: Boolean,
             score: Map<String, Double>, monday: Long, kit: uk.matty77o.leanline.engine.Kitchen.Kit = uk.matty77o.leanline.engine.Kitchen.Kit()): Result {
        val all = all0.filter { uk.matty77o.leanline.engine.Kitchen.missing(it.steps, kit).isEmpty() }
        val lastDay = mutableMapOf<String, Int>()
        val perCuisine = mutableMapOf<String, Int>()
        val cap = if (chosen.size <= 1) 99 else maxOf(2, kotlin.math.ceil(7.0 / chosen.size).toInt())
        val repeated = mutableSetOf<String>(); var widened = false
        val likedCache = HashMap<Pair<String, String>, Boolean>()
        fun likes(p: PlanPeople.Person, r: WorldRecipes.Recipe) = likedCache.getOrPut(p.name to r.name) { !PlanPeople.dislikes(r, p.dislikes) }
        val slots = (0 until 7).map { mutableMapOf<String, List<WeekPlanStore.Serving>>() }
        fun today(day: Int) = slots[day].values.flatten().map { it.recipe.name }.toSet()
        fun liked(meal: String, who: List<PlanPeople.Person>) = all.filter { r -> meal in r.meals && who.all { likes(it, r) } }.sortedByDescending { score[it.name] ?: 0.0 }

        fun fresh(meal: String, who: List<PlanPeople.Person>): WorldRecipes.Recipe? {
            val ok = liked(meal, who).filter { it.name !in lastDay }
            val inCuisine = ok.filter { meal == "snack" || it.cuisine in chosen }
            return inCuisine.firstOrNull { meal == "snack" || (perCuisine["$meal/${it.cuisine}"] ?: 0) < cap }
                ?: inCuisine.firstOrNull()
                ?: ok.firstOrNull()?.also { widened = true }
        }
        fun again(meal: String, who: List<PlanPeople.Person>, day: Int): WorldRecipes.Recipe? {
            val t = today(day)
            return liked(meal, who).filter { it.name !in t }.minByOrNull { lastDay[it.name] ?: -99 }?.also { repeated += it.name }
        }
        fun take(r: WorldRecipes.Recipe, meal: String, day: Int): WorldRecipes.Recipe {
            lastDay[r.name] = day; perCuisine["$meal/${r.cuisine}"] = (perCuisine["$meal/${r.cuisine}"] ?: 0) + 1; return r
        }
        fun own(meal: String, day: Int) = eaters.mapNotNull { e ->
            (fresh(meal, listOf(e)) ?: again(meal, listOf(e), day))?.let { WeekPlanStore.Serving(e.name, take(it, meal, day)) } }

        for (meal in listOf("dinner", "lunch", "breakfast", "snack")) for (day in 0 until 7) {
            slots[day][meal] = when {
                meal == "lunch" && splitLunch && eaters.size > 1 -> own(meal, day)
                else -> fresh(meal, eaters)?.let { listOf(WeekPlanStore.Serving(null, take(it, meal, day))) }
                    ?: if (eaters.size > 1) own(meal, day)
                    else listOfNotNull(again(meal, eaters, day)?.let { WeekPlanStore.Serving(null, take(it, meal, day)) })
            }
        }
        val days = (0 until 7).map { i ->
            val meals = WorldRecipes.MEALS.mapNotNull { k -> slots[i][k]?.takeIf { it.isNotEmpty() }?.let { k to it } }.toMap()
            val base = WeekPlanStore.Day(monday + i, meals)
            base.copy(portions = eaters.filter { (it.kcal ?: 0) > 0 }.associate { e -> e.name to portionsFor(e.kcal!!.toDouble(), base.kcalOne(e.name)) })
        }
        return Result(days, repeated, widened)
    }

    /** Portions (in quarters, 0.5 to 2.5) that bring one portion of each meal near the person's calories. */
    fun portionsFor(target: Double, onePortionDay: Double): Double {
        if (onePortionDay <= 0 || target <= 0) return 1.0
        return ((target / onePortionDay) * 4).roundToInt().div(4.0).coerceIn(0.5, 2.5)
    }

    /** "1½", "2", "¾". */
    fun portionText(p: Double): String {
        val whole = p.toInt(); val q = ((p - whole) * 4).roundToInt()
        val frac = when (q) { 1 -> "¼"; 2 -> "½"; 3 -> "¾"; else -> "" }
        return if (whole == 0) frac.ifEmpty { "0" } else "$whole$frac"
    }

    /** Rounds a shopping amount up to something you can actually weigh out or buy. */
    fun buyable(g: Double): Double = when {
        g <= 0 -> 0.0
        g < 100 -> kotlin.math.ceil(g / 10) * 10
        g < 1000 -> kotlin.math.ceil(g / 50) * 50
        else -> kotlin.math.ceil(g / 100) * 100
    }
}
