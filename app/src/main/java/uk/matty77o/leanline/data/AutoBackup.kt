package uk.matty77o.leanline.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Daily, encrypted, on-device backups. Nothing is uploaded or shared. */
object AutoBackup {
    private const val PREFS = "automatic_backups"
    private const val ENABLED = "enabled"
    private const val LAST = "last_backup_ms"
    private const val KEY_ALIAS = "leanline_auto_backup_v1"
    private const val PERIODIC = "leanline_daily_backup"
    private const val ONCE = "leanline_first_backup"

    fun enabled(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ENABLED, true)
    fun lastBackupMs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(LAST, 0L)

    fun configure(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, enabled).apply()
        val wm = WorkManager.getInstance(ctx)
        if (!enabled) {
            wm.cancelUniqueWork(PERIODIC)
            wm.cancelUniqueWork(ONCE)
            return
        }
        val periodic = PeriodicWorkRequestBuilder<AutoBackupWorker>(24, TimeUnit.HOURS).build()
        wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, periodic)
        val first = OneTimeWorkRequestBuilder<AutoBackupWorker>().setInitialDelay(1, TimeUnit.MINUTES).build()
        wm.enqueueUniqueWork(ONCE, ExistingWorkPolicy.KEEP, first)
    }

    internal fun folder(ctx: Context) = File(ctx.filesDir, "automatic-backups").apply { mkdirs() }

    internal fun encrypt(ctx: Context, plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        return byteArrayOf(iv.size.toByte()) + iv + cipher.doFinal(plain)
    }

    internal fun decrypt(ctx: Context, bytes: ByteArray): ByteArray {
        require(bytes.isNotEmpty()) { "Backup file is empty" }
        val size = bytes[0].toInt() and 0xff
        require(size in 12..16 && bytes.size > size + 1) { "Backup file is damaged" }
        val iv = bytes.copyOfRange(1, size + 1)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return cipher.doFinal(bytes.copyOfRange(size + 1, bytes.size))
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    suspend fun latestJson(ctx: Context): String? = withContext(Dispatchers.IO) {
        val file = folder(ctx).listFiles()?.filter { it.extension == "llbak" }?.maxByOrNull { it.lastModified() } ?: return@withContext null
        decrypt(ctx, file.readBytes()).toString(Charsets.UTF_8)
    }
}

class AutoBackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!AutoBackup.enabled(applicationContext)) return@withContext Result.success()
        try {
            val json = Backup.export(LeanDb.get(applicationContext))
            val dir = AutoBackup.folder(applicationContext)
            val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.UK).format(java.util.Date())
            val temp = File(dir, "leanline-$stamp.tmp")
            temp.writeBytes(AutoBackup.encrypt(applicationContext, json.toByteArray(Charsets.UTF_8)))
            val target = File(dir, "leanline-$stamp.llbak")
            if (!temp.renameTo(target)) { temp.copyTo(target, overwrite = true); temp.delete() }
            dir.listFiles()?.filter { it.extension == "llbak" }?.sortedByDescending { it.lastModified() }?.drop(14)?.forEach { it.delete() }
            applicationContext.getSharedPreferences("automatic_backups", Context.MODE_PRIVATE).edit()
                .putLong("last_backup_ms", System.currentTimeMillis()).apply()
            Result.success()
        } catch (_: Exception) { Result.retry() }
    }
}
