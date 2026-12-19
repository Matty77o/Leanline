package uk.matty77o.leanline.engine

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lemy's feedback on a progress photo. Everything is worked out on the phone from the photo's outline; nothing
 * leaves the phone. He comments on how fair the comparison is and on change over time, then on what to do next
 * using your own numbers. He never picks at body parts.
 */
object PhotoFeedback {
    data class Metrics(
        val waistRatio: Double?,     // front: waist width ÷ shoulder width. side: waist depth ÷ shoulder-to-hip length
        val shoulderFrac: Double?,   // how big you are in the frame (distance from the camera)
        val brightness: Double?,     // 0–1
        val tiltDeg: Double?,
        val fullBody: Boolean,
        val armsOut: Boolean,
        val epochDay: Long
    )

    data class Habits(
        val avgKcal7: Double?, val targetKcal: Double,
        val avgSteps7: Double?,
        val avgProtein7: Double?, val proteinTarget: Double,
        val loggedDays7: Int,
        val kgLostOnTrend: Double
    )

    data class Feedback(val photo: List<String>, val progress: String?, val next: List<String>, val changePct: Double?)

    /** Width of the body outline on [row], following the run of "person" pixels that includes column [cx]. */
    fun runWidth(mask: FloatArray, w: Int, row: Int, cx: Int, threshold: Float = 0.5f): Int {
        if (cx !in 0 until w) return 0
        val base = row * w
        if (mask[base + cx] < threshold) return 0
        var l = cx; var r = cx
        while (l > 0 && mask[base + l - 1] >= threshold) l--
        while (r < w - 1 && mask[base + r + 1] >= threshold) r++
        return r - l + 1
    }

    /** Narrowest outline width between two rows (the natural waist), or null if the body isn't found there. */
    fun narrowest(mask: FloatArray, w: Int, h: Int, fromRow: Int, toRow: Int, cx: Int): Int? =
        (fromRow.coerceIn(0, h - 1)..toRow.coerceIn(0, h - 1)).map { runWidth(mask, w, it, cx) }.filter { it > 0 }.minOrNull()

    private fun pct(v: Double) = String.format(Locale.UK, "%.0f", abs(v) * 100)

    fun feedback(now: Metrics, first: Metrics?, last: Metrics?, h: Habits): Feedback {
        val photo = mutableListOf<String>()
        if (!now.fullBody) photo += "I can't see all of you. Prop the phone at about waist height, 2 to 3 metres away, so you're in head to toe."
        now.tiltDeg?.let { if (it > 4) photo += "The phone's on the wonk (about ${it.roundToInt()}°). Prop it against something straight." }
        if (!now.armsOut) photo += "Hold your arms a little away from your sides next time, so I can see your waistline properly."
        if (last != null) {
            val a = now.shoulderFrac; val b = last.shoulderFrac
            if (a != null && b != null && abs(a - b) / b > 0.12)
                photo += "You're ${if (a > b) "closer to" else "further from"} the camera than last time. Stand on the same spot each time (a bit of tape on the floor works)."
            val x = now.brightness; val y = last.brightness
            if (x != null && y != null && abs(x - y) > 0.15)
                photo += "The light's quite different from last time. Same room and time of day makes it a fair fight."
        }
        if (photo.isEmpty()) photo += "Good photo: you're all in, the phone's straight and it matches your last one. That's how to do it."

        var change: Double? = null
        val progress = when {
            first == null -> "This is your first one, so it's the \"before\". Take the next in about 4 weeks: same spot, same light, same clothes."
            now.epochDay - first.epochDay < 14 -> "Too soon to compare with your first photo. Changes usually show after 4 to 6 weeks, so don't judge yet."
            now.waistRatio == null || first.waistRatio == null -> "I couldn't read your waistline in one of the photos, so I can't compare them fairly. The tape measure will tell you."
            else -> {
                val c = (now.waistRatio - first.waistRatio) / first.waistRatio
                change = c
                when {
                    c <= -0.02 -> "Compared with your shoulders, your waistline looks about ${pct(c)}% narrower than in your first photo. That's real progress, and it's fat coming off."
                    c >= 0.02 -> "Your waistline looks a touch wider than in your first photo (about ${pct(c)}%). It's often clothes, posture, lighting or a big meal, so check it with the tape measure before you worry."
                    else -> "Your outline looks about the same as your first photo. Photos lag behind the scales, so keep going: give it another few weeks."
                }
            }
        }

        val next = mutableListOf<String>()
        if (h.loggedDays7 < 5) next += "You logged ${h.loggedDays7} of the last 7 days. Log every day for a week so I can see what's really going on."
        h.avgKcal7?.let { k ->
            val diff = k - h.targetKcal
            if (diff > 100) next += "You've averaged about ${diff.roundToInt()} kcal a day over your target this week. That's the biggest lever: plan dinners ahead and swap one snack for something lighter."
            else if (diff < -400) next += "You've been well under your target (about ${(-diff).roundToInt()} kcal a day). Too low makes you hungry and tired, so eat up to your target."
        }
        h.avgSteps7?.let { s ->
            if (s < 7000) next += "Steps are averaging ${s.roundToInt()} a day. A 20-minute walk after dinner adds about 2,000, and the hourly 100-steps alarm will help."
        }
        if (h.avgProtein7 != null && h.avgProtein7 < h.proteinTarget * 0.8)
            next += "Protein's been about ${h.avgProtein7.roundToInt()} g a day against your ${h.proteinTarget.roundToInt()} g target. More protein keeps muscle while the fat goes and keeps you fuller: lean meat, fish, eggs, Greek yoghurt or beans."
        if (next.isEmpty()) next += "Your numbers look spot on this week. Keep doing exactly what you're doing; the photos will catch up."
        return Feedback(photo, progress, next.take(3), change)
    }
}
