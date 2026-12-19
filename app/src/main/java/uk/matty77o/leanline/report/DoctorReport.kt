package uk.matty77o.leanline.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import uk.matty77o.leanline.data.Dates
import java.io.File
import java.util.Locale

/** Everything the report shows, worked out from your own records. Pure numbers, no advice. */
data class ReportData(
    val fromDay: Long, val toDay: Long,
    val weights: List<Pair<Long, Double>>,           // scale readings in the period
    val trend: List<Pair<Long, Double>>,             // smoothed trend in the period
    val loggedDays: Int, val avgKcal: Double?, val avgCarbs: Double?, val avgProtein: Double?, val avgFat: Double?,
    val avgSugars: Double?, val avgFibre: Double?, val targetKcal: Double,
    val avgSteps: Double?, val stepDays: Int, val exerciseSessions: Int, val exerciseMinutes: Double, val avgSleep: Double?,
    val glucose: GlucoseStats?,
    val meals: List<MealRow>
)

data class GlucoseStats(val readings: Int, val avg: Double, val inRangePct: Double, val belowPct: Double, val veryLowPct: Double,
                        val abovePct: Double, val veryHighPct: Double, val lowEpisodes: Int)

data class MealRow(val day: Long, val meal: String, val foods: String, val kcal: Double, val carbs: Double, val before: Double, val after: Double)

object DoctorReport {
    /** Standard CGM ranges: 3.9–10.0 mmol/L in range, below 3.0 very low, above 13.9 very high. */
    fun glucoseStats(values: List<Pair<Long, Double>>): GlucoseStats? {
        if (values.size < 12) return null
        val v = values.sortedBy { it.first }
        val n = v.size.toDouble()
        fun pct(f: (Double) -> Boolean) = v.count { f(it.second) } * 100.0 / n
        // A low episode: readings under 3.9 for 15 minutes or more, counted once until back above 3.9.
        var episodes = 0; var lowSince: Long? = null; var counted = false
        v.forEach { (ms, mmol) ->
            if (mmol < 3.9) {
                if (lowSince == null) { lowSince = ms; counted = false }
                if (!counted && ms - lowSince!! >= 15 * 60_000L) { episodes++; counted = true }
            } else lowSince = null
        }
        return GlucoseStats(v.size, v.map { it.second }.average(), pct { it in 3.9..10.0 }, pct { it < 3.9 }, pct { it < 3.0 },
            pct { it > 10.0 }, pct { it > 13.9 }, episodes)
    }

    private fun f0(v: Double) = String.format(Locale.UK, "%,.0f", v)
    private fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)

    /** Draws the report as an A4 PDF and returns the file. */
    fun write(dir: File, name: String?, d: ReportData): File {
        val doc = PdfDocument()
        val W = 595; val H = 842; val M = 42f
        var pageNo = 0
        lateinit var page: PdfDocument.Page
        lateinit var c: Canvas
        var y = 0f
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 30, 30); textSize = 10.5f }
        val bold = Paint(text).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val grey = Paint(text).apply { color = Color.rgb(110, 110, 110); textSize = 9f }
        val rule = Paint().apply { color = Color.rgb(220, 220, 220); strokeWidth = 1f }

        fun newPage() {
            if (pageNo > 0) doc.finishPage(page)
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            c = page.canvas
            y = M
            c.drawText("Leanline report · ${Dates.uk(d.fromDay)} to ${Dates.uk(d.toDay)}", M, H - 22f, grey)
            c.drawText("Page $pageNo", W - M - 40f, H - 22f, grey)
        }
        fun need(h: Float) { if (y + h > H - 50f) newPage() }
        fun line(s: String, p: Paint = text, gap: Float = 15f) { need(gap); c.drawText(s, M, y, p); y += gap }
        fun heading(s: String) { need(34f); y += 10f; c.drawText(s, M, y, bold.apply { textSize = 13f }); y += 6f; c.drawLine(M, y, W - M, y, rule); y += 16f; bold.textSize = 10.5f }
        fun row(label: String, value: String) { need(15f); c.drawText(label, M, y, text); c.drawText(value, M + 260f, y, bold); y += 15f }

        newPage()
        c.drawText("Weight, food, activity and glucose summary", M, y + 10f, bold.apply { textSize = 17f }); bold.textSize = 10.5f
        y += 30f
        line((name?.let { "$it · " } ?: "") + "${Dates.uk(d.fromDay)} to ${Dates.uk(d.toDay)} (${d.toDay - d.fromDay + 1} days)", grey)
        line("From the person's own Leanline records. Estimates are labelled. This is a summary, not medical advice.", grey)

        heading("Weight")
        if (d.trend.size >= 2) {
            val first = d.trend.first(); val last = d.trend.last()
            val weeks = ((last.first - first.first).coerceAtLeast(1)) / 7.0
            row("Trend weight at start", "${f1(first.second)} kg (${Dates.uk(first.first)})")
            row("Trend weight at end", "${f1(last.second)} kg (${Dates.uk(last.first)})")
            row("Change on trend", "${if (last.second - first.second >= 0) "+" else ""}${f1(last.second - first.second)} kg (${f1((last.second - first.second) / weeks)} kg/week)")
            row("Weigh-ins in period", "${d.weights.size}")
            // Small chart: scale readings as dots, trend as a line
            need(150f)
            val left = M; val top = y; val w = W - 2 * M; val h = 130f
            val all = d.weights.map { it.second } + d.trend.map { it.second }
            val lo = all.min() - 0.5; val hi = all.max() + 0.5
            val span = (d.toDay - d.fromDay).coerceAtLeast(1).toFloat()
            fun px(day: Long) = left + (day - d.fromDay) / span * w
            fun py(kg: Double) = top + h - ((kg - lo) / (hi - lo)).toFloat() * h
            c.drawRect(left, top, left + w, top + h, Paint().apply { style = Paint.Style.STROKE; color = Color.rgb(220, 220, 220) })
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(150, 180, 230) }
            d.weights.forEach { c.drawCircle(px(it.first), py(it.second), 2.2f, dot) }
            val path = Path(); d.trend.forEachIndexed { i, p -> if (i == 0) path.moveTo(px(p.first), py(p.second)) else path.lineTo(px(p.first), py(p.second)) }
            c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.rgb(30, 90, 200) })
            c.drawText("${f1(hi)} kg", left + 4f, top + 11f, grey); c.drawText("${f1(lo)} kg", left + 4f, top + h - 4f, grey)
            y += h + 18f
            line("Dots: scale readings. Line: smoothed trend (less affected by day-to-day water changes).", grey)
        } else line("Not enough weigh-ins in this period.")

        heading("Food (logged days only)")
        row("Days with food logged (800 kcal or more)", "${d.loggedDays} of ${d.toDay - d.fromDay + 1}")
        d.avgKcal?.let {
            row("Average energy", "${f0(it)} kcal/day (planned typical day ${f0(d.targetKcal)})")
            row("Average carbohydrate", "${f0(d.avgCarbs ?: 0.0)} g/day (of which sugars ${f0(d.avgSugars ?: 0.0)} g)")
            row("Average protein / fat / fibre", "${f0(d.avgProtein ?: 0.0)} g / ${f0(d.avgFat ?: 0.0)} g / ${f0(d.avgFibre ?: 0.0)} g")
        } ?: line("No complete days logged.")
        line("Takeaway items logged from delivery apps carry calories only, so their carbs are not included above.", grey)

        heading("Activity and sleep")
        row("Average steps", d.avgSteps?.let { "${f0(it)} a day (${d.stepDays} days recorded)" } ?: "not recorded")
        row("Exercise sessions", "${d.exerciseSessions} (${f0(d.exerciseMinutes)} minutes in total)")
        row("Average sleep", d.avgSleep?.let { "${f1(it)} hours a night" } ?: "not recorded")

        heading("Glucose (CGM)")
        d.glucose?.let { g ->
            row("Readings", f0(g.readings.toDouble()))
            row("Average glucose", "${f1(g.avg)} mmol/L")
            row("Time in range 3.9–10.0 mmol/L", "${f0(g.inRangePct)}%")
            row("Time below 3.9 (of which below 3.0)", "${f1(g.belowPct)}% (${f1(g.veryLowPct)}%)")
            row("Time above 10.0 (of which above 13.9)", "${f0(g.abovePct)}% (${f0(g.veryHighPct)}%)")
            row("Low episodes (below 3.9 for 15 min+)", "${g.lowEpisodes}")
        } ?: line("No CGM data in this period, or too few readings.")

        if (d.meals.isNotEmpty()) {
            heading("Glucose around meals (biggest rises first)")
            line("Reading at the meal, then about 2 hours later. For discussion only.", grey)
            d.meals.sortedByDescending { it.after - it.before }.take(15).forEach { m ->
                need(28f)
                c.drawText("${Dates.uk(m.day)} · ${m.meal.lowercase().replaceFirstChar { it.uppercase() }} · ${f0(m.kcal)} kcal, ${f0(m.carbs)} g carbs", M, y, text)
                c.drawText("${f1(m.before)} → ${f1(m.after)} mmol/L", M + 360f, y, bold); y += 13f
                c.drawText(m.foods.take(95), M, y, grey); y += 15f
            }
        }

        doc.finishPage(page)
        dir.mkdirs()
        val out = File(dir, "Leanline report ${Dates.uk(d.fromDay).replace('/', '-')} to ${Dates.uk(d.toDay).replace('/', '-')}.pdf")
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return out
    }
}
