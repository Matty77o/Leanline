package uk.matty77o.leanline.lock

import android.content.Context
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import uk.matty77o.leanline.data.SeizureSafetyPrefs
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.random.Random

/**
 * Settings and state for Lemy's exercise lock. The emergency code is never stored or shipped in plain text:
 * the person types it once in the app and only a salted PBKDF2 hash is kept on this phone.
 */
object LockPrefs {
    private const val PREFS = "lemy_lock"
    const val START_HOUR = 9
    const val END_HOUR = 21
    private const val MIN_GAP_MS = 2 * 60 * 60 * 1000L

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(ctx: Context) = p(ctx).getBoolean("enabled", false) && hasCode(ctx) && !uk.matty77o.leanline.engine.Safeguards.on(ctx)
    fun setEnabled(ctx: Context, on0: Boolean) {
        val on = on0 && !uk.matty77o.leanline.engine.Safeguards.on(ctx)   // locked for under-18s and eating-disorder history
        p(ctx).edit().putBoolean("enabled", on).apply()
        if (on) scheduleNext(ctx, System.currentTimeMillis()) else unlock(ctx)
    }
    fun perDay(ctx: Context) = p(ctx).getInt("per_day", 2).coerceIn(1, 4)
    fun setPerDay(ctx: Context, n: Int) { p(ctx).edit().putInt("per_day", n.coerceIn(1, 4)).apply(); scheduleNext(ctx, System.currentTimeMillis()) }

    fun locked(ctx: Context) = p(ctx).getBoolean("locked", false)
    fun nextAt(ctx: Context) = p(ctx).getLong("next_at", 0L)
    /** The mixed workout for the current lock. Falls back to a fresh one if the saved one can't be read. */
    fun circuit(ctx: Context): List<Circuit.Step> = Circuit.decode(p(ctx).getString("circuit", null)).ifEmpty {
        Circuit.forLock(Random.Default, uk.matty77o.leanline.lemy.LemyPrefs.weightKg(ctx), CSection.on(ctx))
    }

    /** While a 999 call or an incoming call is going on, the lock steps aside. */
    fun emergencyUntil(ctx: Context) = p(ctx).getLong("emergency_until", 0L)
    fun allowEmergency(ctx: Context, minutes: Int = 20) {
        val until = System.currentTimeMillis() + minutes * 60_000L
        p(ctx).edit().putLong("emergency_until", until).apply()
        runCatching { uk.matty77o.leanline.motivate.LiveChips.emergency(ctx, until) }
    }

    fun lockNow(ctx: Context, rnd: Random = Random.Default) {
        if (uk.matty77o.leanline.data.ExerciseGate.blocked(ctx)) return
        val kg = uk.matty77o.leanline.lemy.LemyPrefs.weightKg(ctx)
        p(ctx).edit().putBoolean("locked", true).putString("circuit", Circuit.encode(Circuit.forLock(rnd, kg, CSection.on(ctx), uk.matty77o.leanline.data.MoveTailorData.planBlocking(ctx))))
            .putLong("locked_at", System.currentTimeMillis()).apply()
    }

    fun unlock(ctx: Context) {
        p(ctx).edit().putBoolean("locked", false).putLong("last_at", System.currentTimeMillis()).apply()
        if (p(ctx).getBoolean("enabled", false)) scheduleNext(ctx, System.currentTimeMillis())
    }

    fun lastAt(ctx: Context) = p(ctx).getLong("last_at", 0L)
    fun dueNow(ctx: Context, nowMs: Long) = p(ctx).edit().putLong("next_at", nowMs).apply()

    fun postpone(ctx: Context, minutes: Int) =
        p(ctx).edit().putLong("next_at", System.currentTimeMillis() + minutes * 60_000L).apply()

    fun scheduleNext(ctx: Context, nowMs: Long, rnd: Random = Random.Default) {
        val safetyEnd = SeizureSafetyPrefs.pauseEndMs(ctx)
        val next = if (nowMs < safetyEnd) safetyEnd else nextLockTime(nowMs, perDay(ctx), ZoneId.systemDefault(), rnd)
        p(ctx).edit().putLong("next_at", next).apply()
    }

    /**
     * A random time for the next lock: at least 2 hours away, inside 09:00–21:00, spaced so that on average
     * there are about [perDay] locks across the 12-hour window.
     */
    fun nextLockTime(nowMs: Long, perDay: Int, zone: ZoneId, rnd: Random): Long {
        val window = (END_HOUR - START_HOUR) * 3600_000L
        val spacing = window / perDay
        var t = nowMs + MIN_GAP_MS + (rnd.nextDouble() * (spacing - MIN_GAP_MS).coerceAtLeast(30 * 60_000L)).toLong()
        val z = Instant.ofEpochMilli(t).atZone(zone)
        val start = z.toLocalDate().atTime(START_HOUR, 0).atZone(zone)
        val end = z.toLocalDate().atTime(END_HOUR, 0).atZone(zone)
        t = when {
            z.isBefore(start) -> start.toInstant().toEpochMilli() + (rnd.nextDouble() * spacing / 2).toLong()
            !z.isBefore(end) -> start.plusDays(1).toInstant().toEpochMilli() + (rnd.nextDouble() * spacing / 2).toLong()
            else -> t
        }
        return t
    }

    fun inWindow(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val h = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMs), zone).hour
        return h in START_HOUR until END_HOUR
    }

    // ---- emergency code ----
    fun hasCode(ctx: Context) = p(ctx).contains("code_hash")

    fun setCode(ctx: Context, code: String) {
        require(code.length >= 6 && code.all { it.isDigit() }) { "Use at least 6 digits" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        p(ctx).edit().putString("code_salt", b64(salt)).putString("code_hash", b64(hash(code, salt))).apply()
    }

    fun checkCode(ctx: Context, code: String): Boolean {
        val salt = p(ctx).getString("code_salt", null)?.let(::unb64) ?: return false
        val stored = p(ctx).getString("code_hash", null)?.let(::unb64) ?: return false
        return java.security.MessageDigest.isEqual(stored, hash(code.trim(), salt))
    }

    internal fun hash(code: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(code.toCharArray(), salt, 200_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }

    private fun b64(b: ByteArray) = java.util.Base64.getEncoder().encodeToString(b)
    private fun unb64(s: String) = java.util.Base64.getDecoder().decode(s)
}
