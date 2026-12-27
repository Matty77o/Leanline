package uk.matty77o.leanline.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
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
    private const val DESTINATION = "destination_tree_uri"
    private const val LAST_EXTERNAL = "last_external_backup_ms"
    private const val EXTERNAL_ERROR = "last_external_backup_error"
    private const val PORTABLE_PASSPHRASE = "portable_backup_passphrase_enc"
    private const val KEY_ALIAS = "leanline_auto_backup_v1"
    private const val PERIODIC = "leanline_daily_backup"
    private const val ONCE = "leanline_first_backup"
    private const val ON_DEMAND = "leanline_backup_now"

    fun enabled(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ENABLED, true)
    fun lastBackupMs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(LAST, 0L)
    fun hasDestination(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(DESTINATION)
    fun lastExternalBackupMs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(LAST_EXTERNAL, 0L)
    fun externalError(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(EXTERNAL_ERROR, null)
    fun hasPortablePassphrase(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(PORTABLE_PASSPHRASE)

    /** Store the passphrase encrypted by this installation's Android Keystore key. */
    fun setPortablePassphrase(ctx: Context, passphrase: String) {
        require(passphrase.length >= 12) { "Use at least 12 characters" }
        val wrapped = encrypt(ctx, passphrase.toByteArray(Charsets.UTF_8))
        val encoded = java.util.Base64.getEncoder().encodeToString(wrapped)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(PORTABLE_PASSPHRASE, encoded).apply()
    }

    fun clearPortablePassphrase(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(PORTABLE_PASSPHRASE).apply()
    }

    internal fun portablePassphrase(ctx: Context): String? {
        val encoded = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(PORTABLE_PASSPHRASE, null) ?: return null
        val wrapped = java.util.Base64.getDecoder().decode(encoded)
        return decrypt(ctx, wrapped).toString(Charsets.UTF_8)
    }

    fun decryptExternalBackup(ctx: Context, bytes: ByteArray, passphrase: String? = null): String {
        val plain = if (PortableBackupCrypto.isPortable(bytes)) {
            PortableBackupCrypto.decrypt(bytes, passphrase ?: throw IllegalArgumentException("This portable backup needs its passphrase"))
        } else decrypt(ctx, bytes)
        val json = plain.toString(Charsets.UTF_8)
        require(isRestorableBackupJson(json)) { "This encrypted file is not a complete, supported Lemy backup" }
        return json
    }

    /** Persist a folder selected through Android Storage Access Framework. It may be local or cloud-backed. */
    fun setDestination(ctx: Context, uri: Uri?) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = prefs.getString(DESTINATION, null)?.let(Uri::parse)
        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        if (uri == null) {
            if (old != null) runCatching { ctx.contentResolver.releasePersistableUriPermission(old, flags) }
            prefs.edit().remove(DESTINATION).remove(LAST_EXTERNAL).remove(EXTERNAL_ERROR).apply()
        } else {
            // Acquire the new permission before releasing the old one. If the provider
            // refuses access, the existing backup destination remains usable.
            ctx.contentResolver.takePersistableUriPermission(uri, flags)
            if (old != null && old != uri) runCatching { ctx.contentResolver.releasePersistableUriPermission(old, flags) }
            prefs.edit().putString(DESTINATION, uri.toString()).remove(EXTERNAL_ERROR).apply()
        }
    }

    internal fun copyEncryptedBackupToDestination(
        ctx: Context,
        bytes: ByteArray,
        filename: String,
        portablePassphrase: String? = null
    ) {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(DESTINATION, null) ?: return
        val tree = Uri.parse(raw)
        val resolver = ctx.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val target = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", filename)
            ?: throw java.io.IOException("The selected backup provider could not create a file")
        try {
            val output = resolver.openOutputStream(target, "w")
                ?: throw java.io.IOException("The selected backup provider could not open the new file")
            output.use { it.write(bytes); it.flush() }

            // Read through the provider after closing the output. A successful write call alone
            // doesn't prove that a cloud-backed provider committed the complete document.
            val copied = resolver.openInputStream(target)?.use { it.readBytes() }
                ?: throw java.io.IOException("The backup provider could not verify the saved file")
            require(copied.contentEquals(bytes)) { "The saved off-device backup does not match the original" }
            decryptExternalBackup(ctx, copied, portablePassphrase)
        } catch (error: Exception) {
            // Never leave a partial or unverifiable document looking like a good backup.
            runCatching { DocumentsContract.deleteDocument(resolver, target) }
            throw error
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(LAST_EXTERNAL, System.currentTimeMillis()).remove(EXTERNAL_ERROR).apply()
        pruneExternalBackups(ctx, tree)
    }

    private fun pruneExternalBackups(ctx: Context, tree: Uri) {
        runCatching {
            val resolver = ctx.contentResolver
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val columns = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            val files = mutableListOf<Pair<Long, Uri>>()
            resolver.query(children, columns, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val modifiedCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol) ?: continue
                    if ((name.startsWith("lemy-") || name.startsWith("leanline-")) && name.endsWith(".llbak")) {
                        val id = cursor.getString(idCol)
                        val modified = if (modifiedCol >= 0 && !cursor.isNull(modifiedCol)) cursor.getLong(modifiedCol) else 0L
                        files += modified to DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    }
                }
            }
            files.sortedByDescending { it.first }.drop(14).forEach { (_, uri) ->
                DocumentsContract.deleteDocument(resolver, uri)
            }
        }
    }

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

    fun backupNow(ctx: Context) {
        if (!enabled(ctx)) return
        val request = OneTimeWorkRequestBuilder<AutoBackupWorker>().build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(ON_DEMAND, ExistingWorkPolicy.REPLACE, request)
    }

    internal fun folder(ctx: Context) = File(ctx.filesDir, "automatic-backups").apply { mkdirs() }

    /**
     * Commit a local encrypted backup only after its temporary copy has been flushed and validated.
     * The temporary and final files live in the same directory so rename is atomic on normal filesystems.
     */
    internal fun writeVerifiedBackup(
        dir: File,
        filename: String,
        bytes: ByteArray,
        validate: (ByteArray) -> Boolean
    ): File {
        require(filename.endsWith(".llbak") && File(filename).name == filename) { "Invalid backup filename" }
        if (!dir.exists() && !dir.mkdirs()) throw java.io.IOException("Couldn't create the backup folder")
        val target = File(dir, filename)
        require(!target.exists()) { "A backup with this timestamp already exists" }
        val temp = File(dir, ".$filename.tmp")
        try {
            java.io.FileOutputStream(temp).use { output ->
                output.write(bytes)
                output.flush()
                output.fd.sync()
            }
            val candidate = temp.readBytes()
            require(candidate.contentEquals(bytes) && validate(candidate)) {
                "The new backup did not pass validation"
            }
            if (!temp.renameTo(target)) {
                java.io.FileInputStream(temp).use { input ->
                    java.io.FileOutputStream(target).use { output ->
                        input.copyTo(output)
                        output.flush()
                        output.fd.sync()
                    }
                }
            }
            val committed = target.readBytes()
            require(target.isFile && committed.contentEquals(bytes)) {
                "The completed backup could not be verified"
            }
            return target
        } catch (error: Exception) {
            temp.delete()
            target.delete()
            throw error
        } finally {
            temp.delete()
        }
    }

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

    internal fun isRestorableBackupJson(json: String): Boolean = runCatching {
        val root = org.json.JSONObject(json)
        root.optString("app") in setOf("Lemy", "Lemy") &&
            root.optInt("format", 1) in 1..Backup.FORMAT &&
            listOf("foods", "foodLog", "weights", "days", "exercises", "toilet", "drinks",
                "glucose", "recipes", "recipeItems").all { root.optJSONArray(it) != null }
    }.getOrDefault(false)

    suspend fun latestJson(ctx: Context): String? = withContext(Dispatchers.IO) {
        val files = folder(ctx).listFiles()?.filter { it.extension == "llbak" }
            ?.sortedByDescending { it.lastModified() } ?: return@withContext null
        // A power loss or storage-provider issue can leave the newest file unreadable.
        // Try older retained backups rather than making the user lose the restore option.
        for (file in files) {
            val json = runCatching { decrypt(ctx, file.readBytes()).toString(Charsets.UTF_8) }.getOrNull() ?: continue
            if (isRestorableBackupJson(json)) return@withContext json
        }
        null
    }
}

class AutoBackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!AutoBackup.enabled(applicationContext)) return@withContext Result.success()
        try {
            val json = Backup.export(LeanDb.get(applicationContext))
            val dir = AutoBackup.folder(applicationContext)
            // Millisecond precision prevents two successful runs in the same second from
            // silently replacing one another (for example, a daily and manual backup).
            val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss-SSS", java.util.Locale.UK).format(java.util.Date())
            val encrypted = AutoBackup.encrypt(applicationContext, json.toByteArray(Charsets.UTF_8))
            AutoBackup.writeVerifiedBackup(dir, "lemy-$stamp.llbak", encrypted) { candidate ->
                runCatching {
                    val restoredJson = AutoBackup.decrypt(applicationContext, candidate).toString(Charsets.UTF_8)
                    AutoBackup.isRestorableBackupJson(restoredJson)
                }.getOrDefault(false)
            }
            // Remove abandoned temporary files from interrupted earlier runs.
            dir.listFiles()?.filter { it.extension == "tmp" && System.currentTimeMillis() - it.lastModified() > TimeUnit.DAYS.toMillis(1) }
                ?.forEach { it.delete() }
            dir.listFiles()?.filter { it.extension == "llbak" }?.sortedByDescending { it.lastModified() }?.drop(14)?.forEach { it.delete() }
            val prefs = applicationContext.getSharedPreferences("automatic_backups", Context.MODE_PRIVATE)
            prefs.edit().putLong("last_backup_ms", System.currentTimeMillis()).apply()
            if (AutoBackup.hasDestination(applicationContext)) {
                runCatching {
                    val portablePassphrase = AutoBackup.portablePassphrase(applicationContext)
                    val externalBytes = if (portablePassphrase != null) PortableBackupCrypto.encrypt(json.toByteArray(Charsets.UTF_8), portablePassphrase) else encrypted
                    AutoBackup.copyEncryptedBackupToDestination(applicationContext, externalBytes, "lemy-$stamp.llbak", portablePassphrase)
                }.onFailure { error ->
                    prefs.edit().putString("last_external_backup_error", error.message ?: "Cloud backup failed").apply()
                }
            }
            Result.success()
        } catch (_: Exception) { Result.retry() }
    }
}
