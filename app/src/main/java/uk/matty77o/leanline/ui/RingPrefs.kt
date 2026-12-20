package uk.matty77o.leanline.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import uk.matty77o.leanline.engine.TodayRings

/** Which metrics the Today header shows (kept on this phone, so Matt and Sev can each choose their own). */
object RingPrefs {
    private var loaded = false
    val layout = MutableStateFlow(TodayRings.DEFAULT)
    fun load(ctx: Context): MutableStateFlow<TodayRings.Layout> {
        if (!loaded) { layout.value = TodayRings.decode(ctx.getSharedPreferences("today_rings", Context.MODE_PRIVATE).getString("layout", null)); loaded = true }
        return layout
    }
    fun save(ctx: Context, l: TodayRings.Layout) {
        ctx.getSharedPreferences("today_rings", Context.MODE_PRIVATE).edit().putString("layout", l.encode()).apply()
        layout.value = l; loaded = true
    }
}
