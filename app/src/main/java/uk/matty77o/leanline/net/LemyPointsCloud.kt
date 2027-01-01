package uk.matty77o.leanline.net

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import uk.matty77o.leanline.BuildConfig
import uk.matty77o.leanline.engine.LemyPoints
import uk.matty77o.leanline.engine.Nutrients
import uk.matty77o.leanline.engine.Nutrition
import uk.matty77o.leanline.sync.HouseholdSync
import java.security.MessageDigest
import java.sql.Connection

/**
 * LemyPoints community recipes: a shared database everyone's Lemy reads, and people upload their own recipes to.
 *
 * What's shared is only what you choose to upload: the recipe's name, portions, ingredients (with their nutrition per
 * 100 g), method and a nickname. No diary, health data or account. Your phone gets a random ID (kept only on it) so you
 * can delete your own uploads and like or report a recipe once.
 *
 * Points and nutrition are always worked out again on the phone from the ingredients, never taken from the database,
 * and recipes whose ingredients have impossible nutrition are skipped.
 */
object LemyPointsCloud {
    data class Ingredient(val name: String, val grams: Double, val per100: Nutrients)
    data class Recipe(
        val uid: String, val name: String, val cuisine: String, val meal: String, val portions: Int, val minutes: Int,
        val steps: List<String>, val author: String, val likes: Int, val uses: Int, val created: Long, val mine: Boolean,
        val ingredients: List<Ingredient>,
        val stars: Double = 0.0, val ratings: Int = 0, val reports: Int = 0, val hidden: Boolean = false,
    ) {
        /** A restaurant or takeaway pick rather than a home recipe ("@Pret"). */
        val place: String? get() = cuisine.takeIf { it.startsWith("@") }?.drop(1)
        val total: Nutrients get() = Nutrients.sum(ingredients.map { it.per100.scale(it.grams / 100.0) })
        val perPortion: Nutrients get() = total.scale(1.0 / portions.coerceAtLeast(1))
        val points: Double get() = LemyPoints.of(perPortion)
        val qualifies: Boolean get() = LemyPoints.qualifies(perPortion) && (place == null || uk.matty77o.leanline.engine.LemyPointsPlaces.allowed(place!!))
    }

    enum class Sort(val label: String) { LOWEST("Fewest points"), RATED("Top rated"), NEWEST("Newest"), USED("Most cooked") }

    /** Whether this copy of Lemy can reach the community database (release builds that are genuine copies). */
    fun available(ctx: Context) = BuildConfig.LP_DB.isNotBlank() && uk.matty77o.leanline.plus.Integrity.genuine(ctx)

    // ---------------------------------------------------------------- connection
    private fun sha(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())

    /** Unseals the address (AES-GCM, bound to Lemy's signing certificate; see app/build.gradle.kts). */
    private fun config(): HouseholdSync.Config {
        val cert = BuildConfig.SIGNING_CERTS.split(',').first().trim().uppercase()
        val raw = Base64.decode(BuildConfig.LP_DB, Base64.NO_WRAP)
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        c.init(javax.crypto.Cipher.DECRYPT_MODE, javax.crypto.spec.SecretKeySpec(sha("LemyPoints-app:$cert"), "AES"),
            javax.crypto.spec.GCMParameterSpec(128, raw.copyOfRange(0, 12)))
        c.updateAAD("lemypoints".toByteArray())
        val uri = String(c.doFinal(raw.copyOfRange(12, raw.size)))
        val m = Regex("^mysql://([^:]+):([^@]+)@([^:/]+):(\\d+)/(.+)$").find(uri) ?: error("Bad address")
        val (user, pass, host, port, db) = m.destructured
        return HouseholdSync.Config(host, port.toInt(), db, user, pass, "")
    }

    private fun <T> withDb(block: (Connection) -> T): T {
        val (conn, _) = HouseholdSync.connect(config())
        return conn.use { ensureTables(it); block(it) }
    }

    @Volatile private var tablesOk = false
    private fun ensureTables(c: Connection) {
        if (tablesOk) return
        c.createStatement().use { s ->
            s.execute("""CREATE TABLE IF NOT EXISTS lp_recipes (
                uid CHAR(36) PRIMARY KEY, name VARCHAR(80) NOT NULL, cuisine VARCHAR(30) NOT NULL, meal VARCHAR(20) NOT NULL,
                portions INT NOT NULL, minutes INT NOT NULL, steps TEXT NOT NULL, author VARCHAR(30) NOT NULL, owner CHAR(64) NOT NULL,
                points DOUBLE NOT NULL, kcal DOUBLE NOT NULL, likes INT NOT NULL DEFAULT 0, uses INT NOT NULL DEFAULT 0,
                reports INT NOT NULL DEFAULT 0, hidden TINYINT NOT NULL DEFAULT 0, created BIGINT NOT NULL, app VARCHAR(20) NOT NULL,
                INDEX (hidden, points), INDEX (owner)) CHARACTER SET utf8mb4""")
            s.execute("""CREATE TABLE IF NOT EXISTS lp_ingredients (
                uid CHAR(36) NOT NULL, pos INT NOT NULL, name VARCHAR(120) NOT NULL, grams DOUBLE NOT NULL,
                kcal DOUBLE NOT NULL, protein DOUBLE NOT NULL, fat DOUBLE NOT NULL, satfat DOUBLE NOT NULL, carbs DOUBLE NOT NULL,
                sugars DOUBLE NOT NULL, fibre DOUBLE NOT NULL, salt DOUBLE NOT NULL, PRIMARY KEY (uid, pos)) CHARACTER SET utf8mb4""")
            s.execute("""CREATE TABLE IF NOT EXISTS lp_ratings (
                uid CHAR(36) NOT NULL, voter CHAR(64) NOT NULL, stars TINYINT NOT NULL, at BIGINT NOT NULL,
                PRIMARY KEY (uid, voter)) CHARACTER SET utf8mb4""")
            s.execute("""CREATE TABLE IF NOT EXISTS lp_votes (
                uid CHAR(36) NOT NULL, voter CHAR(64) NOT NULL, kind VARCHAR(10) NOT NULL, at BIGINT NOT NULL,
                PRIMARY KEY (uid, voter, kind)) CHARACTER SET utf8mb4""")
        }
        tablesOk = true
    }

    // ---------------------------------------------------------------- this phone's random ID
    private fun deviceId(ctx: Context): String {
        val f = java.io.File(ctx.noBackupFilesDir, "lemypoints_id")
        return runCatching { f.readText().trim() }.getOrNull()?.takeIf { it.length >= 32 }
            ?: java.util.UUID.randomUUID().toString().also { f.writeText(it) }
    }
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun owner(ctx: Context) = hex(sha("lp-owner:" + deviceId(ctx)))
    private fun voter(ctx: Context, uid: String) = hex(sha("lp-vote:" + deviceId(ctx) + ":" + uid))

    // ---------------------------------------------------------------- reading
    /** Up to [limit] recipes, filtered by [query] (name or author) and [meal]. Hidden and broken recipes are skipped. */
    fun list(ctx: Context, query: String = "", meal: String? = null, sort: Sort = Sort.LOWEST, limit: Int = 60, mineOnly: Boolean = false,
             admin: Boolean = false, places: Boolean? = null): List<Recipe> = withDb { c ->
        val me = owner(ctx)
        val where = mutableListOf(when { mineOnly -> "r.owner = ?"; admin -> "1 = 1"; else -> "r.hidden = 0" })
        if (query.isNotBlank()) where += "(r.name LIKE ? OR r.author LIKE ? OR r.cuisine LIKE ?)"
        if (meal != null) where += "r.meal = ?"
        if (places == true) where += "r.cuisine LIKE '@%'" else if (places == false) where += "r.cuisine NOT LIKE '@%'"
        val order = when (sort) { Sort.LOWEST -> "r.points ASC"; Sort.RATED -> "avg_stars DESC, n_ratings DESC, r.points ASC"
            Sort.NEWEST -> "r.created DESC"; Sort.USED -> "r.uses DESC, r.points ASC" }
        val sql = "SELECT r.uid, r.name, r.cuisine, r.meal, r.portions, r.minutes, r.steps, r.author, r.likes, r.uses, r.created, r.owner, " +
            "COALESCE(g.s, 0) AS avg_stars, COALESCE(g.n, 0) AS n_ratings, r.reports, r.hidden FROM lp_recipes r " +
            "LEFT JOIN (SELECT uid, AVG(stars) AS s, COUNT(*) AS n FROM lp_ratings GROUP BY uid) g ON g.uid = r.uid WHERE " +
            where.joinToString(" AND ") + " ORDER BY " + (if (admin) "r.reports DESC, " else "") + "$order LIMIT ?"
        val heads = c.prepareStatement(sql).use { st ->
            var i = 1
            if (mineOnly) st.setString(i++, me)
            if (query.isNotBlank()) { val q = "%" + query.trim().replace("%", "").replace("_", "").take(40) + "%"; st.setString(i++, q); st.setString(i++, q); st.setString(i++, q) }
            if (meal != null) st.setString(i++, meal)
            st.setInt(i, limit.coerceIn(1, 200))
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(head(rs, me)) } }
        }
        val full = withIngredients(c, heads).filter { valid(it) && (admin || mineOnly || it.qualifies) }
        if (mineOnly) { val p = ctx.getSharedPreferences("lemypoints", Context.MODE_PRIVATE)
            p.edit().putInt("best_ratings", maxOf(p.getInt("best_ratings", 0), full.maxOfOrNull { it.ratings } ?: 0)).apply() }
        // Points are recalculated here, so sort again by the real numbers.
        if (sort == Sort.LOWEST) full.sortedBy { it.points } else full
    }

    private fun head(rs: java.sql.ResultSet, me: String) = Recipe(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
        rs.getInt(5), rs.getInt(6), runCatching { JSONArray(rs.getString(7)).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList()),
        rs.getString(8), rs.getInt(9), rs.getInt(10), rs.getLong(11), rs.getString(12) == me, emptyList(),
        rs.getDouble(13), rs.getInt(14), rs.getInt(15), rs.getInt(16) != 0)

    private fun withIngredients(c: Connection, heads: List<Recipe>): List<Recipe> {
        if (heads.isEmpty()) return emptyList()
        val ings = HashMap<String, MutableList<Ingredient>>()
        heads.chunked(50).forEach { part ->
            c.prepareStatement("SELECT uid, name, grams, kcal, protein, fat, satfat, carbs, sugars, fibre, salt FROM lp_ingredients WHERE uid IN (" +
                part.joinToString(",") { "?" } + ") ORDER BY uid, pos").use { st ->
                part.forEachIndexed { i, r -> st.setString(i + 1, r.uid) }
                st.executeQuery().use { rs -> while (rs.next()) ings.getOrPut(rs.getString(1)) { mutableListOf() } += Ingredient(rs.getString(2), rs.getDouble(3),
                    Nutrients(rs.getDouble(4), rs.getDouble(5), rs.getDouble(6), rs.getDouble(7), rs.getDouble(8), rs.getDouble(9), rs.getDouble(10), rs.getDouble(11))) }
            }
        }
        return heads.map { it.copy(ingredients = ings[it.uid].orEmpty()) }
    }

    /** One recipe by its id (for shared links and QR codes), or null if it's gone or hidden. */
    fun get(ctx: Context, uid: String): Recipe? = withDb { c ->
        val me = owner(ctx)
        val h = c.prepareStatement("SELECT r.uid, r.name, r.cuisine, r.meal, r.portions, r.minutes, r.steps, r.author, r.likes, r.uses, r.created, r.owner, " +
            "COALESCE((SELECT AVG(stars) FROM lp_ratings WHERE uid = r.uid), 0), (SELECT COUNT(*) FROM lp_ratings WHERE uid = r.uid), r.reports, r.hidden " +
            "FROM lp_recipes r WHERE r.uid = ?").use { st -> st.setString(1, uid); st.executeQuery().use { rs -> if (rs.next()) head(rs, me) else null } }
            ?: return@withDb null
        withIngredients(c, listOf(h)).firstOrNull()?.takeIf { valid(it) && (!it.hidden || it.mine) }
    }

    /** A recipe is only shown if it has ingredients, sensible amounts and possible nutrition for each ingredient. */
    fun valid(r: Recipe): Boolean = r.ingredients.isNotEmpty() && r.portions in 1..50 && r.ingredients.all { i ->
        i.grams > 0 && i.grams <= 10_000 && Nutrition.impossibilities(i.per100, false).isEmpty() && i.per100.kcal <= 900
    }

    /** Word by word (so "fish itself" isn't read as a rude word across the gap). */
    fun textOk(s: String) = s.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 }.all { uk.matty77o.leanline.lemy.LemyNameFilter.ok(it) }

    // ---------------------------------------------------------------- writing
    class Refused(msg: String) : Exception(msg)

    /** Uploads a recipe (or replaces your own with the same uid). Returns its uid. */
    fun upload(ctx: Context, r: Recipe): String {
        val name = r.name.trim().take(80); val author = r.author.trim().take(30).ifBlank { "A Lemy friend" }
        if (!textOk(name)) throw Refused("That recipe name isn't allowed. Try another.")
        if (!textOk(author) || !uk.matty77o.leanline.lemy.LemyNameFilter.ok(author)) throw Refused("That nickname isn't allowed. Try another.")
        if (r.steps.any { !textOk(it) } || r.ingredients.any { !textOk(it.name) })
            throw Refused("Part of the method isn't allowed. Check the wording and try again.")
        if (!valid(r)) throw Refused("Some ingredients have missing or impossible nutrition. Check them in the recipe first.")
        r.place?.let { if (!uk.matty77o.leanline.engine.LemyPointsPlaces.allowed(it)) throw Refused("LemyPoints doesn't include $it. It's for places with healthy choices.") }
        if (!LemyPoints.qualifies(r.perPortion)) throw Refused("This comes to ${LemyPoints.label(r.points, r.perPortion.kcal)} a portion. " +
            "LemyPoints is only for meals of ${LemyPoints.MAX_PER_PORTION.toInt()} LP or under, so it can't be shared. It's still yours to cook and log as normal.")
        if (uploadsToday(ctx) >= 10) throw Refused("That's 10 uploads today. Try again tomorrow.")
        val me = owner(ctx)
        withDb { c ->
            c.autoCommit = false
            try {
                // Only replace a recipe that's yours.
                val existingOwner = c.prepareStatement("SELECT owner FROM lp_recipes WHERE uid = ?").use { st ->
                    st.setString(1, r.uid); st.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null } }
                if (existingOwner != null && existingOwner != me) throw Refused("That recipe belongs to someone else.")
                c.prepareStatement("REPLACE INTO lp_recipes (uid, name, cuisine, meal, portions, minutes, steps, author, owner, points, kcal, created, app) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)").use { st ->
                    st.setString(1, r.uid); st.setString(2, name); st.setString(3, r.cuisine.take(30)); st.setString(4, r.meal.take(20))
                    st.setInt(5, r.portions); st.setInt(6, r.minutes.coerceIn(0, 24 * 60)); st.setString(7, JSONArray(r.steps.map { it.take(500) }.take(30)).toString())
                    st.setString(8, author); st.setString(9, me); st.setDouble(10, r.points); st.setDouble(11, r.perPortion.kcal)
                    st.setLong(12, System.currentTimeMillis()); st.setString(13, BuildConfig.VERSION_NAME.take(20)); st.executeUpdate()
                }
                c.prepareStatement("DELETE FROM lp_ingredients WHERE uid = ?").use { it.setString(1, r.uid); it.executeUpdate() }
                c.prepareStatement("INSERT INTO lp_ingredients (uid, pos, name, grams, kcal, protein, fat, satfat, carbs, sugars, fibre, salt) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)").use { st ->
                    r.ingredients.take(40).forEachIndexed { i, g ->
                        st.setString(1, r.uid); st.setInt(2, i); st.setString(3, g.name.take(120)); st.setDouble(4, g.grams)
                        val n = g.per100
                        listOf(n.kcal, n.protein, n.fat, n.satFat, n.carbs, n.sugars, n.fibre, n.salt).forEachIndexed { j, v -> st.setDouble(5 + j, v) }
                        st.addBatch()
                    }
                    st.executeBatch()
                }
                c.commit()
            } catch (e: Exception) { runCatching { c.rollback() }; throw e } finally { runCatching { c.autoCommit = true } }
        }
        countUpload(ctx)
        val p = ctx.getSharedPreferences("lemypoints", Context.MODE_PRIVATE)
        val ids = p.getStringSet("shared_uids", emptySet()).orEmpty() + r.uid
        p.edit().putStringSet("shared_uids", ids).putInt("shared_count", ids.size).apply()
        return r.uid
    }

    /** Deletes one of your own uploads (and its likes and reports). */
    fun delete(ctx: Context, uid: String): Boolean = withDb { c ->
        val n = c.prepareStatement("DELETE FROM lp_recipes WHERE uid = ? AND owner = ?").use { st -> st.setString(1, uid); st.setString(2, owner(ctx)); st.executeUpdate() }
        if (n > 0) {
            c.prepareStatement("DELETE FROM lp_ingredients WHERE uid = ?").use { it.setString(1, uid); it.executeUpdate() }
            c.prepareStatement("DELETE FROM lp_votes WHERE uid = ?").use { it.setString(1, uid); it.executeUpdate() }
        }
        n > 0
    }

    /** Like, report or "cooked it", once per phone per recipe. 3 reports hide a recipe. Returns false if already done. */
    fun vote(ctx: Context, uid: String, kind: String): Boolean = withDb { c ->
        require(kind in setOf("like", "report", "use"))
        val added = c.prepareStatement("INSERT IGNORE INTO lp_votes (uid, voter, kind, at) VALUES (?,?,?,?)").use { st ->
            st.setString(1, uid); st.setString(2, voter(ctx, uid)); st.setString(3, kind); st.setLong(4, System.currentTimeMillis()); st.executeUpdate() } > 0
        if (added) {
            val col = when (kind) { "like" -> "likes"; "report" -> "reports"; else -> "uses" }
            c.prepareStatement("UPDATE lp_recipes SET $col = (SELECT COUNT(*) FROM lp_votes WHERE uid = ? AND kind = ?)" +
                (if (kind == "report") ", hidden = IF((SELECT COUNT(*) FROM lp_votes WHERE uid = ? AND kind = 'report') >= 3, 1, hidden)" else "") + " WHERE uid = ?").use { st ->
                var i = 1
                st.setString(i++, uid); st.setString(i++, kind)
                if (kind == "report") st.setString(i++, uid)
                st.setString(i, uid); st.executeUpdate()
            }
        }
        added
    }

    /** Rates a recipe 1 to 5 stars (once per phone; rating again changes it). Not your own. */
    fun rate(ctx: Context, uid: String, stars: Int) = withDb { c ->
        c.prepareStatement("REPLACE INTO lp_ratings (uid, voter, stars, at) VALUES (?,?,?,?)").use { st ->
            st.setString(1, uid); st.setString(2, voter(ctx, uid)); st.setInt(3, stars.coerceIn(1, 5)); st.setLong(4, System.currentTimeMillis()); st.executeUpdate() }
        ctx.getSharedPreferences("lemypoints", Context.MODE_PRIVATE).edit().putInt("stars_$uid", stars.coerceIn(1, 5)).apply()
    }
    fun myStars(ctx: Context, uid: String) = ctx.getSharedPreferences("lemypoints", Context.MODE_PRIVATE).getInt("stars_$uid", 0)

    // ---------------------------------------------------------------- moderator (Matt)
    /** SHA-256 of "lemypoints-mod:" + the moderator PIN. */
    private const val MOD_HASH = "e650b0d16df934a7b8dd700b8be990233c68074722764e1dba0190120b6578ba"
    @Volatile var moderator = false; private set
    fun unlock(pin: String): Boolean { moderator = hex(sha("lemypoints-mod:" + pin.trim())) == MOD_HASH; return moderator }
    fun lock() { moderator = false }

    fun setHidden(uid: String, hidden: Boolean) = withDb { c -> check(moderator)
        c.prepareStatement("UPDATE lp_recipes SET hidden = ?, reports = IF(? = 0, 0, reports) WHERE uid = ?").use { st ->
            st.setInt(1, if (hidden) 1 else 0); st.setInt(2, if (hidden) 1 else 0); st.setString(3, uid); st.executeUpdate() }
        if (!hidden) c.prepareStatement("DELETE FROM lp_votes WHERE uid = ? AND kind = 'report'").use { it.setString(1, uid); it.executeUpdate() }
    }
    fun modDelete(uid: String) = withDb { c -> check(moderator)
        listOf("lp_recipes", "lp_ingredients", "lp_votes", "lp_ratings").forEach { t -> c.prepareStatement("DELETE FROM $t WHERE uid = ?").use { it.setString(1, uid); it.executeUpdate() } }
    }
    fun modEdit(uid: String, name: String, steps: List<String>) = withDb { c -> check(moderator)
        c.prepareStatement("UPDATE lp_recipes SET name = ?, steps = ? WHERE uid = ?").use { st ->
            st.setString(1, name.trim().take(80)); st.setString(2, JSONArray(steps.map { it.take(500) }.take(30)).toString()); st.setString(3, uid); st.executeUpdate() }
    }

    // ---------------------------------------------------------------- links and QR codes
    const val LINK = "https://matty77o.github.io/lemy/r/#"
    fun link(uid: String) = LINK + uid
    /** The recipe id in a LemyPoints link (web link or lemy://recipe/…), or null. */
    fun uidFrom(text: String?): String? {
        val t = text?.trim() ?: return null
        return Regex("(?:matty77o\\.github\\.io/lemy/r/?#|lemy://recipe/)([0-9a-fA-F-]{36})").find(t)?.groupValues?.get(1)
    }

    fun likedHere(ctx: Context, uid: String) = ctx.getSharedPreferences("lemypoints", Context.MODE_PRIVATE).getBoolean("liked_$uid", false)
    fun markLiked(ctx: Context, uid: String) = ctx.getSharedPreferences("lemypoints", Context.MODE_PRIVATE).edit().putBoolean("liked_$uid", true).apply()
    fun nickname(ctx: Context) = ctx.getSharedPreferences("lemypoints", Context.MODE_PRIVATE).getString("nick", "") ?: ""
    fun setNickname(ctx: Context, n: String) = ctx.getSharedPreferences("lemypoints", Context.MODE_PRIVATE).edit().putString("nick", n.trim().take(30)).apply()

    private fun uploadsToday(ctx: Context): Int {
        val p = ctx.getSharedPreferences("lemypoints", Context.MODE_PRIVATE)
        return if (p.getLong("up_day", -1) == java.time.LocalDate.now().toEpochDay()) p.getInt("up_n", 0) else 0
    }
    private fun countUpload(ctx: Context) {
        val p = ctx.getSharedPreferences("lemypoints", Context.MODE_PRIVATE); val d = java.time.LocalDate.now().toEpochDay()
        p.edit().putLong("up_day", d).putInt("up_n", uploadsToday(ctx) + 1).apply()
    }

    /** A short, safe message for a failure (no addresses or logins). */
    fun friendly(e: Throwable): String = when (e) {
        is Refused -> e.message ?: "That couldn't be shared."
        is java.sql.SQLException, is java.net.SocketException, is java.net.UnknownHostException, is java.io.IOException ->
            "Couldn't reach LemyPoints recipes. Check your connection and try again."
        else -> "Something went wrong with LemyPoints recipes. Try again later."
    }
}
