package uk.matty77o.leanline

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.LeanDb
import uk.matty77o.leanline.data.WaterRepo

/** Quick Settings tile: tap to add 250 ml of water, without opening Lemy. Shows today's total underneath. */
class WaterTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartListening() { refresh() }

    override fun onClick() {
        scope.launch {
            withContext(Dispatchers.IO) { WaterRepo.add(LeanDb.get(applicationContext), Dates.today(), 250, Dates.nowMinute(), "WATER", applicationContext) }
            refresh()
        }
    }

    private fun refresh() {
        scope.launch {
            val ml = withContext(Dispatchers.IO) { runCatching { LeanDb.get(applicationContext).dao().dayNow(Dates.today())?.waterMl ?: 0 }.getOrDefault(0) }
            qsTile?.apply {
                label = "+250 ml water"
                if (Build.VERSION.SDK_INT >= 29) subtitle = if (ml > 0) String.format(java.util.Locale.UK, "%.1f L today", ml / 1000.0) else "Lemy"
                icon = Icon.createWithResource(this@WaterTileService, R.drawable.ic_stat_water)
                state = Tile.STATE_INACTIVE
                updateTile()
            }
        }
    }
}

/** Quick Settings tile: tap to open Lemy straight to a GPS walk. Shows "Walking" while one is being tracked. */
class WalkTileService : TileService() {
    override fun onStartListening() {
        val running = uk.matty77o.leanline.track.WalkTrackerService.state.value.running
        qsTile?.apply {
            label = if (running) "Walking" else "Start a walk"
            if (Build.VERSION.SDK_INT >= 29) subtitle = "Lemy"
            icon = Icon.createWithResource(this@WalkTileService, R.drawable.tile_walk)
            state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        // Walks are started from Lemy itself, so Android lets it use GPS: this opens the walk page.
        val i = Intent(this, MainActivity::class.java).putExtra("open", "track").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= 34)
            startActivityAndCollapse(PendingIntent.getActivity(this, 7, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        else @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated") startActivityAndCollapse(i)
    }
}
