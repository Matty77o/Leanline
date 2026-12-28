package uk.matty77o.leanline.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.PantryItemEntity
import uk.matty77o.leanline.data.ShoppingItemEntity
import uk.matty77o.leanline.engine.SyncMerge
import java.io.ByteArrayOutputStream
import java.security.KeyStore
import java.security.SecureRandom
import java.sql.DriverManager
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Household sync: two phones with the same household code share What have I got and the shopping list, through
 * your own MySQL database. Recipes are shared too, marked with who made them, and so are foods typed in or corrected
 * by hand, so a fix on one phone fixes it on the other. Diaries, weights and health stay on each phone, and past diary
 * entries are never changed by a correction.
 *
 * - The database login is typed into the app and kept encrypted on the phone (Android Keystore). It is never in
 *   the app's code or on GitHub.
 * - Everything sent is encrypted with a key made from the household code, so the database host can't read it.
 * - Each household has its own table (named from a fingerprint of its code), holding only the list name, a time and
 *   the encrypted, compressed list. Friend groups never use this database: they go through the Lemy Worker.
 * - It stays far under 10 MB: compressed text, old deletions dropped, ticked-off shopping removed after 30 days,
 *   and a sync is refused if a list would ever pass 2 MB.
 */
object HouseholdSync {
    data class Config(val host: String, val port: Int, val db: String, val user: String, val password: String, val code: String)

    private const val P = "household_sync"
    private const val KEY = "leanline_household_sync"
    private const val MAX_BYTES = 2_000_000
    /** The old shared table (every household's rows together). Read once to move a household into its own table. */
    private const val OLD_TABLE = "leanline_household"
    /** Each household has its own table, named from a fingerprint of its code (the code itself is never stored). */
    internal fun tableFor(code: String) = "lemy_hh_" + SyncMerge.hash("table:" + code.uppercase().filter { it.isLetterOrDigit() })
    private fun createTable(conn: java.sql.Connection, t: String) = conn.createStatement().use {
        it.execute("CREATE TABLE IF NOT EXISTS $t (kind VARCHAR(24) NOT NULL PRIMARY KEY, updated BIGINT NOT NULL, data MEDIUMBLOB NOT NULL)") }

    // ---------- keeping the login safe on the phone ----------
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return g.generateKey()
    }
    internal fun seal(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }
    internal fun open(sealed: String): String {
        val b = Base64.decode(sealed, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12))
        return String(c.doFinal(b, 12, b.size - 12))
    }

    fun config(ctx: Context): Config? = runCatching {
        val s = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getString("cfg", null) ?: return null
        val j = JSONObject(open(s))
        Config(j.getString("host"), j.getInt("port"), j.getString("db"), j.getString("user"), j.getString("password"), j.getString("code"))
    }.getOrNull()

    fun save(ctx: Context, c: Config) {
        val j = JSONObject().put("host", c.host.trim()).put("port", c.port).put("db", c.db.trim()).put("user", c.user.trim()).put("password", c.password).put("code", c.code.trim())
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putString("cfg", seal(j.toString())).apply()
        schedule(ctx)
    }

    fun turnOff(ctx: Context) {
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().clear().apply()
        WorkManager.getInstance(ctx).cancelUniqueWork("household_sync"); WorkManager.getInstance(ctx).cancelUniqueWork("household_sync_soon")
    }

    fun status(ctx: Context): String? = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getString("status", null)
    private fun setStatus(ctx: Context, s: String) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putString("status", s).apply()

    /** A new household code to type on the other phone: 12 letters and numbers, easy to read (no 0/O or 1/l). */
    fun newCode(): String { val a = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; val r = SecureRandom(); return (1..12).map { a[r.nextInt(a.length)] }.joinToString("").chunked(4).joinToString("-") }

    // ---------- encrypting what's sent ----------
    internal fun codeKey(code: String): SecretKeySpec {
        val norm = code.uppercase().filter { it.isLetterOrDigit() }
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val k = f.generateSecret(PBEKeySpec(norm.toCharArray(), "leanline-household".toByteArray(), 60_000, 256)).encoded
        return SecretKeySpec(k, "AES")
    }
    private fun householdId(code: String) = SyncMerge.hash("household:" + code.uppercase().filter { it.isLetterOrDigit() }) +
        SyncMerge.hash("id2:" + code.uppercase().filter { it.isLetterOrDigit() })
    internal fun pack(text: String, k: SecretKeySpec): ByteArray {
        val bo = ByteArrayOutputStream(); GZIPOutputStream(bo).use { it.write(text.toByteArray()) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv))
        return iv + c.doFinal(bo.toByteArray())
    }
    internal fun unpack(b: ByteArray, k: SecretKeySpec): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, b, 0, 12))
        return GZIPInputStream(c.doFinal(b, 12, b.size - 12).inputStream()).bufferedReader().use { it.readText() }
    }

    // ---------- the lists ----------
    private fun pantryBody(p: PantryItemEntity) = JSONObject().put("place", p.place).put("name", p.name).put("brand", p.brand).put("barcode", p.barcode ?: JSONObject.NULL)
        .put("portionG", p.portionG ?: JSONObject.NULL).put("packG", p.packG ?: JSONObject.NULL).put("count", p.count).put("kcal", p.kcal).put("protein", p.protein)
        .put("fat", p.fat).put("carbs", p.carbs).put("sugars", p.sugars).put("fibre", p.fibre).put("salt", p.salt).put("isSnack", p.isSnack)
        .put("addedMs", p.addedMs).put("gramsLeft", p.gramsLeft ?: JSONObject.NULL).toString()
    private fun dbl(j: JSONObject, k: String) = if (j.isNull(k)) null else j.optDouble(k)
    private fun pantryFrom(uid: String, body: String, id: Long, updated: Long): PantryItemEntity { val j = JSONObject(body)
        return PantryItemEntity(id = id, place = j.getString("place"), name = j.getString("name"), brand = j.optString("brand"), barcode = if (j.isNull("barcode")) null else j.getString("barcode"),
            portionG = dbl(j, "portionG"), packG = dbl(j, "packG"), count = j.getInt("count"), kcal = j.getDouble("kcal"), protein = j.getDouble("protein"), fat = j.getDouble("fat"),
            carbs = j.getDouble("carbs"), sugars = j.getDouble("sugars"), fibre = j.optDouble("fibre", 0.0), salt = j.optDouble("salt", 0.0), isSnack = j.optBoolean("isSnack"),
            addedMs = j.optLong("addedMs"), gramsLeft = dbl(j, "gramsLeft"), uid = uid, updatedMs = updated) }
    // A recipe travels as one record: its food (name and per-100 g values), portions, cooked weight and every ingredient.
    private suspend fun recipeBodies(ctx: Context, dao: uk.matty77o.leanline.data.LeanDao): Map<String, String> = dao.allRecipes().mapNotNull { r ->
        val f = dao.foodById(r.foodId) ?: return@mapNotNull null
        val items = org.json.JSONArray(dao.recipeItemsNow(r.foodId).sortedBy { it.id }.map { i -> JSONObject().put("name", i.name).put("grams", i.grams)
            .put("kcal", i.kcal).put("protein", i.protein).put("fat", i.fat).put("satFat", i.satFat).put("carbs", i.carbs).put("sugars", i.sugars)
            .put("fibre", i.fibre).put("salt", i.salt).put("polyols", i.polyols) })
        r.uid to JSONObject().put("owner", r.owner ?: myName(ctx)).put("stockTaken", r.stockTaken).put("name", f.name).put("brand", f.brand).put("portions", r.portions).put("cooked", r.cookedWeightG ?: JSONObject.NULL)
            .put("servingG", f.servingG ?: JSONObject.NULL).put("servingLabel", f.servingLabel ?: JSONObject.NULL)
            .put("kcal", f.kcal).put("protein", f.protein).put("fat", f.fat).put("satFat", f.satFat).put("carbs", f.carbs).put("sugars", f.sugars)
            .put("fibre", f.fibre).put("salt", f.salt).put("polyols", f.polyols).put("items", items).toString()
    }.toMap()

    /** This phone's challenge days as sync records (also used by friend groups). */
    internal suspend fun challengeBodies(ctx: Context): Map<String, String> {
        val me = ChallengeStore.myId(ctx)
        return ChallengeStore.myDays(ctx).entries.associate { (d, v) -> "$me:$d" to JSONObject().put("name", myName(ctx)).put("steps", v[0])
            .put("burn", v[1]).put("mins", v[2]).put("m", v[3]).put("workouts", v[4]).toString() }
    }

    /** Your first name from setup, which goes with your recipes so the other phone can show who made them. */
    fun myName(ctx: Context): String = ctx.getSharedPreferences("me", Context.MODE_PRIVATE).getString("name", "").orEmpty().trim().ifBlank { "Me" }

    private suspend fun applyRecipe(ctx: Context, dao: uk.matty77o.leanline.data.LeanDao, uid: String, body: String) {
        val j = JSONObject(body)
        val existing = dao.recipeByUid(uid)
        val old = existing?.let { dao.foodById(it.foodId) }
        val food = (old ?: uk.matty77o.leanline.data.FoodEntity(name = "", kcal = 0.0, protein = 0.0, fat = 0.0, satFat = 0.0, carbs = 0.0, sugars = 0.0,
            fibre = 0.0, salt = 0.0, source = "RECIPE", reliability = "Your recipe (calculated from its ingredients)", ukConfirmed = true)).copy(
            name = j.getString("name"), brand = j.optString("brand"), servingG = dbl(j, "servingG"), servingLabel = if (j.isNull("servingLabel")) null else j.getString("servingLabel"),
            kcal = j.getDouble("kcal"), protein = j.getDouble("protein"), fat = j.getDouble("fat"), satFat = j.optDouble("satFat", 0.0), carbs = j.getDouble("carbs"),
            sugars = j.getDouble("sugars"), fibre = j.optDouble("fibre", 0.0), salt = j.optDouble("salt", 0.0), polyols = j.optDouble("polyols", 0.0))
        val id = dao.insertFood(food)
        dao.saveRecipe(uk.matty77o.leanline.data.RecipeEntity(id, j.getInt("portions"), dbl(j, "cooked"), uid,
            owner = j.optString("owner").takeIf { it.isNotBlank() && it != myName(ctx) },
            // Once either phone has taken the ingredients off, it stays taken.
            stockTaken = j.optBoolean("stockTaken") || existing?.stockTaken == true))
        dao.deleteRecipeItemsOf(id)
        val a = j.getJSONArray("items")
        dao.putRecipeItems((0 until a.length()).map { k -> val o = a.getJSONObject(k)
            uk.matty77o.leanline.data.RecipeItemEntity(recipeFoodId = id, name = o.getString("name"), grams = o.getDouble("grams"), kcal = o.getDouble("kcal"),
                protein = o.getDouble("protein"), fat = o.getDouble("fat"), satFat = o.optDouble("satFat", 0.0), carbs = o.getDouble("carbs"),
                sugars = o.getDouble("sugars"), fibre = o.optDouble("fibre", 0.0), salt = o.optDouble("salt", 0.0), polyols = o.optDouble("polyols", 0.0)) })
    }

    /** A recipe removed on the other phone: it leaves your recipe list; anything you already logged from it stays in your diary. */
    private suspend fun removeRecipe(dao: uk.matty77o.leanline.data.LeanDao, uid: String) {
        val r = dao.recipeByUid(uid) ?: return
        dao.deleteRecipeItemsOf(r.foodId); dao.deleteRecipeRow(r.foodId)
    }

    // A hand-entered or corrected food: matched by barcode, or by name and brand when there isn't one.
    private fun foodUid(f: uk.matty77o.leanline.data.FoodEntity) = f.barcode?.takeIf { it.isNotBlank() }?.let { "bc:$it" }
        ?: ("nm:" + f.name.trim().lowercase() + "|" + f.brand.trim().lowercase())
    private fun foodOwner(ctx: Context, f: uk.matty77o.leanline.data.FoodEntity) = f.reliability.removePrefix("Corrected by ").takeIf { f.reliability.startsWith("Corrected by ") } ?: myName(ctx)
    private suspend fun foodBodies(ctx: Context, dao: uk.matty77o.leanline.data.LeanDao): Map<String, String> =
        // The same food can be on a phone more than once (corrected twice, say). One entry per food: the newest.
        dao.manualFoodsNow().filter { it.name.isNotBlank() }.groupBy { foodUid(it) }
            .mapValues { (_, l) -> l.maxWith(compareBy<uk.matty77o.leanline.data.FoodEntity>({ it.lastVerifiedEpochSec ?: 0L }, { it.id })) }.values.associate { f ->
            foodUid(f) to JSONObject().put("owner", foodOwner(ctx, f)).put("name", f.name).put("brand", f.brand).put("barcode", f.barcode ?: JSONObject.NULL)
                .put("servingG", f.servingG ?: JSONObject.NULL).put("servingLabel", f.servingLabel ?: JSONObject.NULL).put("packageSize", f.packageSize ?: JSONObject.NULL)
                .put("isLiquid", f.isLiquid).put("kcal", f.kcal).put("protein", f.protein).put("fat", f.fat).put("satFat", f.satFat).put("carbs", f.carbs)
                .put("sugars", f.sugars).put("fibre", f.fibre).put("salt", f.salt).put("polyols", f.polyols).toString()
        }
    /** The other phone's correction replaces this phone's values for the same food. Favourites stay as they are here. */
    private suspend fun applyFood(ctx: Context, dao: uk.matty77o.leanline.data.LeanDao, body: String) {
        val j = JSONObject(body)
        val barcode = if (j.isNull("barcode")) null else j.getString("barcode")
        // Match exactly the same item the other phone has: by barcode if it has one, otherwise only hand-entered foods
        // without a barcode. Every copy on this phone gets the same values, so the two phones agree and it stops there.
        val matches = if (!barcode.isNullOrBlank()) dao.foodsByBarcode(barcode) else dao.manualsByNameBrand(j.getString("name"), j.optString("brand"))
        val owner = j.optString("owner").ifBlank { "the other phone" }
        val stamp = System.currentTimeMillis() / 1000
        fun apply(base: uk.matty77o.leanline.data.FoodEntity) = base.copy(name = j.getString("name"), brand = j.optString("brand"), barcode = barcode ?: base.barcode,
            servingG = dbl(j, "servingG"), servingLabel = if (j.isNull("servingLabel")) null else j.getString("servingLabel"),
            packageSize = if (j.isNull("packageSize")) null else j.getString("packageSize"), isLiquid = j.optBoolean("isLiquid"),
            kcal = j.getDouble("kcal"), protein = j.getDouble("protein"), fat = j.getDouble("fat"), satFat = j.optDouble("satFat", 0.0), carbs = j.getDouble("carbs"),
            sugars = j.getDouble("sugars"), fibre = j.optDouble("fibre", 0.0), salt = j.optDouble("salt", 0.0), polyols = j.optDouble("polyols", 0.0),
            source = "MANUAL", reliability = if (owner == myName(ctx)) "Entered by you" else "Corrected by $owner", ukConfirmed = true, lastVerifiedEpochSec = stamp)
        if (matches.isEmpty()) dao.insertFood(apply(uk.matty77o.leanline.data.FoodEntity(name = "", kcal = 0.0, protein = 0.0, fat = 0.0, satFat = 0.0,
            carbs = 0.0, sugars = 0.0, fibre = 0.0, salt = 0.0, source = "MANUAL", reliability = "")))
        else matches.forEach { dao.insertFood(apply(it)) }
    }

    private fun shopBody(s: ShoppingItemEntity) = JSONObject().put("name", s.name).put("amount", s.amount).put("done", s.done)
        .put("fromRecipe", s.fromRecipe ?: JSONObject.NULL).put("addedMs", s.addedMs).toString()
    private fun shopFrom(uid: String, body: String, id: Long, updated: Long): ShoppingItemEntity { val j = JSONObject(body)
        return ShoppingItemEntity(id = id, name = j.getString("name"), amount = j.optString("amount"), done = j.optBoolean("done"),
            fromRecipe = if (j.isNull("fromRecipe")) null else j.getString("fromRecipe"), addedMs = j.optLong("addedMs"), uid = uid, updatedMs = updated) }

    internal fun seen(ctx: Context, kind: String, prefs: String = P): Map<String, SyncMerge.Seen> =
        ctx.getSharedPreferences(prefs, Context.MODE_PRIVATE).getString("seen_$kind", null)?.let { s -> runCatching { JSONObject(s).let { j ->
            j.keys().asSequence().associateWith { k -> j.getString(k).split('|').let { SyncMerge.Seen(it[0], it[1].toLong()) } } } }.getOrNull() } ?: emptyMap()
    internal fun setSeen(ctx: Context, kind: String, l: List<SyncMerge.Rec>, prefs: String = P) {
        val j = JSONObject(); l.filter { !it.deleted }.forEach { j.put(it.uid, SyncMerge.hash(it.body) + "|" + it.updated) }
        ctx.getSharedPreferences(prefs, Context.MODE_PRIVATE).edit().putString("seen_$kind", j.toString()).apply()
    }

    /** Sync now. Returns a short status for the screen. */
    suspend fun syncNow(ctx: Context): String = withContext(Dispatchers.IO) {
        val c = config(ctx) ?: return@withContext "Household sync isn't set up."
        val msg = runCatching { run(ctx, c) }.getOrElse { "Couldn't sync: ${it.message ?: it.javaClass.simpleName}" }
        setStatus(ctx, msg); msg
    }

    /**
     * Opens the database. Tries an encrypted connection first; if the server doesn't offer one, connects without
     * (the lists themselves are still encrypted with the household code).
     */
    internal fun connect(c: Config): Pair<java.sql.Connection, Boolean> {
        Class.forName("com.mysql.jdbc.Driver")
        DriverManager.setLoginTimeout(20)
        val base = "jdbc:mysql://${c.host.trim()}:${c.port}/${c.db.trim()}?connectTimeout=20000&socketTimeout=30000&useUnicode=true&characterEncoding=utf8"
        return runCatching { DriverManager.getConnection("$base&useSSL=true&requireSSL=true&verifyServerCertificate=false", c.user.trim(), c.password) to true }
            .getOrElse { DriverManager.getConnection("$base&useSSL=false&allowPublicKeyRetrieval=true", c.user.trim(), c.password) to false }
    }

    private suspend fun run(ctx: Context, c: Config): String {
        val dao = LeanDb.get(ctx).dao()
        val hh = householdId(c.code); val k = codeKey(c.code); val now = System.currentTimeMillis()
        val (conn0, tls) = connect(c)
        conn0.use { conn ->
            val table = tableFor(c.code)
            createTable(conn, table)
            // Moving over from the old shared table: read this household's rows from there until its own table has them.
            fun oldRow(kind: String): ByteArray? = runCatching {
                conn.prepareStatement("SELECT data FROM $OLD_TABLE WHERE hh = ? AND kind = ?").use { st ->
                    st.setString(1, hh); st.setString(2, kind); st.executeQuery().use { rs -> if (rs.next()) rs.getBytes(1) else null } }
            }.getOrNull()
            var changed = 0
            val byKind = LinkedHashMap<String, Int>()
            var repaired = false
            // Step challenges: only when this phone has joined, or to take its steps back off after leaving.
            val joined = ChallengeStore.joined(ctx)
            val kinds = listOf("pantry", "shopping", "recipes", "foods") + if (joined || seen(ctx, "steps").isNotEmpty()) listOf("steps") else emptyList()
            for (kind in kinds) {
                val current: Map<String, String> = when (kind) {
                    "steps" -> if (!joined) emptyMap() else challengeBodies(ctx)
                    "pantry" -> dao.pantryNow().associate { it.uid to pantryBody(it) }
                    "recipes" -> recipeBodies(ctx, dao)
                    "foods" -> foodBodies(ctx, dao)
                    else -> dao.shoppingNow().filter { !(it.done && now - it.addedMs > 30L * 86_400_000) }.associate { it.uid to shopBody(it) }
                }
                val mine = SyncMerge.local(current, seen(ctx, kind), now)
                val stored = conn.prepareStatement("SELECT data FROM $table WHERE kind = ?").use { st ->
                    st.setString(1, kind); st.executeQuery().use { rs -> if (rs.next()) rs.getBytes(1) else null }
                } ?: oldRow(kind)
                // A copy that can't be decrypted can only mean someone tampered with it (each household's table is named and locked
                // by its own code). Nothing is lost: this phone's copy repairs it, and the other phone adds its own at its next sync.
                val remote = stored?.let { b -> runCatching { SyncMerge.decode(unpack(b, k)) }.getOrElse { repaired = true; emptyList() } } ?: emptyList()
                val merged = SyncMerge.prune(SyncMerge.merge(mine, remote), now)
                // Bring this phone up to date with anything newer from the other phone.
                val mineBy = mine.associateBy { it.uid }
                for (r in merged) {
                    val m = mineBy[r.uid]
                    if (m != null && m.updated == r.updated && m.deleted == r.deleted && m.body == r.body) continue
                    // A deletion note for something this phone never had (or already removed): nothing to do, and not a change.
                    // The shared copy keeps these notes for 60 days, so counting them made the same number show on every sync.
                    if (r.deleted && m == null) {
                        val here = when (kind) {
                            "shopping" -> dao.shoppingByUid(r.uid) != null; "pantry" -> dao.pantryByUid(r.uid) != null
                            "recipes" -> dao.recipeByUid(r.uid) != null; else -> false
                        }
                        if (!here) continue
                    }
                    if (kind != "steps") { changed++; byKind[kind] = (byKind[kind] ?: 0) + 1 }
                    if (kind == "steps") {
                        // Nothing to save here; the other phones' steps are kept below.
                    } else if (kind == "foods") {
                        // A food removed on one phone stays on the other: diary entries may still point at it.
                        if (!r.deleted) applyFood(ctx, dao, r.body)
                    } else if (kind == "recipes") {
                        if (r.deleted) removeRecipe(dao, r.uid) else applyRecipe(ctx, dao, r.uid, r.body)
                    } else if (kind == "pantry") {
                        if (r.deleted) dao.deletePantryUid(r.uid) else dao.savePantry(pantryFrom(r.uid, r.body, dao.pantryByUid(r.uid)?.id ?: 0, r.updated))
                    } else {
                        if (r.deleted) dao.deleteShoppingUid(r.uid) else dao.saveShopping(shopFrom(r.uid, r.body, dao.shoppingByUid(r.uid)?.id ?: 0, r.updated))
                    }
                }
                val bytes = pack(SyncMerge.encode(merged), k)
                if (bytes.size > MAX_BYTES) return "Not synced: the ${when (kind) { "pantry" -> "cupboard list"; "recipes" -> "recipes"; "foods" -> "corrected foods"; "steps" -> "step challenges"; else -> "shopping list" }} ${if (kind == "recipes" || kind == "foods" || kind == "steps") "are" else "is"} too big (over 2 MB)."
                conn.prepareStatement("INSERT INTO $table (kind, updated, data) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE updated = VALUES(updated), data = VALUES(data)").use { st ->
                    st.setString(1, kind); st.setLong(2, now); st.setBytes(3, bytes); st.executeUpdate()
                }
                // For steps, only this phone's own days count as "seen" (the others' are never on this phone as items).
                setSeen(ctx, kind, if (kind == "steps") merged.filter { it.uid.startsWith(ChallengeStore.myId(ctx) + ":") } else merged)
                if (kind == "steps") {
                    val me = ChallengeStore.myId(ctx); val cut = uk.matty77o.leanline.data.Dates.today() - 13
                    ChallengeStore.saveOthers(ctx, if (!joined) emptyMap() else merged.filter { !it.deleted && !it.uid.startsWith("$me:") &&
                        (it.uid.substringAfter(':').toLongOrNull() ?: 0) >= cut }.associate { it.uid to it.body })
                }
            }
            // Everything's in this household's own table now: take its rows out of the old shared one.
            runCatching { conn.prepareStatement("DELETE FROM $OLD_TABLE WHERE hh = ?").use { st -> st.setString(1, hh); st.executeUpdate() } }
            val t = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
            val names = mapOf("pantry" to "cupboard", "shopping" to "shopping", "recipes" to "recipes", "foods" to "foods")
            return "Synced at $t" + (if (changed > 0) " ($changed change${if (changed == 1) "" else "s"} from the other phone: " +
                byKind.entries.joinToString(", ") { "${names[it.key] ?: it.key} ${it.value}" } + ")" else "") +
                (if (repaired) ". The shared copy had been damaged, so this phone's copy was used to repair it." else "") +
                (if (!tls) ". The server has no encrypted connection, so only your lists are encrypted." else "")
        }
    }

    /** Tries the login and creates the table, without syncing anything. */
    suspend fun test(c: Config): String = withContext(Dispatchers.IO) {
        runCatching {
            val (conn, tls) = connect(c)
            conn.use { createTable(it, tableFor(c.code)) }
            if (tls) "Connected (encrypted connection)" else "Connected, but the server has no encrypted connection. Your lists are still encrypted with the household code."
        }.getOrElse { "Couldn't connect: ${it.message ?: it.javaClass.simpleName}" }
    }

    // ---------- when it runs ----------
    private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    fun schedule(ctx: Context) {
        if (config(ctx) == null) return
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("household_sync", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<HouseholdSyncWorker>(1, TimeUnit.HOURS).setConstraints(net).build())
        soon(ctx)
    }
    /** After a change: sync about 20 seconds later (several quick changes go together). */
    fun soon(ctx: Context) {
        if (ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getString("cfg", null) == null) return
        WorkManager.getInstance(ctx).enqueueUniqueWork("household_sync_soon", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<HouseholdSyncWorker>().setInitialDelay(20, TimeUnit.SECONDS).setConstraints(net).build())
    }
    /** Deletions are found by difference at the next sync; this just makes it happen soon. */
    fun deleted(ctx: Context, kind: String, uid: String) = soon(ctx)
}

class HouseholdSyncWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result { HouseholdSync.syncNow(applicationContext); return Result.success() }
}
