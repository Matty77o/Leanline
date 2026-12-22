package uk.matty77o.leanline.data

import android.content.Context
import org.json.JSONObject
import uk.matty77o.leanline.engine.Nutrients

/**
 * Leanline's own simple recipes from around the world (Turkish, English, Scottish, Indian, Italian, Chinese, Mexican,
 * Mediterranean). Every ingredient is a CoFID 2021 food, so the nutrition is calculated, never made up. Extras
 * (herbs, spices, stock) aren't counted.
 */
object WorldRecipes {
    data class Ing(val shop: String, val grams: Double, val code: String, val food: CoFidFood?)
    data class Recipe(val name: String, val cuisine: String, val portions: Int, val minutes: Int, val ingredients: List<Ing>,
                      val extras: List<String>, val steps: List<String>) {
        /** Whole-dish nutrition from CoFID; per portion = ÷ portions. */
        val total: Nutrients get() = ingredients.fold(Nutrients.ZERO) { acc, i -> i.food?.let { f ->
            acc + Nutrients(f.kcal, f.protein, f.fat, f.satFat, f.carbs, f.sugars, f.fibre ?: 0.0, f.salt).scale(i.grams / 100.0) } ?: acc }
        val perPortion: Nutrients get() = total.scale(1.0 / portions)
    }

    @Volatile private var cache: List<Recipe>? = null

    suspend fun all(ctx: Context): List<Recipe> = cache ?: run {
        val foods = CoFidDatabase.byCode(ctx)
        val o = JSONObject(ctx.assets.open("world_recipes.json").bufferedReader().use { it.readText() })
        val a = o.getJSONArray("recipes")
        (0 until a.length()).map { i ->
            val r = a.getJSONObject(i)
            val ings = r.getJSONArray("ingredients").let { l -> (0 until l.length()).map { j -> l.getJSONObject(j).let { x ->
                Ing(x.getString("shop"), x.getDouble("grams"), x.getString("code"), foods[x.getString("code")]) } } }
            fun strs(k: String) = r.getJSONArray(k).let { l -> (0 until l.length()).map { l.getString(it) } }
            Recipe(r.getString("name"), r.getString("cuisine"), r.getInt("portions"), r.getInt("minutes"), ings, strs("extras"), strs("steps"))
        }.also { cache = it }
    }

    val CUISINES = listOf("Turkish", "English", "Scottish", "Indian", "Italian", "Chinese", "Mexican", "Mediterranean")
}
