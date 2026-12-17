package uk.matty77o.leanline.engine

/** Average of actual recorded daily values; absent days must not be treated as zero. */
data class RecordedAverage(val total: Double, val average: Double, val count: Int)

object AssistantStats {
    fun averageRecorded(values: List<Double>): RecordedAverage? {
        val recorded = values.filter { it.isFinite() && it >= 0.0 }
        if (recorded.isEmpty()) return null
        val total = recorded.sum()
        return RecordedAverage(total, total / recorded.size, recorded.size)
    }
}
