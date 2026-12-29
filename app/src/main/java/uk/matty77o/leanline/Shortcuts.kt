package uk.matty77o.leanline

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/**
 * Long-press the Lemy icon: Scan a barcode, Add a glass of water, Start a walk, Weigh in.
 * They're attached to whichever live-icon version of Lemy is showing, so they follow it when the ring fills up.
 */
object Shortcuts {
    private data class S(val id: String, val short: String, val long: String, val icon: Int, val open: String)

    private val ALL = listOf(
        S("scan", "Scan", "Scan a barcode", R.drawable.sc_scan, "scan"),
        S("water", "+250 ml water", "Add a glass of water", R.drawable.sc_water, "water"),
        S("walk", "Start a walk", "Start a GPS walk", R.drawable.sc_walk, "track"),
        S("weigh", "Weigh in", "Log a weigh-in", R.drawable.sc_weigh, "weigh"),
    )

    fun publish(ctx: Context) = runCatching {
        val current = ctx.getSharedPreferences("live_icon", Context.MODE_PRIVATE).getString("current", "p0") ?: "p0"
        val activity = ComponentName(ctx, "${ctx.packageName}.Launcher_$current")
        val list = ALL.mapIndexed { i, s ->
            ShortcutInfoCompat.Builder(ctx, s.id)
                .setShortLabel(s.short).setLongLabel(s.long)
                .setIcon(IconCompat.createWithResource(ctx, s.icon))
                .setActivity(activity).setRank(i)
                .setIntent(Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("open", s.open)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                .build()
        }
        ShortcutManagerCompat.setDynamicShortcuts(ctx, list)
    }
}
