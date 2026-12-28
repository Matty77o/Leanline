package uk.matty77o.leanline.sync

import android.content.Context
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
import uk.matty77o.leanline.engine.SyncMerge
import java.util.concurrent.TimeUnit

/**
 * Friend groups: like household sync, but only for the challenges. Phones with the same friend code share their
 * daily steps, calories burnt from activity, workout minutes, distance and workouts, with a first name. Nothing else:
 * no lists, recipes, food, weight or health.
 *
 * - Uses a MySQL database, like household sync. With household sync set up, the same database can be used.
 * - Everything sent is encrypted with a key made from the friend code (separate from any household code).
 * - Without a friend group, challenges use the household; with both, your numbers go to both and you can switch
 *   between them on the challenges page.
 */
object FriendSync {
    private const val P = "friend_sync"
    private const val KIND = "steps"

    fun config(ctx: Context): HouseholdSync.Config? = runCatching {
        val s = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getString("cfg", null) ?: return null
        val j = JSONObject(HouseholdSync.open(s))
        HouseholdSync.Config(j.getString("host"), j.getInt("port"), j.getString("db"), j.getString("user"), j.getString("password"), j.getString("code"))
    }.getOrNull()

    private fun json(c: HouseholdSync.Config) = JSONObject().put("host", c.host.trim()).put("port", c.port).put("db", c.db.trim())
        .put("user", c.user.trim()).put("password", c.password).put("code", c.code.trim())

    fun save(ctx: Context, c: HouseholdSync.Config) {
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putString("cfg", HouseholdSync.seal(json(c).toString())).apply()
        schedule(ctx)
    }

    /** Leave the group: your numbers are taken off at the next sync, then friend sync stops. */
    suspend fun leave(ctx: Context) {
        ChallengeStore.saveOthers(ctx, emptyMap(), ChallengeStore.FRIENDS)
        runCatching { run(ctx, leaving = true) }
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().clear().apply()
        WorkManager.getInstance(ctx).cancelUniqueWork("friend_sync"); WorkManager.getInstance(ctx).cancelUniqueWork("friend_sync_soon")
    }

    fun status(ctx: Context): String? = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getString("status", null)

    // ---------- invites ----------
    private const val PREFIX = "LEMYFRIENDS:"

    /**
     * Text to send a friend. It holds the database login and the friend code, so anyone with it can join the group:
     * only send it to people you'd race. The login is the one you set up for the group.
     */
    fun invite(c: HouseholdSync.Config): String =
        "Join my Lemy friends group! Open Lemy → Me → Challenges → Join with an invite, and paste this whole message.\n\n" +
            PREFIX + Base64.encodeToString(json(c).toString().toByteArray(), Base64.NO_WRAP)

    /** Reads an invite pasted from a message. Null if it isn't one. */
    fun parseInvite(text: String): HouseholdSync.Config? = runCatching {
        val b64 = text.substringAfter(PREFIX, "").trim().takeWhile { !it.isWhitespace() }
        if (b64.isEmpty()) return null
        val j = JSONObject(String(Base64.decode(b64, Base64.NO_WRAP)))
        HouseholdSync.Config(j.getString("host"), j.getInt("port"), j.getString("db"), j.getString("user"), j.getString("password"), j.getString("code"))
    }.getOrNull()

    // ---------- syncing ----------
    private fun groupId(code: String) = SyncMerge.hash("friends:" + code.uppercase().filter { it.isLetterOrDigit() }) +
        SyncMerge.hash("fid2:" + code.uppercase().filter { it.isLetterOrDigit() })

    suspend fun syncNow(ctx: Context): String = withContext(Dispatchers.IO) {
        if (config(ctx) == null) return@withContext "Friend group isn't set up."
        val msg = runCatching { run(ctx) }.getOrElse { "Couldn't sync: ${it.message ?: it.javaClass.simpleName}" }
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putString("status", msg).apply(); msg
    }

    private suspend fun run(ctx: Context, leaving: Boolean = false): String {
        val c = config(ctx) ?: return "Friend group isn't set up."
        val joined = ChallengeStore.joined(ctx) && !leaving
        val hh = groupId(c.code)
        // Friend codes get their own encryption key, kept apart from household codes.
        val k = HouseholdSync.codeKey("friends-" + c.code)
        val now = System.currentTimeMillis()
        val (conn0, _) = HouseholdSync.connect(c)
        conn0.use { conn ->
            conn.createStatement().use { it.execute("CREATE TABLE IF NOT EXISTS ${HouseholdSync.TABLE} (hh CHAR(48) NOT NULL, kind VARCHAR(24) NOT NULL, updated BIGINT NOT NULL, data MEDIUMBLOB NOT NULL, PRIMARY KEY (hh, kind))") }
            val current = if (joined) HouseholdSync.challengeBodies(ctx) else emptyMap()
            val mine = SyncMerge.local(current, HouseholdSync.seen(ctx, KIND, P), now)
            val remote = conn.prepareStatement("SELECT data FROM ${HouseholdSync.TABLE} WHERE hh = ? AND kind = ?").use { st ->
                st.setString(1, hh); st.setString(2, KIND)
                st.executeQuery().use { rs -> if (rs.next()) runCatching { SyncMerge.decode(HouseholdSync.unpack(rs.getBytes(1), k)) }.getOrDefault(emptyList()) else emptyList() }
            }
            val merged = SyncMerge.prune(SyncMerge.merge(mine, remote), now)
            conn.prepareStatement("INSERT INTO ${HouseholdSync.TABLE} (hh, kind, updated, data) VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE updated = VALUES(updated), data = VALUES(data)").use { st ->
                st.setString(1, hh); st.setString(2, KIND); st.setLong(3, now); st.setBytes(4, HouseholdSync.pack(SyncMerge.encode(merged), k)); st.executeUpdate()
            }
            val me = ChallengeStore.myId(ctx)
            HouseholdSync.setSeen(ctx, KIND, merged.filter { it.uid.startsWith("$me:") }, P)
            val cut = uk.matty77o.leanline.data.Dates.today() - 13
            val others = merged.filter { !it.deleted && !it.uid.startsWith("$me:") && (it.uid.substringAfter(':').toLongOrNull() ?: 0) >= cut }
            ChallengeStore.saveOthers(ctx, if (joined) others.associate { it.uid to it.body } else emptyMap(), ChallengeStore.FRIENDS)
            val people = others.map { it.uid.substringBefore(':') }.toSet().size
            val t = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
            return "Synced at $t: $people friend${if (people == 1) "" else "s"} in the group"
        }
    }

    private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    fun schedule(ctx: Context) {
        if (config(ctx) == null) return
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("friend_sync", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<FriendSyncWorker>(1, TimeUnit.HOURS).setConstraints(net).build())
        soon(ctx)
    }
    fun soon(ctx: Context) {
        if (ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getString("cfg", null) == null) return
        WorkManager.getInstance(ctx).enqueueUniqueWork("friend_sync_soon", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<FriendSyncWorker>().setInitialDelay(20, TimeUnit.SECONDS).setConstraints(net).build())
    }
}

class FriendSyncWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result { FriendSync.syncNow(applicationContext); return Result.success() }
}
