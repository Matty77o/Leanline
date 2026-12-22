package uk.matty77o.leanline.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import uk.matty77o.leanline.engine.Nutrients
import java.io.File

/**
 * Leanline's own simple recipes from around the world (breakfast, lunch, dinner and snacks), plus any fresh ideas the
 * person's AI Worker has written. Every ingredient is a CoFID 2021 food, so the nutrition is calculated, never made
 * up. Extras (herbs, spices, stock) aren't counted.
 */
object WorldRecipes {
    data class Ing(val shop: String, val grams: Double, val code: String, val food: CoFidFood?)
    data class Recipe(val name: String, val cuisine: String, val portions: Int, val minutes: Int, val ingredients: List<Ing>,
                      val extras: List<String>, val steps: List<String>, val meals: List<String> = listOf("dinner"), val ai: Boolean = false) {
        /** Whole-recipe nutrition from CoFID; per portion = ÷ portions. */
        val total: Nutrients get() = ingredients.fold(Nutrients.ZERO) { acc, i -> i.food?.let { f ->
            acc + Nutrients(f.kcal, f.protein, f.fat, f.satFat, f.carbs, f.sugars, f.fibre ?: 0.0, f.salt).scale(i.grams / 100.0) } ?: acc }
        val perPortion: Nutrients get() = total.scale(1.0 / portions)

        fun toJson(): JSONObject = JSONObject().put("name", name).put("cuisine", cuisine).put("portions", portions).put("minutes", minutes)
            .put("meals", JSONArray(meals)).put("ai", ai).put("extras", JSONArray(extras)).put("steps", JSONArray(steps))
            .put("ingredients", JSONArray(ingredients.map { JSONObject().put("shop", it.shop).put("grams", it.grams).put("code", it.code) }))
    }

    val CUISINES = listOf("Turkish", "English", "Scottish", "Indian", "Italian", "Chinese", "Mexican", "Mediterranean")
    val MEALS = listOf("breakfast", "lunch", "dinner", "snack")

    @Volatile private var builtIn: List<Recipe>? = null
    @Volatile private var foods: Map<String, CoFidFood>? = null

    suspend fun foods(ctx: Context): Map<String, CoFidFood> = foods ?: CoFidDatabase.byCode(ctx).also { foods = it }

    /** Reads one recipe; null if any ingredient isn't in UK food data (so nothing is ever guessed). */
    fun fromJson(r: JSONObject, foods: Map<String, CoFidFood>, ai: Boolean = r.optBoolean("ai")): Recipe? {
        val l = r.optJSONArray("ingredients") ?: return null
        val ings = (0 until l.length()).map { j -> l.getJSONObject(j).let { x ->
            Ing(x.optString("shop").ifBlank { foods[x.getString("code")]?.name.orEmpty() }, x.getDouble("grams"), x.getString("code"), foods[x.getString("code")]) } }
        if (ings.isEmpty() || ings.any { it.food == null }) return null
        fun strs(k: String) = r.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        return Recipe(r.getString("name"), r.getString("cuisine"), r.optInt("portions", 2).coerceIn(1, 12), r.optInt("minutes", 20), ings,
            strs("extras"), strs("steps"), strs("meals").ifEmpty { listOf("dinner") }, ai)
    }

    private suspend fun builtIn(ctx: Context): List<Recipe> = builtIn ?: withContext(Dispatchers.IO) {
        val f = foods(ctx)
        val a = JSONObject(ctx.assets.open("world_recipes.json").bufferedReader().use { it.readText() }).getJSONArray("recipes")
        (0 until a.length()).mapNotNull { fromJson(a.getJSONObject(it), f, false) }.also { builtIn = it }
    }

    private fun aiFile(ctx: Context) = File(ctx.filesDir, "ai_recipes.json")

    /** Ideas the AI has written before (kept on the phone, newest first, up to 80). */
    suspend fun aiRecipes(ctx: Context): List<Recipe> = withContext(Dispatchers.IO) {
        val f = aiFile(ctx); if (!f.exists()) return@withContext emptyList()
        val foods = foods(ctx)
        runCatching { JSONArray(f.readText()).let { a -> (0 until a.length()).mapNotNull { fromJson(a.getJSONObject(it), foods, true) } } }.getOrDefault(emptyList())
    }

    suspend fun keepAi(ctx: Context, fresh: List<Recipe>) = withContext(Dispatchers.IO) {
        val all = (fresh + aiRecipes(ctx)).distinctBy { it.name.lowercase() }.take(80)
        aiFile(ctx).writeText(JSONArray(all.map { it.toJson() }).toString())
    }

    suspend fun all(ctx: Context): List<Recipe> = builtIn(ctx) + aiRecipes(ctx)

    /** The ingredients the AI may use: every food the built-in recipes use, with its UK food data name. */
    suspend fun vocabulary(ctx: Context): List<Pair<String, String>> =
        builtIn(ctx).flatMap { r -> r.ingredients.map { it.code to (it.food?.name ?: it.shop) } }.distinctBy { it.first }.sortedBy { it.second }
}

/** One week of meals (Monday to Sunday), kept on the phone with the recipes inside so it always opens the same. */
object WeekPlanStore {
    data class Day(val epochDay: Long, val meals: Map<String, WorldRecipes.Recipe>)
    data class Plan(val monday: Long, val days: List<Day>, val cuisines: List<String>, val usedAi: Boolean, val note: String = "")

    private fun file(ctx: Context) = File(ctx.filesDir, "week_plan.json")

    suspend fun load(ctx: Context): Plan? = withContext(Dispatchers.IO) {
        val f = file(ctx); if (!f.exists()) return@withContext null
        runCatching {
            val o = JSONObject(f.readText()); val foods = WorldRecipes.foods(ctx)
            val days = o.getJSONArray("days").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { d ->
                val m = d.getJSONObject("meals")
                Day(d.getLong("epochDay"), WorldRecipes.MEALS.mapNotNull { k -> m.optJSONObject(k)?.let { WorldRecipes.fromJson(it, foods) }?.let { k to it } }.toMap())
            } } }
            Plan(o.getLong("monday"), days, o.optJSONArray("cuisines")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(),
                o.optBoolean("usedAi"), o.optString("note"))
        }.getOrNull()
    }

    suspend fun save(ctx: Context, p: Plan) = withContext(Dispatchers.IO) {
        file(ctx).writeText(JSONObject().put("monday", p.monday).put("cuisines", JSONArray(p.cuisines)).put("usedAi", p.usedAi).put("note", p.note)
            .put("days", JSONArray(p.days.map { d -> JSONObject().put("epochDay", d.epochDay)
                .put("meals", JSONObject().apply { d.meals.forEach { (k, r) -> put(k, r.toJson()) } }) })).toString())
    }
}
