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

/** Who's eating, what they don't like and (optionally) how many calories a day they aim for. Kept on this phone. */
object PlanPeople {
    data class Person(val name: String, val dislikes: List<String>, val kcal: Int? = null)

    fun load(ctx: Context, defaults: List<String>): List<Person> {
        val raw = ctx.getSharedPreferences("world_recipes", Context.MODE_PRIVATE).getString("people", null)
        return raw?.let { runCatching { JSONArray(it).let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { o ->
            Person(o.getString("name"), o.optJSONArray("dislikes")?.let { d -> (0 until d.length()).map { d.getString(it) } }.orEmpty(),
                o.optInt("kcal", 0).takeIf { it > 0 }) } } } }.getOrNull() }
            ?: defaults.distinct().map { Person(it, emptyList()) }
    }
    fun save(ctx: Context, people: List<Person>) = ctx.getSharedPreferences("world_recipes", Context.MODE_PRIVATE).edit()
        .putString("people", JSONArray(people.map { JSONObject().put("name", it.name).put("dislikes", JSONArray(it.dislikes)).put("kcal", it.kcal ?: 0) }).toString()).apply()

    /** "mushrooms, fish , Olives" → ["mushrooms", "fish", "olives"]. */
    fun parse(text: String) = text.split(',', ';', '\n', '/').flatMap { it.split(" and ", " & ") }.map { it.trim().lowercase() }.filter { it.length >= 2 }.distinct()

    /** Words that stand for a whole group of foods. */
    private val GROUPS: Map<String, List<String>> = run {
        val fish = listOf("fish", "salmon", "cod", "haddock", "tuna", "kipper", "mackerel", "sardine", "pilchard", "trout", "anchovy", "hake", "pollock",
            "plaice", "sole", "herring", "sea bass", "seabass", "cullen skink")
        val shellfish = listOf("prawn", "shrimp", "crab", "lobster", "mussel", "squid", "calamari", "scallop", "clam", "oyster", "shellfish")
        val pork = listOf("pork", "ham", "bacon", "sausage", "gammon", "chorizo", "salami", "pancetta")
        val beef = listOf("beef", "steak", "beef mince", "stovies", "bolognese", "cottage pie", "chilli con carne")
        val lamb = listOf("lamb", "mutton", "haggis", "scotch broth")
        val poultry = listOf("chicken", "turkey", "duck", "poultry")
        val meat = pork + beef + lamb + poultry + listOf("meat", "mince", "haggis")
        val cheese = listOf("cheese", "cheddar", "feta", "halloumi", "hellim", "paneer", "parmesan", "mozzarella", "peynir", "quesadilla")
        val dairy = cheese + listOf("milk", "butter", "yoghurt", "yogurt", "cream", "dairy")
        val nuts = listOf("nut", "almond", "walnut", "peanut", "cashew", "hazelnut", "pistachio", "pecan")
        val gluten = listOf("bread", "toast", "toastie", "pasta", "spaghetti", "penne", "noodle", "couscous", "bulgur", "flour", "tortilla", "wrap", "wheat",
            "weetabix", "crumpet", "muesli", "burrito", "quesadilla", "tost", "pilavı")
        val pulses = listOf("bean", "lentil", "chickpea", "chick pea", "dal", "nohut", "mercimek", "fasulye", "chana")
        val spicy = listOf("chilli", "chili", "pul biber", "jalapeño", "jalapeno", "hot sauce", "curry", "masala", "tikka", "fajita")
        val peppers = listOf("capsicum", "green pepper", "red pepper", "yellow pepper", "peppers", "mixed peppers", "pepper paste")
        mapOf("fish" to fish, "seafood" to fish + shellfish, "shellfish" to shellfish, "pork" to pork, "beef" to beef, "lamb" to lamb,
            "chicken" to listOf("chicken"), "poultry" to poultry, "meat" to meat, "red meat" to pork + beef + lamb, "cheese" to cheese, "dairy" to dairy,
            "lactose" to dairy, "nut" to nuts, "gluten" to gluten, "wheat" to gluten, "pulse" to pulses, "bean" to pulses - listOf("lentil", "dal", "mercimek"),
            "spicy" to spicy, "spice" to spicy, "hot" to spicy, "pepper" to peppers, "egg" to listOf("egg", "omelette", "frittata", "menemen", "huevos", "eggs"),
            "vegetarian" to meat + fish + shellfish, "vegan" to meat + fish + shellfish + dairy + listOf("egg", "honey", "omelette", "frittata"),
            "onion" to listOf("onion", "spring onion", "red onion", "leek"), "mushroom" to listOf("mushroom"), "offal" to listOf("haggis", "liver"))
    }

    /** Phrases that look like a dislike but aren't it (olive oil isn't olives, chickpeas aren't peas, black pepper isn't peppers). */
    private val NOT = mapOf("olive" to listOf("olive oil", "oil, olive"), "pea" to listOf("chick peas", "chick pea", "chickpeas", "chickpea", "peanut"),
        "egg" to listOf("egg noodles", "noodles, egg", "eggplant"), "corn" to listOf("cornflour"), "nut" to listOf("nutmeg", "coconut"), "butter" to listOf("peanut butter"),
        "cream" to listOf("ice cream"), "milk" to listOf("coconut milk"), "lemon" to listOf("lemongrass"))

    private fun singular(w: String) = when {
        w.endsWith("ies") && w.length > 4 -> w.dropLast(3) + "y"
        w.endsWith("oes") || w.endsWith("ches") || w.endsWith("shes") -> w.dropLast(2)
        w.endsWith("s") && !w.endsWith("ss") && w.length > 3 -> w.dropLast(1)
        else -> w
    }

    private fun pattern(term: String): Regex {
        val t = singular(term.trim().lowercase())
        val plural = when { t.endsWith("y") -> "(y|ies)"; else -> "(s|es)?" }
        val base = if (t.endsWith("y")) Regex.escape(t.dropLast(1)) else Regex.escape(t)
        return Regex("(?<![\\p{L}])$base$plural(?![\\p{L}])")
    }

    /** The text a dislike is checked against: dish name, ingredients (shop and UK food data names) and extras that aren't optional. */
    fun searchText(r: WorldRecipes.Recipe): String = (listOf(r.name) + r.ingredients.flatMap { listOfNotNull(it.shop, it.food?.name) } +
        r.extras.filterNot { e -> e.contains("optional", true) || e.contains("not counted", true) }).joinToString(" | ").lowercase()

    /** Does the recipe contain something this person doesn't like? Groups count ("fish" covers salmon, tuna, haddock…). */
    fun dislikes(r: WorldRecipes.Recipe, dislikes: List<String>): Boolean {
        if (dislikes.isEmpty()) return false
        val full = searchText(r)
        return dislikes.any { raw ->
            val d = singular(raw.trim().lowercase())
            val terms = (GROUPS[d] ?: GROUPS[raw.trim().lowercase()] ?: listOf(d)).ifEmpty { listOf(d) }
            terms.any { term ->
                var text = full
                (NOT[singular(term)] ?: NOT[d]).orEmpty().forEach { text = text.replace(it, " ") }
                pattern(term).containsMatchIn(text)
            }
        }
    }
}

/** One week of meals (Monday to Sunday), kept on the phone with the recipes inside so it always opens the same. */
object WeekPlanStore {
    /** One dish on the plan: shared by everyone (person = null, the whole recipe) or one person's own portion. */
    data class Serving(val person: String?, val recipe: WorldRecipes.Recipe)
    data class Day(val epochDay: Long, val meals: Map<String, List<Serving>>, val portions: Map<String, Double> = emptyMap()) {
        /** Calories with one portion of each of this person's meals. */
        fun kcalOne(person: String?): Double = meals.values.sumOf { l ->
            (l.firstOrNull { it.person == null } ?: l.firstOrNull { it.person == person } ?: l.firstOrNull())?.recipe?.perPortion?.kcal ?: 0.0 }
        fun portionsOf(person: String?): Double = person?.let { portions[it] } ?: 1.0
    }
    data class Plan(val monday: Long, val days: List<Day>, val cuisines: List<String>, val usedAi: Boolean, val note: String = "",
                    val people: List<String> = emptyList()) {
        /** Calories for one person that day: a portion of each shared dish plus their own. */
        fun kcalFor(d: Day, person: String?): Double = d.kcalOne(person) * d.portionsOf(person)
        val split: Boolean get() = days.any { d -> d.meals.values.any { l -> l.any { it.person != null } } }
    }

    private fun file(ctx: Context) = File(ctx.filesDir, "week_plan.json")

    suspend fun load(ctx: Context): Plan? = withContext(Dispatchers.IO) {
        val f = file(ctx); if (!f.exists()) return@withContext null
        runCatching {
            val o = JSONObject(f.readText()); val foods = WorldRecipes.foods(ctx)
            fun strs(a: JSONArray?) = a?.let { x -> (0 until x.length()).map { x.getString(it) } }.orEmpty()
            val days = o.getJSONArray("days").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { d ->
                val m = d.getJSONObject("meals")
                val por = d.optJSONObject("portions")?.let { po -> po.keys().asSequence().associateWith { po.getDouble(it) } }.orEmpty()
                Day(d.getLong("epochDay"), portions = por, meals = WorldRecipes.MEALS.mapNotNull { k ->
                    val l = m.optJSONArray(k)?.let { arr -> (0 until arr.length()).mapNotNull { j -> arr.getJSONObject(j).let { sv ->
                        WorldRecipes.fromJson(sv.getJSONObject("recipe"), foods)?.let { Serving(sv.optString("person").ifBlank { null }, it) } } } }
                        ?: m.optJSONObject(k)?.let { WorldRecipes.fromJson(it, foods) }?.let { listOf(Serving(null, it)) }
                    l?.takeIf { it.isNotEmpty() }?.let { k to it } }.toMap())
            } } }
            Plan(o.getLong("monday"), days, strs(o.optJSONArray("cuisines")), o.optBoolean("usedAi"), o.optString("note"), strs(o.optJSONArray("people")))
        }.getOrNull()
    }

    suspend fun save(ctx: Context, p: Plan) = withContext(Dispatchers.IO) {
        file(ctx).writeText(JSONObject().put("monday", p.monday).put("cuisines", JSONArray(p.cuisines)).put("usedAi", p.usedAi).put("note", p.note)
            .put("people", JSONArray(p.people))
            .put("days", JSONArray(p.days.map { d -> JSONObject().put("epochDay", d.epochDay).put("portions", JSONObject(d.portions as Map<*, *>))
                .put("meals", JSONObject().apply { d.meals.forEach { (k, l) -> put(k, JSONArray(l.map { sv ->
                    JSONObject().put("person", sv.person ?: "").put("recipe", sv.recipe.toJson()) })) } }) })).toString())
    }
}
