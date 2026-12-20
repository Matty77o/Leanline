package uk.matty77o.leanline.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.runtime.collectAsState
import uk.matty77o.leanline.engine.TodayRings

/** Which metrics the Today header shows (kept on this phone, so Matt and Sev can each choose their own). */
object RingPrefs {
    private var loaded = false
    val layout = MutableStateFlow(TodayRings.DEFAULT)
    fun load(ctx: Context): MutableStateFlow<TodayRings.Layout> {
        if (!loaded) { layout.value = TodayRings.decode(ctx.getSharedPreferences("today_rings", Context.MODE_PRIVATE).getString("layout", null)); loaded = true }
        return layout
    }
    /** Whatever's in the big ring: the app's main focus (calories unless changed). */
    fun focus(ctx: Context): TodayRings.Metric = load(ctx).value.hero

    fun save(ctx: Context, l: TodayRings.Layout) {
        ctx.getSharedPreferences("today_rings", Context.MODE_PRIVATE).edit().putString("layout", l.encode()).apply()
        layout.value = l; loaded = true
        uk.matty77o.leanline.widget.LeanlineWidgetProvider.refresh(ctx)
        ctx.getSharedPreferences("lemy", Context.MODE_PRIVATE).edit().putString("focus", l.hero.name).apply()
    }
}

/** The focus metric when it's a nutrient (sugar, carbs, fat…), or null when it's calories, water or steps. */
@androidx.compose.runtime.Composable
fun focusNutrient(): TodayRings.Metric? {
    val m = RingPrefs.load(androidx.compose.ui.platform.LocalContext.current).collectAsState().value.hero
    return m.takeIf { TodayRings.foodValue(it, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0) != null }
}
