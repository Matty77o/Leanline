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
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Friend groups: households racing each other, without anyone sharing a database login.
 *
 * Household sync (your own database) is still where your household's challenges live; a friend group is optional and
 * extra. Two databases can't talk to each other directly, so the group goes through the Lemy Worker of whoever started
 * it (the same Cloudflare Worker used for AI photos, with a KV binding called FRIENDS). Only that person's Worker
 * password can create a group; friends just get the Worker's address and the group code in the invite.
 *
 * Each phone posts only its own challenge numbers (steps, calories burnt from activity, workout minutes, distance,
 * workouts and first name), encrypted on the phone with the group code, so the Worker can't read them either.
 * Never lists, recipes, food, weight or health.
 */
object FriendSync {
    private const val P = "friend_sync"
    data class Config(val url: String, val code: String)

    fun config(ctx: Context): Config? = runCatching {
        val s = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getString("cfg2", null) ?: return null
        val j = JSONObject(HouseholdSync.open(s))
        Config(j.getString("url"), j.getString("code"))
    }.getOrNull()

    private fun json(c: Config) = JSONObject().put("url", c.url.trim().trimEnd('/')).put("code", c.code.trim())

    fun save(ctx: Context, c: Config) {
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putString("cfg2", HouseholdSync.seal(json(c).toString())).remove("cfg").apply()
        schedule(ctx)
    }

    fun groupId(code: String): String = MessageDigest.getInstance("SHA-256")
        .digest(("lemy-friends:" + code.uppercase().filter { it.isLetterOrDigit() }).toByteArray()).joinToString("") { "%02x".format(it) }

    /** Starts a group on your own Worker (set up in Me → AI photos and ideas). */
    suspend fun start(ctx: Context): Config {
        val url = uk.matty77o.leanline.net.FoodPhoto.url(ctx)
        val code = HouseholdSync.newCode()
        uk.matty77o.leanline.net.FoodPhoto.createFriendGroup(ctx, groupId(code))
        return Config(url, code).also { save(ctx, it) }
    }

    /** Leave: your numbers come off the Worker straight away, and friend sync stops. */
    suspend fun leave(ctx: Context) = withContext(Dispatchers.IO) {
        config(ctx)?.let { c -> runCatching { post(c, "/friends/leave", JSONObject().put("group", groupId(c.code)).put("member", ChallengeStore.myId(ctx))) } }
        ChallengeStore.saveOthers(ctx, emptyMap(), ChallengeStore.FRIENDS)
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().clear().apply()
        WorkManager.getInstance(ctx).cancelUniqueWork("friend_sync"); WorkManager.getInstance(ctx).cancelUniqueWork("friend_sync_soon")
    }

    fun status(ctx: Context): String? = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getString("status", null)

    // ---------- invites: the Worker's address and the group code, nothing else ----------
    private const val PREFIX = "LEMYFRIENDS2:"

    fun invite(c: Config): String =
        "Join my Lemy friends group! Open Lemy → Me → Challenges → Join with an invite, and paste this whole message.\n\n" +
            PREFIX + Base64.encodeToString(json(c).toString().toByteArray(), Base64.NO_WRAP)

    fun parseInvite(text: String): Config? = runCatching {
        val b64 = text.substringAfter(PREFIX, "").trim().takeWhile { !it.isWhitespace() }
        if (b64.isEmpty()) return null
        val j = JSONObject(String(Base64.decode(b64, Base64.NO_WRAP)))
        Config(j.getString("url"), j.getString("code")).takeIf { it.url.startsWith("https://") && it.code.isNotBlank() }
    }.getOrNull()

    // ---------- talking to the Worker (no password needed for these) ----------
    private fun post(c: Config, path: String, body: JSONObject): JSONObject {
        val conn = URL(c.url.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000; conn.readTimeout = 30_000
            conn.requestMethod = "POST"; conn.doOutput = true
            conn.setRequestProperty("content-type", "application/json")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val j = runCatching { JSONObject(text) }.getOrElse { JSONObject().put("ok", false).put("error", "Unexpected reply (HTTP $code)") }
            if (code !in 200..299 || !j.optBoolean("ok")) throw IllegalStateException(j.optString("error", "HTTP $code"))
            return j
        } finally { conn.disconnect() }
    }

    suspend fun syncNow(ctx: Context): String = withContext(Dispatchers.IO) {
        val c = config(ctx) ?: return@withContext "Friend group isn't set up."
        val msg = runCatching { run(ctx, c) }.getOrElse { "Couldn't sync with friends: ${it.message ?: it.javaClass.simpleName}" }
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putString("status", msg).apply(); msg
    }

    private suspend fun run(ctx: Context, c: Config): String {
        val group = groupId(c.code)
        val k = HouseholdSync.codeKey("friends-" + c.code)
        val me = ChallengeStore.myId(ctx)
        if (ChallengeStore.joined(ctx)) {
            val mine = JSONObject(HouseholdSync.challengeBodies(ctx) as Map<*, *>).toString()
            post(c, "/friends/put", JSONObject().put("group", group).put("member", me)
                .put("data", Base64.encodeToString(HouseholdSync.pack(mine, k), Base64.NO_WRAP)))
        } else runCatching { post(c, "/friends/leave", JSONObject().put("group", group).put("member", me)) }
        val got = post(c, "/friends/get", JSONObject().put("group", group)).optJSONArray("data")
        val cut = uk.matty77o.leanline.data.Dates.today() - 13
        val others = HashMap<String, String>()
        for (i in 0 until (got?.length() ?: 0)) {
            // Anything that doesn't open with the group code is ignored.
            val j = runCatching { JSONObject(HouseholdSync.unpack(Base64.decode(got!!.getString(i), Base64.NO_WRAP), k)) }.getOrNull() ?: continue
            j.keys().forEach { uid ->
                if (!uid.startsWith("$me:") && (uid.substringAfter(':').toLongOrNull() ?: 0) >= cut) others[uid] = j.getString(uid)
            }
        }
        ChallengeStore.saveOthers(ctx, if (ChallengeStore.joined(ctx)) others else emptyMap(), ChallengeStore.FRIENDS)
        val people = others.keys.map { it.substringBefore(':') }.toSet().size
        val t = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        return "Synced with friends at $t: $people friend${if (people == 1) "" else "s"} in the group"
    }

    private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    fun schedule(ctx: Context) {
        if (config(ctx) == null) return
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("friend_sync", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<FriendSyncWorker>(1, TimeUnit.HOURS).setConstraints(net).build())
        soon(ctx)
    }
    fun soon(ctx: Context) {
        if (config(ctx) == null) return
        WorkManager.getInstance(ctx).enqueueUniqueWork("friend_sync_soon", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<FriendSyncWorker>().setInitialDelay(20, TimeUnit.SECONDS).setConstraints(net).build())
    }
}

class FriendSyncWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result { FriendSync.syncNow(applicationContext); return Result.success() }
}
