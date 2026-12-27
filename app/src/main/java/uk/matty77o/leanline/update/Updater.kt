package uk.matty77o.leanline.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uk.matty77o.leanline.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val build: Int, val name: String, val url: String, val sizeBytes: Long)

/**
 * In-app updates from GitHub Releases, same scheme as BudgetApp:
 * tag "v<version>-build<N>", asset "Leanline.apk", installed build = versionCode - 100.
 * Checked at most every 3 hours; an update can be skipped 3 times, then it's required.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/Matty77o/leanline/releases/latest"
    private const val PREFS = "updates"
    const val MAX_SKIPS = 3

    val installedBuild: Int get() = (BuildConfig.VERSION_CODE - 100).coerceAtLeast(0)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun skips(ctx: Context, build: Int) = prefs(ctx).getInt("skips_$build", 0)
    fun skip(ctx: Context, build: Int) = prefs(ctx).edit().putInt("skips_$build", skips(ctx, build) + 1).apply()

    suspend fun check(ctx: Context, force: Boolean): UpdateInfo? = withContext(Dispatchers.IO) {
        // The Google Play build is updated by Google Play only (Play doesn't allow apps to update themselves)
        if (uk.matty77o.leanline.plus.Store.isPlay) return@withContext null
        val p = prefs(ctx)
        if (!force && System.currentTimeMillis() - p.getLong("checked", 0) < 3 * 3600_000L) {
            val b = p.getInt("pending_build", 0)
            return@withContext if (b > installedBuild) UpdateInfo(b, p.getString("pending_name", "")!!, p.getString("pending_url", "")!!, p.getLong("pending_size", 0)) else null
        }
        val c = URL(LATEST).openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "Leanline-Android")
        c.connectTimeout = 15000; c.readTimeout = 15000
        try {
            if (c.responseCode != 200) return@withContext null
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val build = Regex("build(\\d+)").find(j.optString("tag_name"))?.groupValues?.get(1)?.toIntOrNull() ?: return@withContext null
            val assets = j.optJSONArray("assets") ?: return@withContext null
            val asset = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.optString("name") == "Leanline.apk" }
                ?: return@withContext null
            val info = UpdateInfo(build, j.optString("name", j.optString("tag_name")), asset.getString("browser_download_url"), asset.optLong("size"))
            p.edit().putLong("checked", System.currentTimeMillis()).putInt("pending_build", build).putString("pending_name", info.name)
                .putString("pending_url", info.url).putLong("pending_size", info.sizeBytes).apply()
            if (build > installedBuild) info else null
        } catch (e: Exception) { null } finally { c.disconnect() }
    }

    /** Downloads the APK into the app cache, following GitHub's redirect to its download host by hand. */
    suspend fun download(ctx: Context, info: UpdateInfo, progress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val f = File(dir, "Leanline.apk")
        var c = URL(info.url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true
        c.connectTimeout = 20000; c.readTimeout = 30000
        var hops = 0
        while (c.responseCode in 300..399 && hops++ < 5) {
            val loc = c.getHeaderField("Location"); c.disconnect()
            c = URL(loc).openConnection() as HttpURLConnection
            c.connectTimeout = 20000; c.readTimeout = 30000
        }
        if (c.responseCode != 200) throw IllegalStateException("Download failed (HTTP ${c.responseCode})")
        val total = c.contentLengthLong
        c.inputStream.use { input ->
            f.outputStream().use { out ->
                val buf = ByteArray(65536); var got = 0L; var last = -1; var n: Int
                while (input.read(buf).also { n = it } > 0) {
                    out.write(buf, 0, n); got += n
                    if (total > 0) { val pct = (got * 100 / total).toInt(); if (pct != last) { last = pct; withContext(Dispatchers.Main) { progress(pct) } } }
                }
            }
        }
        c.disconnect()
        f
    }

    fun canInstall(ctx: Context) = Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Hands the APK to Android's installer. Same package name + same signing key = installs over the top, data kept. */
    fun install(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
