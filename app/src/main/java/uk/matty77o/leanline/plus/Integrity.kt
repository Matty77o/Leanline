package uk.matty77o.leanline.plus

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import uk.matty77o.leanline.BuildConfig
import java.security.MessageDigest

/**
 * Is this a genuine copy of Leanline? A copy that's been unpacked, changed and re-signed has a different signing
 * certificate, and one made debuggable has been tampered with. A changed copy keeps working, including every
 * safety feature, but Plus (bought or by access code) is switched off and adverts stay on.
 */
object Integrity {
    @Volatile private var cached: Boolean? = null

    fun genuine(ctx: Context): Boolean = cached ?: check(ctx).also { cached = it }

    private fun check(ctx: Context): Boolean = runCatching {
        if (BuildConfig.DEBUG) return@runCatching true                      // our own test builds
        if (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) return@runCatching false
        val allowed = BuildConfig.SIGNING_CERTS.split(',').map { it.trim().uppercase() }.filter { it.isNotEmpty() }.toSet()
        val certs = signingCerts(ctx)
        certs.isNotEmpty() && certs.all { it in allowed }
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    private fun signingCerts(ctx: Context): List<String> {
        val pm = ctx.packageManager
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo ?: return emptyList()
            if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory.takeLast(1).toTypedArray()
        } else pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures ?: return emptyList()
        return sigs.map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02X".format(it) } }
    }
}
