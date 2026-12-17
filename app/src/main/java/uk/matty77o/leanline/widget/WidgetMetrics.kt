package uk.matty77o.leanline.widget

/** Pure presentation maths for the launcher widget. */
object WidgetMetrics {
    /** Percentage of the journey from a higher starting weight down to a lower target. */
    fun progress(startKg: Double?, targetKg: Double, currentKg: Double?): Int {
        if (startKg == null || currentKg == null || !startKg.isFinite() ||
            !targetKg.isFinite() || !currentKg.isFinite() || startKg <= targetKg) return 0
        return (((startKg - currentKg) / (startKg - targetKg)) * 100.0)
            .toInt().coerceIn(0, 100)
    }
}
