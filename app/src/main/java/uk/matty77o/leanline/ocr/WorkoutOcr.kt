package uk.matty77o.leanline.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/** What a fitness-app screenshot says. Every field is null unless it was actually read from the image. */
data class WorkoutScan(
    val activeKcal: Double?,
    val totalKcal: Double?,
    val minutes: Double?,
    val distanceKm: Double?,
    val avgHr: Double?,
    val rawText: String
) {
    val anything get() = activeKcal != null || totalKcal != null || minutes != null || distanceKm != null || avgHr != null
}

object WorkoutOcr {
    /** On-device text recognition (ML Kit). The image never leaves the phone. */
    suspend fun read(ctx: Context, uri: Uri): WorkoutScan {
        val image = InputImage.fromFilePath(ctx, uri)
        val text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(image).await().text
        return parse(text)
    }

    private fun num(s: String) = s.replace(",", "").toDoubleOrNull()

    /** Pure parser (unit-tested). Understands Samsung Health / Google Fit / Strava-style summaries in English. */
    fun parse(text: String): WorkoutScan {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val joined = lines.joinToString("\n")

        // Calories: prefer a labelled value; a label may sit on the line before the number.
        var active: Double? = null; var total: Double? = null
        val kcalRe = Regex("(\\d{1,2},?\\d{3}|\\d{1,4})\\s*(k?cal|Cal)\\b", RegexOption.IGNORE_CASE)
        lines.forEachIndexed { i, line ->
            val m = kcalRe.find(line) ?: return@forEachIndexed
            val v = num(m.groupValues[1]) ?: return@forEachIndexed
            val ctxText = (lines.getOrNull(i - 1).orEmpty() + " " + line).lowercase()
            when {
                "total" in ctxText -> if (total == null) total = v
                "active" in ctxText || "burn" in ctxText || "calorie" in ctxText || "energy" in ctxText -> if (active == null) active = v
                active == null -> active = v
            }
        }

        // Duration: h:mm:ss, mm:ss next to a duration label, "1 h 5 min", "45 min"
        var minutes: Double? = null
        Regex("\\b(\\d{1,2}):(\\d{2}):(\\d{2})\\b").find(joined)?.let { m ->
            minutes = m.groupValues[1].toDouble() * 60 + m.groupValues[2].toDouble() + m.groupValues[3].toDouble() / 60
        }
        if (minutes == null) Regex("(\\d+)\\s*h(?:r|rs|ours?)?\\s*(\\d+)\\s*m(?:in)?", RegexOption.IGNORE_CASE).find(joined)?.let { m ->
            minutes = m.groupValues[1].toDouble() * 60 + m.groupValues[2].toDouble()
        }
        if (minutes == null) lines.forEachIndexed { i, line ->
            if (minutes != null) return@forEachIndexed
            val label = (lines.getOrNull(i - 1).orEmpty() + " " + line).lowercase()
            if ("duration" in label || "workout time" in label || "time" in label)
                Regex("\\b(\\d{1,2}):(\\d{2})\\b").find(line)?.let { m -> minutes = m.groupValues[1].toDouble() + m.groupValues[2].toDouble() / 60 }
        }
        if (minutes == null) Regex("(\\d+)\\s*min", RegexOption.IGNORE_CASE).find(joined)?.let { minutes = it.groupValues[1].toDouble() }

        val dist = Regex("(\\d+[.,]\\d+|\\d+)\\s*km\\b", RegexOption.IGNORE_CASE).find(joined)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()

        var hr: Double? = null
        lines.forEachIndexed { i, line ->
            if (hr != null) return@forEachIndexed
            val label = (lines.getOrNull(i - 1).orEmpty() + " " + line).lowercase()
            if ("avg" in label || "average" in label) Regex("(\\d{2,3})\\s*bpm", RegexOption.IGNORE_CASE).find(line)?.let { hr = it.groupValues[1].toDouble() }
        }
        if (hr == null) Regex("(\\d{2,3})\\s*bpm", RegexOption.IGNORE_CASE).find(joined)?.let { hr = it.groupValues[1].toDouble() }

        return WorkoutScan(active, total, minutes, dist, hr?.takeIf { it in 40.0..220.0 }, text)
    }
}
