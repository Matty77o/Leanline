package uk.matty77o.leanline.net

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import uk.matty77o.leanline.data.GlucoseEntity
import uk.matty77o.leanline.data.LeanDao
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores secrets encrypted with an Android Keystore AES-GCM key that never leaves the phone's secure hardware. */
object SecureStore {
    private const val ALIAS = "leanline_secrets"
    private const val PREFS = "secure"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }

    fun put(ctx: Context, name: String, value: String?) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (value.isNullOrEmpty()) { p.remove(name).apply(); return }
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        val out = Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(c.doFinal(value.toByteArray()), Base64.NO_WRAP)
        p.putString(name, out).apply()
    }

    fun get(ctx: Context, name: String): String? = runCatching {
        val s = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(name, null) ?: return null
        val (iv, data) = s.split(":")
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        String(c.doFinal(Base64.decode(data, Base64.NO_WRAP)))
    }.getOrNull()
}

data class NsConfig(val url: String, val credential: String, val isApiSecret: Boolean)

/**
 * Optional, read-only Nightscout connection. Glucose is shown next to meals and activity for context.
 * Leanline never gives insulin dosing or treatment advice.
 */
object Nightscout {
    private const val PREFS = "nightscout"
    const val MGDL_PER_MMOL = 18.0182

    fun config(ctx: Context): NsConfig? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val url = p.getString("url", null) ?: return null
        return NsConfig(url, SecureStore.get(ctx, "ns_credential") ?: "", p.getBoolean("isSecret", false))
    }

    fun save(ctx: Context, url: String, credential: String, isApiSecret: Boolean) {
        val clean = url.trim().trimEnd('/').let { if (it.startsWith("http")) it else "https://$it" }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("url", clean).putBoolean("isSecret", isApiSecret).apply()
        SecureStore.put(ctx, "ns_credential", credential.trim())
    }

    fun disconnect(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        SecureStore.put(ctx, "ns_credential", null)
    }

    fun lastSync(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("last", 0)
    fun lastError(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("error", null)

    private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Pure parser (unit-tested): Nightscout SGV entries → mmol/L readings. */
    fun parse(json: String): List<GlucoseEntity> {
        val a = JSONArray(json)
        return (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            val sgv = o.optDouble("sgv"); val date = o.optLong("date", 0)
            if (sgv.isNaN() || sgv < 20 || sgv > 600 || date <= 0) null
            else GlucoseEntity(epochMs = date, mmol = sgv / MGDL_PER_MMOL, direction = o.optString("direction").takeIf { it.isNotBlank() },
                externalId = "ns:" + o.optString("_id", date.toString()))
        }
    }

    private fun fetch(cfg: NsConfig, since: Long, count: Int): String {
        val q = StringBuilder("${cfg.url}/api/v1/entries/sgv.json?count=$count")
        if (since > 0) q.append("&").append(URLEncoder.encode("find[date][\$gt]", "UTF-8")).append("=").append(since)
        if (!cfg.isApiSecret && cfg.credential.isNotBlank()) q.append("&token=").append(URLEncoder.encode(cfg.credential, "UTF-8"))
        val c = URL(q.toString()).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 20000
        c.setRequestProperty("Accept", "application/json")
        if (cfg.isApiSecret && cfg.credential.isNotBlank()) c.setRequestProperty("api-secret", sha1(cfg.credential))
        try {
            when (val code = c.responseCode) {
                200 -> return c.inputStream.bufferedReader().use { it.readText() }
                401, 403 -> throw IllegalStateException("Nightscout refused access (HTTP $code). Check the token has the \"readable\" role.")
                404 -> throw IllegalStateException("Nightscout API not found at that address (HTTP 404). Check the URL.")
                else -> throw IllegalStateException("Nightscout returned HTTP $code")
            }
        } finally { c.disconnect() }
    }

    /**
     * Insulin entries (treatments with an "insulin" amount) between two times, read only to show alongside a reported
     * seizure. Never used for dosing advice.
     */
    suspend fun insulinBetween(cfg: NsConfig, fromMs: Long, toMs: Long): List<uk.matty77o.leanline.engine.SeizureGlucose.Insulin> = withContext(Dispatchers.IO) {
        val iso = { ms: Long -> java.time.Instant.ofEpochMilli(ms).toString() }
        val q = StringBuilder("${cfg.url}/api/v1/treatments.json?count=200")
            .append("&").append(URLEncoder.encode("find[created_at][\$gte]", "UTF-8")).append("=").append(URLEncoder.encode(iso(fromMs), "UTF-8"))
            .append("&").append(URLEncoder.encode("find[created_at][\$lte]", "UTF-8")).append("=").append(URLEncoder.encode(iso(toMs), "UTF-8"))
        if (!cfg.isApiSecret && cfg.credential.isNotBlank()) q.append("&token=").append(URLEncoder.encode(cfg.credential, "UTF-8"))
        val c = URL(q.toString()).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 20000
        c.setRequestProperty("Accept", "application/json")
        if (cfg.isApiSecret && cfg.credential.isNotBlank()) c.setRequestProperty("api-secret", sha1(cfg.credential))
        try {
            if (c.responseCode != 200) return@withContext emptyList()
            parseInsulin(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
    }

    fun parseInsulin(json: String): List<uk.matty77o.leanline.engine.SeizureGlucose.Insulin> = runCatching {
        val a = org.json.JSONArray(json)
        (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            val units = o.optDouble("insulin", Double.NaN).takeIf { !it.isNaN() && it > 0 } ?: return@mapNotNull null
            val ms = o.optLong("mills", 0L).takeIf { it > 0 } ?: runCatching { java.time.Instant.parse(o.getString("created_at")).toEpochMilli() }.getOrNull()
                ?: return@mapNotNull null
            uk.matty77o.leanline.engine.SeizureGlucose.Insulin(ms, units)
        }
    }.getOrDefault(emptyList())

    /** Fetches the latest reading only. Used by "Test connection". */
    suspend fun test(cfg: NsConfig): GlucoseEntity? = withContext(Dispatchers.IO) { parse(fetch(cfg, 0, 1)).firstOrNull() }

    suspend fun sync(ctx: Context, dao: LeanDao): String = withContext(Dispatchers.IO) {
        val cfg = config(ctx) ?: return@withContext "Nightscout not set up"
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        try {
            val since = dao.latestGlucoseMs() ?: (System.currentTimeMillis() - 3 * 86_400_000L)
            val list = parse(fetch(cfg, since, 1000))
            dao.insertGlucose(list)
            dao.pruneGlucose(System.currentTimeMillis() - 90 * 86_400_000L)
            p.edit().putLong("last", System.currentTimeMillis()).remove("error").apply()
            "Nightscout: ${list.size} new readings"
        } catch (e: Exception) {
            p.edit().putString("error", e.message).apply()
            "Nightscout: ${e.message}"
        }
    }
}
