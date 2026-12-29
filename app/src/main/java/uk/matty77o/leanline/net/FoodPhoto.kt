package uk.matty77o.leanline.net

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Photo logging through the person's own Cloudflare Worker. A photo is only sent when they tap to take one.
 * The Worker returns food names and rough weights (or a menu's dishes); nutrition always comes from UK food data in
 * the app, and nothing is logged until the person confirms it. The Worker password is stored encrypted on the phone.
 */
object FoodPhoto {
    data class Item(val name: String, val grams: Double?, val confidence: String)
    data class Dish(val name: String, val printedKcal: Int?)
    data class Menu(val restaurant: String?, val dishes: List<Dish>)

    private fun p(ctx: Context) = ctx.getSharedPreferences("food_photo", Context.MODE_PRIVATE)
    fun url(ctx: Context) = p(ctx).getString("url", "").orEmpty()
    fun hasKey(ctx: Context) = !SecureStore.get(ctx, "food_photo_key").isNullOrBlank()
    fun configured(ctx: Context) = url(ctx).startsWith("https://") && hasKey(ctx)
    fun save(ctx: Context, url: String, key: String?) {
        p(ctx).edit().putString("url", url.trim().trimEnd('/')).apply()
        if (key != null) SecureStore.put(ctx, "food_photo_key", key.trim().ifBlank { null })
    }

    private suspend fun call(ctx: Context, path: String, body: JSONObject? = null, timeoutMs: Int = 60_000): JSONObject = withContext(Dispatchers.IO) {
        val base = url(ctx); val key = SecureStore.get(ctx, "food_photo_key").orEmpty()
        require(base.startsWith("https://")) { "Add your Worker address in Me → AI photos and ideas first." }
        require(key.isNotBlank()) { "Add your Worker password in Me → AI photos and ideas first." }
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000; c.readTimeout = timeoutMs
            c.setRequestProperty("x-leanline-key", key)
            if (body != null || path == "/setup") {
                c.requestMethod = "POST"; c.doOutput = true
                c.setRequestProperty("content-type", "application/json")
                c.outputStream.use { it.write((body ?: JSONObject()).toString().toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrElse { JSONObject().put("ok", false).put("error", "Unexpected reply (HTTP $code)") }
            if (code == 403) throw IllegalStateException("The Worker refused the password. Check it matches APP_KEY in Cloudflare.")
            if (code !in 200..299 || !json.optBoolean("ok")) throw IllegalStateException(json.optString("error", "HTTP $code"))
            json
        } finally { c.disconnect() }
    }

    /** Friend groups: registers a new group on your own Worker (needs your Worker password). */
    suspend fun createFriendGroup(ctx: Context, groupId: String) { call(ctx, "/friends/create", JSONObject().put("group", groupId), timeoutMs = 20_000) }

    /** "Test" in Me → AI photos and ideas: is the address right and the password accepted? Also notes which optional parts are on. */
    suspend fun ping(ctx: Context): String {
        val r = call(ctx, "/ping", timeoutMs = 20_000)
        val f = r.optJSONObject("features")
        if (f != null) p(ctx).edit().putString("features", f.toString()).apply() else p(ctx).edit().remove("features").apply()
        if (f == null) return "Works. (Update your Worker's code to see which parts are switched on.)"
        fun tick(k: String, label: String) = (if (f.optBoolean(k)) "✓ " else "✗ ") + label
        return "Works.\n" + listOf(tick("photos", "AI photos and ideas"), tick("voice", "Lemy's natural voice"), tick("friends", "Friend groups")).joinToString("\n") +
            (if (!f.optBoolean("photos") || !f.optBoolean("voice") || !f.optBoolean("friends")) "\nEach part is optional: the guide on Lemy's website shows how to switch on the ones you want." else "")
    }

    /**
     * Whether your Worker has an optional part switched on ("photos", "voice", "friends"), from the last Test or sync.
     * Null when it isn't known (an older Worker): then Lemy just tries, and shows the Worker's own message if it's off.
     */
    fun feature(ctx: Context, name: String): Boolean? =
        p(ctx).getString("features", null)?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }?.takeIf { it.has(name) }?.optBoolean(name)

    /** One-off acceptance of Meta's licence for the vision model. */
    suspend fun setup(ctx: Context): String = call(ctx, "/setup").optString("message")

    suspend fun analyse(ctx: Context, photo: File): Pair<List<Item>, String> {
        val r = call(ctx, "/analyse", JSONObject().put("image", dataUrl(photo)))
        val arr = r.optJSONArray("items")
        val items = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
            arr!!.optJSONObject(i)?.let { o -> Item(o.optString("name"), if (o.isNull("grams")) null else o.optDouble("grams").takeIf { it > 0 }, o.optString("confidence", "low")) }
        }.filter { it.name.isNotBlank() }
        return items to r.optString("notes")
    }

    /**
     * Fresh recipe ideas from the Worker's AI. Only sent: the meal, the cuisines, names of foods already in What have I
     * got, recipe names to avoid and the list of allowed ingredients. Nutrition is never taken from the AI: any recipe
     * with an ingredient that isn't in UK food data is dropped.
     */
    suspend fun recipes(ctx: Context, meal: String, cuisines: List<String>, have: List<String>, avoid: List<String>, count: Int,
                        vocabulary: List<Pair<String, String>>, dislikes: List<String> = emptyList(), kitchen: String = ""): List<uk.matty77o.leanline.data.WorldRecipes.Recipe> {
        val body = JSONObject().put("meal", meal).put("count", count)
            .put("cuisines", org.json.JSONArray(cuisines)).put("have", org.json.JSONArray(have.take(60))).put("avoid", org.json.JSONArray(avoid.take(40))).put("dislike", org.json.JSONArray(dislikes.take(30))).put("kitchen", kitchen)
            .put("ingredients", org.json.JSONArray(vocabulary.map { JSONObject().put("code", it.first).put("name", it.second) }))
        val r = call(ctx, "/recipes", body, timeoutMs = 120_000)
        val foods = uk.matty77o.leanline.data.WorldRecipes.foods(ctx)
        val arr = r.optJSONArray("recipes") ?: return emptyList()
        val portions = if (meal == "dinner") 4 else 2
        return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { o ->
            o.put("portions", portions).put("meals", org.json.JSONArray(listOf(meal)))
            runCatching { uk.matty77o.leanline.data.WorldRecipes.fromJson(o, foods, ai = true) }.getOrNull()
        } }
    }

    data class ParsedFood(val name: String, val day: Int?, val times: Int, val kcal: Int?)

    /** Reads a typed list of foods into rows. Calories only when the person wrote them; nothing is estimated. */
    suspend fun parseFoods(ctx: Context, text: String): List<ParsedFood> {
        val r = call(ctx, "/parse-foods", JSONObject().put("text", text), timeoutMs = 60_000)
        val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val a = r.optJSONArray("foods") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { o ->
            ParsedFood(o.optString("name").ifBlank { return@let null }, days.indexOf(o.optString("day")).takeIf { it >= 0 },
                o.optInt("times", 1).coerceIn(1, 7), o.optInt("kcal", 0).takeIf { it > 0 }) } }
    }

    suspend fun menu(ctx: Context, photo: File): Menu {
        val r = call(ctx, "/menu", JSONObject().put("image", dataUrl(photo)), timeoutMs = 90_000)
        val arr = r.optJSONArray("dishes")
        val dishes = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
            arr!!.optJSONObject(i)?.let { o -> Dish(o.optString("name"), if (o.isNull("printedKcal")) null else o.optInt("printedKcal").takeIf { it > 0 }) }
        }.filter { it.name.isNotBlank() }
        return Menu(if (r.isNull("restaurant")) null else r.optString("restaurant").takeIf { it.isNotBlank() }, dishes)
    }

    /** A shopping receipt: product names and how many (no prices, no nutrition). */
    suspend fun receipt(ctx: Context, photo: File): Pair<String?, List<Pair<String, Int>>> {
        // Receipts are long and the print is small, so they're sent a little sharper than food photos.
        val r = call(ctx, "/receipt", JSONObject().put("image", dataUrl(photo, 1600)), timeoutMs = 90_000)
        val arr = r.optJSONArray("items")
        val items = (0 until (arr?.length() ?: 0)).mapNotNull { i -> arr!!.optJSONObject(i)?.let { o -> o.optString("name").trim() to o.optInt("qty", 1).coerceIn(1, 49) } }
            .filter { it.first.isNotBlank() }
        return (if (r.isNull("shop")) null else r.optString("shop").takeIf { it.isNotBlank() }) to items
    }

    /** Shrinks the photo (longest side [maxSide] px, upright) and encodes it; the original stays on the phone. */
    suspend fun dataUrl(photo: File, maxSide: Int = 1024): String = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photo.absolutePath, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        var bmp = BitmapFactory.decodeFile(photo.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IllegalStateException("Couldn't read the photo")
        val rotation = runCatching { ExifInterface(photo.absolutePath).rotationDegrees }.getOrDefault(0)
        val scale = maxSide.toFloat() / maxOf(bmp.width, bmp.height)
        if (scale < 1f || rotation != 0) {
            val m = Matrix().apply { if (scale < 1f) postScale(scale, scale); if (rotation != 0) postRotate(rotation.toFloat()) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
        "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    // ---- photos kept with the logged meal ----
    fun photoDir(ctx: Context) = File(ctx.filesDir, "meal-photos").apply { mkdirs() }
    fun attach(ctx: Context, foodId: Long, photo: File) = p(ctx).edit().putString("photo_$foodId", photo.absolutePath).apply()
    fun photoFor(ctx: Context, foodId: Long?): File? = foodId?.let { p(ctx).getString("photo_$it", null) }?.let(::File)?.takeIf { it.exists() }
}
