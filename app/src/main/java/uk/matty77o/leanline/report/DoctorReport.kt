package uk.matty77o.leanline.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import uk.matty77o.leanline.data.Dates
import java.io.File
import java.util.Locale
import kotlin.math.sqrt

/** Everything the report shows, worked out from your own records. Pure numbers, no advice. */
data class ReportData(
    val fromDay: Long, val toDay: Long,
    val weights: List<Pair<Long, Double>>,           // scale readings in the period
    val trend: List<Pair<Long, Double>>,             // smoothed trend in the period
    val loggedDays: Int, val avgKcal: Double?, val avgCarbs: Double?, val avgProtein: Double?, val avgFat: Double?,
    val avgSugars: Double?, val avgFibre: Double?, val targetKcal: Double,
    val avgSteps: Double?, val stepDays: Int, val exerciseSessions: Int, val exerciseMinutes: Double, val avgSleep: Double?,
    val glucose: GlucoseStats?,
    val meals: List<MealRow>,
    val patientName: String? = null,
    val ageYears: Int? = null,
    val sex: String? = null,
    val heightCm: Double? = null,
    val goalKg: Double? = null,
    val usesInsulin: Boolean = false,
    val generatedDay: Long = Dates.today()
)

/** Hour-of-day glucose spread for the 24-hour profile (AGP style). */
data class HourBand(val hour: Int, val p5: Double, val p25: Double, val p50: Double, val p75: Double, val p95: Double)

data class GlucoseStats(val readings: Int, val avg: Double, val inRangePct: Double, val belowPct: Double, val veryLowPct: Double,
                        val abovePct: Double, val veryHighPct: Double, val lowEpisodes: Int,
                        val sd: Double = 0.0, val activePct: Double? = null, val profile: List<HourBand> = emptyList()) {
    /** Coefficient of variation, %. */
    val cv get() = if (avg > 0) sd / avg * 100 else 0.0
    /** Glucose Management Indicator (Bergenstal 2018): GMI % = 3.31 + 0.02392 × mean glucose in mg/dL. */
    val gmiPct get() = 3.31 + 0.02392 * (avg * 18.018)
    /** GMI in mmol/mol (IFCC). */
    val gmiMmolMol get() = (gmiPct - 2.15) * 10.929
}

data class MealRow(val day: Long, val meal: String, val foods: String, val kcal: Double, val carbs: Double, val before: Double, val after: Double)

object DoctorReport {
    /** Standard CGM ranges: 3.9–10.0 mmol/L in range, below 3.0 very low, above 13.9 very high. */
    fun glucoseStats(values: List<Pair<Long, Double>>, days: Int? = null, zone: java.time.ZoneId = Dates.zone): GlucoseStats? {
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
        val mean = v.map { it.second }.average()
        val sd = sqrt(v.sumOf { (it.second - mean) * (it.second - mean) } / n)
        // CGM active: readings against one every 5 minutes for the period.
        val active = days?.let { (n / (it * 288.0) * 100).coerceAtMost(100.0) }
        val byHour = v.groupBy { java.time.Instant.ofEpochMilli(it.first).atZone(zone).hour }
        fun q(s: List<Double>, p: Double): Double { val i = (p * (s.size - 1)); val lo = i.toInt(); val hi = minOf(lo + 1, s.size - 1); return s[lo] + (s[hi] - s[lo]) * (i - lo) }
        val profile = (0..23).mapNotNull { h ->
            val s = byHour[h]?.map { it.second }?.sorted()?.takeIf { it.size >= 3 } ?: return@mapNotNull null
            HourBand(h, q(s, 0.05), q(s, 0.25), q(s, 0.5), q(s, 0.75), q(s, 0.95))
        }
        return GlucoseStats(v.size, mean, pct { it in 3.9..10.0 }, pct { it < 3.9 }, pct { it < 3.0 },
            pct { it > 10.0 }, pct { it > 13.9 }, episodes, sd, active, profile)
    }

    private fun f0(v: Double) = String.format(Locale.UK, "%,.0f", v)
    private fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)

    // ---- palette: clinical navy, calm greys, standard CGM range colours ----
    private val NAVY = Color.rgb(11, 37, 69)
    private val BLUE = Color.rgb(30, 96, 200)
    private val INK = Color.rgb(28, 32, 38)
    private val MUTED = Color.rgb(104, 112, 122)
    private val LINE = Color.rgb(222, 226, 232)
    private val PANEL = Color.rgb(245, 247, 250)
    private val GREEN = Color.rgb(46, 160, 90)
    private val AMBER = Color.rgb(240, 170, 40)
    private val ORANGE = Color.rgb(226, 110, 40)
    private val RED = Color.rgb(214, 54, 54)
    private val DARKRED = Color.rgb(140, 20, 30)

    /** Draws the report as an A4 PDF and returns the file. */
    fun write(dir: File, name: String?, d: ReportData): File {
        val doc = PdfDocument()
        var page: PdfDocument.Page? = null
        render(d.copy(patientName = name ?: d.patientName), { n ->
            page?.let { doc.finishPage(it) }
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, n).create())
            page!!.canvas
        })
        page?.let { doc.finishPage(it) }
        dir.mkdirs()
        val out = File(dir, "Leanline report ${Dates.uk(d.fromDay).replace('/', '-')} to ${Dates.uk(d.toDay).replace('/', '-')}.pdf")
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return out
    }

    const val W = 595; const val H = 842
    private const val M = 36f

    /** Draws every page. [newPage] is given the page number and returns the canvas to draw on (A4 in points). */
    fun render(d: ReportData, newPage: (Int) -> Canvas): Int {
        val p = Paints()
        var pageNo = 0
        lateinit var c: Canvas
        var y = 0f
        val days = (d.toDay - d.fromDay + 1).toInt()
        val period = "${Dates.uk(d.fromDay)} – ${Dates.uk(d.toDay)} ($days days)"

        fun startPage() {
            pageNo++
            c = newPage(pageNo)
            c.drawColor(Color.WHITE)
            // Header band
            c.drawRect(0f, 0f, W.toFloat(), 62f, p.fill(NAVY))
            c.drawText("LEANLINE", M, 24f, p.text(8.5f, Color.rgb(150, 180, 230), bold = true, spacing = 0.18f))
            c.drawText(if (pageNo == 1) "Patient-generated health summary" else "Glucose (continuous glucose monitoring)", M, 46f, p.text(16f, Color.WHITE, bold = true))
            p.right(c, period, W - M, 26f, p.text(9f, Color.rgb(210, 222, 240)))
            p.right(c, "Generated ${Dates.uk(d.generatedDay)}", W - M, 42f, p.text(8.5f, Color.rgb(170, 190, 220)))
            c.drawRect(0f, 62f, W.toFloat(), 65f, p.fill(BLUE))
            // Footer
            c.drawLine(M, H - 34f, W - M, H - 34f, p.stroke(LINE, 0.8f))
            c.drawText("Patient-generated data from the Leanline app. Not a clinical record. Estimates are labelled. Contains no treatment or insulin advice.",
                M, H - 22f, p.text(7.4f, MUTED))
            p.right(c, "Page $pageNo", W - M, H - 22f, p.text(7.5f, MUTED, bold = true))
            y = 84f
        }
        fun section(title: String) {
            y += 10f
            c.drawRect(M, y - 9f, M + 3f, y + 3f, p.fill(BLUE))
            c.drawText(title.uppercase(Locale.UK), M + 9f, y + 1f, p.text(9.5f, NAVY, bold = true, spacing = 0.08f))
            y += 14f
        }

        // ======================= PAGE 1 =======================
        startPage()
        // Patient panel
        val bmi = { kg: Double -> d.heightCm?.takeIf { it > 50 }?.let { kg / ((it / 100) * (it / 100)) } }
        val startKg = d.trend.firstOrNull()?.second ?: d.weights.firstOrNull()?.second
        val endKg = d.trend.lastOrNull()?.second ?: d.weights.lastOrNull()?.second
        c.drawRoundRect(RectF(M, y, W - M, y + 66f), 6f, 6f, p.fill(PANEL))
        c.drawRoundRect(RectF(M, y, W - M, y + 66f), 6f, 6f, p.stroke(LINE, 0.8f))
        val cells = listOf(
            "Patient" to (d.patientName?.takeIf { it.isNotBlank() } ?: "Not stated"),
            "Age / sex" to listOfNotNull(d.ageYears?.let { "$it y" }, d.sex?.lowercase()?.replaceFirstChar { it.uppercase() }).joinToString(" · ").ifBlank { "-" },
            "Height" to (d.heightCm?.let { "${f0(it)} cm" } ?: "-"),
            "Insulin" to (if (d.usesInsulin) "Yes" else "No"),
            "Weight (trend)" to (endKg?.let { "${f1(it)} kg" } ?: "-"),
            "BMI" to (endKg?.let(bmi)?.let { "${f1(it)} kg/m²" } ?: "-"),
            "Goal weight" to (d.goalKg?.let { "${f1(it)} kg" } ?: "-"),
            "Food logged" to "${d.loggedDays} of $days days")
        cells.forEachIndexed { i, (k, v) ->
            val col = i % 4; val row = i / 4
            val x = M + 12f + col * ((W - 2 * M - 24f) / 4)
            val yy = y + 20f + row * 28f
            c.drawText(k.uppercase(Locale.UK), x, yy - 3f, p.text(7.2f, MUTED, bold = true, spacing = 0.06f))
            c.drawText(p.fit(v, (W - 2 * M - 24f) / 4 - 10f, p.text(10f, INK, bold = true)), x, yy + 9f, p.text(10f, INK, bold = true))
        }
        y += 80f

        // Headline tiles
        val tileW = (W - 2 * M - 3 * 8f) / 4
        val weeks = d.trend.takeIf { it.size >= 2 }?.let { ((it.last().first - it.first().first).coerceAtLeast(1)) / 7.0 }
        val change = if (d.trend.size >= 2) d.trend.last().second - d.trend.first().second else null
        val g = d.glucose
        val tiles = listOf(
            Triple("Weight change", change?.let { (if (it > 0) "+" else "") + f1(it) + " kg" } ?: "-", change?.let { "${f1(it / weeks!!)} kg/week on trend" } ?: "not enough weigh-ins"),
            Triple("Energy intake", d.avgKcal?.let { f0(it) } ?: "-", d.avgKcal?.let { "kcal/day · plan ${f0(d.targetKcal)}" } ?: "no complete days"),
            Triple("Time in range", g?.let { "${f0(it.inRangePct)}%" } ?: "-", g?.let { "3.9–10.0 mmol/L · target >70%" } ?: "no CGM data"),
            Triple("GMI", g?.let { "${f1(it.gmiPct)}%" } ?: "-", g?.let { "${f0(it.gmiMmolMol)} mmol/mol · mean ${f1(it.avg)}" } ?: "no CGM data"))
        tiles.forEachIndexed { i, (k, v, s) ->
            val x = M + i * (tileW + 8f)
            c.drawRoundRect(RectF(x, y, x + tileW, y + 62f), 6f, 6f, p.stroke(LINE, 0.9f))
            c.drawRect(x, y + 6f, x + 2.5f, y + 56f, p.fill(if (i == 2 && g != null) (if (g.inRangePct >= 70) GREEN else AMBER) else BLUE))
            c.drawText(k.uppercase(Locale.UK), x + 10f, y + 15f, p.text(7.2f, MUTED, bold = true, spacing = 0.06f))
            c.drawText(v, x + 10f, y + 38f, p.text(18f, NAVY, bold = true))
            c.drawText(p.fit(s, tileW - 14f, p.text(7.5f, MUTED)), x + 10f, y + 52f, p.text(7.5f, MUTED))
        }
        y += 76f

        // Weight chart
        section("Weight")
        if (d.trend.size >= 2 || d.weights.size >= 2) {
            val left = M + 30f; val top = y; val w = W - M - left; val h = 150f
            val all = d.weights.map { it.second } + d.trend.map { it.second } + listOfNotNull(d.goalKg?.takeIf { goal -> (d.weights + d.trend).any { kotlin.math.abs(it.second - goal) < 3 } })
            val lo = kotlin.math.floor(all.min() - 0.5); val hi = kotlin.math.ceil(all.max() + 0.5)
            val span = (d.toDay - d.fromDay).coerceAtLeast(1).toFloat()
            fun px(day: Long) = left + (day - d.fromDay) / span * w
            fun py(kg: Double) = top + h - ((kg - lo) / (hi - lo)).toFloat() * h
            // grid
            val steps = 5
            for (i in 0..steps) {
                val kg = lo + (hi - lo) * i / steps
                val yy = py(kg)
                c.drawLine(left, yy, left + w, yy, p.stroke(LINE, 0.6f))
                p.right(c, f1(kg), left - 5f, yy + 3f, p.text(7.4f, MUTED))
            }
            listOf(d.fromDay, (d.fromDay + d.toDay) / 2, d.toDay).forEach { day ->
                val x = px(day); c.drawLine(x, top + h, x, top + h + 3f, p.stroke(MUTED, 0.6f))
                p.center(c, Dates.uk(day), x, top + h + 12f, p.text(7.4f, MUTED))
            }
            d.goalKg?.takeIf { it in lo..hi }?.let { goal ->
                c.drawLine(left, py(goal), left + w, py(goal), p.stroke(GREEN, 1f).apply { pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f) })
                c.drawText("Goal ${f1(goal)} kg", left + 4f, py(goal) - 3f, p.text(7f, GREEN, bold = true))
            }
            val dot = p.fill(Color.rgb(150, 182, 235))
            d.weights.forEach { c.drawCircle(px(it.first), py(it.second), 2.3f, dot) }
            if (d.trend.size >= 2) {
                val area = Path(); val line = Path()
                d.trend.forEachIndexed { i, (day, kg) -> if (i == 0) { line.moveTo(px(day), py(kg)); area.moveTo(px(day), top + h); area.lineTo(px(day), py(kg)) } else { line.lineTo(px(day), py(kg)); area.lineTo(px(day), py(kg)) } }
                area.lineTo(px(d.trend.last().first), top + h); area.close()
                c.drawPath(area, p.fill(Color.argb(28, 30, 96, 200)))
                c.drawPath(line, p.stroke(BLUE, 2f))
            }
            c.drawLine(left, top + h, left + w, top + h, p.stroke(MUTED, 0.8f))
            y += h + 22f
            c.drawCircle(M + 4f, y - 3f, 2.3f, dot); c.drawText("Scale readings", M + 10f, y, p.text(7.5f, MUTED))
            c.drawLine(M + 80f, y - 3f, M + 96f, y - 3f, p.stroke(BLUE, 2f)); c.drawText("Smoothed trend (less affected by day-to-day water changes)", M + 100f, y, p.text(7.5f, MUTED))
            y += 8f
            startKg?.let { s -> endKg?.let { e ->
                y += 6f
                c.drawText("Start ${f1(s)} kg${bmi(s)?.let { " (BMI ${f1(it)})" } ?: ""}  →  end ${f1(e)} kg${bmi(e)?.let { " (BMI ${f1(it)})" } ?: ""}  ·  ${d.weights.size} weigh-ins",
                    M, y, p.text(8.5f, INK)); y += 6f
            } }
        } else { c.drawText("Not enough weigh-ins in this period.", M, y, p.text(9f, MUTED)); y += 14f }

        // Food and activity tables, side by side
        section("Nutrition and activity")
        val colW = (W - 2 * M - 12f) / 2
        fun table(x: Float, top: Float, title: String, rows: List<Pair<String, String>>): Float {
            var yy = top
            c.drawRect(x, yy, x + colW, yy + 16f, p.fill(NAVY))
            c.drawText(title, x + 8f, yy + 11f, p.text(8f, Color.WHITE, bold = true))
            yy += 16f
            rows.forEachIndexed { i, (k, v) ->
                if (i % 2 == 0) c.drawRect(x, yy, x + colW, yy + 17f, p.fill(PANEL))
                c.drawText(k, x + 8f, yy + 11.5f, p.text(8.3f, INK))
                p.right(c, v, x + colW - 8f, yy + 11.5f, p.text(8.3f, NAVY, bold = true))
                yy += 17f
            }
            c.drawRect(x, top, x + colW, yy, p.stroke(LINE, 0.8f))
            return yy
        }
        val food = if (d.avgKcal != null) listOf(
            "Energy" to "${f0(d.avgKcal)} kcal/day",
            "Planned typical day" to "${f0(d.targetKcal)} kcal",
            "Carbohydrate" to "${f0(d.avgCarbs ?: 0.0)} g/day",
            "of which sugars" to "${f0(d.avgSugars ?: 0.0)} g/day",
            "Protein" to "${f0(d.avgProtein ?: 0.0)} g/day",
            "Fat" to "${f0(d.avgFat ?: 0.0)} g/day",
            "Fibre" to "${f0(d.avgFibre ?: 0.0)} g/day") else listOf("Complete days logged" to "none")
        val act = listOf(
            "Average steps" to (d.avgSteps?.let { f0(it) } ?: "not recorded"),
            "Days with steps" to "${d.stepDays} of $days",
            "Exercise sessions" to "${d.exerciseSessions}",
            "Exercise time" to "${f0(d.exerciseMinutes)} min",
            "Average sleep" to (d.avgSleep?.let { "${f1(it)} h/night" } ?: "not recorded"))
        val b1 = table(M, y, "FOOD (averages over ${d.loggedDays} logged days)", food)
        val b2 = table(M + colW + 12f, y, "ACTIVITY AND SLEEP", act)
        y = maxOf(b1, b2) + 12f
        c.drawText("Logged days = 800 kcal or more recorded. Takeaway items from delivery apps carry calories only.", M, y, p.text(7.4f, MUTED))

        // ======================= PAGE 2: glucose =======================
        if (g != null) {
            startPage()
            section("Glucose statistics and targets")
            // Metrics table with international consensus targets (Battelino et al., Diabetes Care 2019)
            val rows = listOfNotNull(
                Triple("Readings", f0(g.readings.toDouble()), "") ,
                g.activePct?.let { Triple("CGM active", "${f0(it)}%", ">70%") },
                Triple("Mean glucose", "${f1(g.avg)} mmol/L", ""),
                Triple("GMI", "${f1(g.gmiPct)}% · ${f0(g.gmiMmolMol)} mmol/mol", ""),
                Triple("Glucose variability (CV)", "${f1(g.cv)}%", "≤36%"),
                Triple("Time in range 3.9–10.0", "${f1(g.inRangePct)}%", ">70%"),
                Triple("Time below 3.9", "${f1(g.belowPct)}%", "<4%"),
                Triple("Time below 3.0", "${f1(g.veryLowPct)}%", "<1%"),
                Triple("Time above 10.0", "${f1(g.abovePct)}%", "<25%"),
                Triple("Time above 13.9", "${f1(g.veryHighPct)}%", "<5%"),
                Triple("Low episodes (<3.9 for 15 min+)", "${g.lowEpisodes}", ""))
            fun meets(row: String): Boolean? = when (row) {
                "CGM active" -> (g.activePct ?: 0.0) > 70
                "Glucose variability (CV)" -> g.cv <= 36
                "Time in range 3.9–10.0" -> g.inRangePct > 70
                "Time below 3.9" -> g.belowPct < 4
                "Time below 3.0" -> g.veryLowPct < 1
                "Time above 10.0" -> g.abovePct < 25
                "Time above 13.9" -> g.veryHighPct < 5
                else -> null
            }
            val tableW = 330f
            var yy = y
            c.drawRect(M, yy, M + tableW, yy + 16f, p.fill(NAVY))
            c.drawText("METRIC", M + 8f, yy + 11f, p.text(7.5f, Color.WHITE, bold = true))
            c.drawText("RESULT", M + 175f, yy + 11f, p.text(7.5f, Color.WHITE, bold = true))
            c.drawText("TARGET*", M + 270f, yy + 11f, p.text(7.5f, Color.WHITE, bold = true))
            yy += 16f
            rows.forEachIndexed { i, (k, v, t) ->
                if (i % 2 == 0) c.drawRect(M, yy, M + tableW, yy + 18f, p.fill(PANEL))
                c.drawText(k, M + 8f, yy + 12f, p.text(8.3f, INK))
                c.drawText(v, M + 175f, yy + 12f, p.text(8.3f, NAVY, bold = true))
                c.drawText(t, M + 270f, yy + 12f, p.text(8.3f, MUTED))
                meets(k)?.let { ok -> c.drawCircle(M + tableW - 12f, yy + 9f, 3.6f, p.fill(if (ok) GREEN else AMBER)) }
                yy += 18f
            }
            c.drawRect(M, y, M + tableW, yy, p.stroke(LINE, 0.8f))

            // Time-in-ranges stacked bar (AGP style)
            val bx = M + tableW + 34f; val bw = 34f; val btop = y + 4f; val bh = yy - y - 8f
            val segs = listOf(
                Triple(g.veryHighPct, ORANGE, "Very high >13.9"),
                Triple(g.abovePct - g.veryHighPct, AMBER, "High 10.1–13.9"),
                Triple(g.inRangePct, GREEN, "In range 3.9–10.0"),
                Triple(g.belowPct - g.veryLowPct, RED, "Low 3.0–3.8"),
                Triple(g.veryLowPct, DARKRED, "Very low <3.0"))
            var sy = btop
            val total = segs.sumOf { it.first }.coerceAtLeast(0.01)
            segs.forEachIndexed { i, (pct, col, label) ->
                val hh = (pct / total * bh).toFloat()
                if (hh > 0f) c.drawRect(bx, sy, bx + bw, sy + hh, p.fill(col))
                // Legend rows are evenly spaced so small or empty ranges never overlap.
                val ly = btop + 10f + i * (bh - 14f) / 4
                c.drawRect(bx + bw + 8f, ly - 7f, bx + bw + 15f, ly, p.fill(col))
                c.drawText("${f1(pct)}%", bx + bw + 19f, ly, p.text(8.6f, NAVY, bold = true))
                c.drawText(label, bx + bw + 19f, ly + 10f, p.text(7.3f, MUTED))
                sy += hh
            }
            c.drawRect(bx, btop, bx + bw, btop + bh, p.stroke(LINE, 0.8f))
            y = yy + 12f
            c.drawText("*International consensus targets for most adults with diabetes (Battelino et al., Diabetes Care 2019). Shown for reference only.",
                M, y, p.text(7.4f, MUTED))
            y += 8f

            // 24-hour glucose profile
            if (g.profile.size >= 6) {
                section("24-hour glucose profile (all days overlaid)")
                val left = M + 30f; val top = y + 4f; val w = W - M - left; val h = 190f
                val hi = maxOf(16.0, g.profile.maxOf { it.p95 } + 1); val lo = 2.0
                fun gx(hour: Double) = left + (hour / 24.0).toFloat() * w
                fun gy(v: Double) = top + h - ((v.coerceIn(lo, hi) - lo) / (hi - lo)).toFloat() * h
                c.drawRect(left, gy(10.0), left + w, gy(3.9), p.fill(Color.argb(30, 46, 160, 90)))
                listOf(3.0, 3.9, 10.0, 13.9).forEach { v ->
                    c.drawLine(left, gy(v), left + w, gy(v), p.stroke(if (v == 3.9 || v == 10.0) GREEN else LINE, 0.7f).apply { pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f) })
                    p.right(c, f1(v), left - 5f, gy(v) + 3f, p.text(7f, if (v == 3.9 || v == 10.0) GREEN else MUTED))
                }
                for (hh in 0..24 step 3) {
                    val x = gx(hh.toDouble()); c.drawLine(x, top + h, x, top + h + 3f, p.stroke(MUTED, 0.6f))
                    p.center(c, String.format(Locale.UK, "%02d:00", hh % 24), x, top + h + 12f, p.text(7.4f, MUTED))
                }
                fun band(lower: (HourBand) -> Double, upper: (HourBand) -> Double, colour: Int) {
                    val path = Path()
                    g.profile.forEachIndexed { i, b -> val x = gx(b.hour + 0.5); if (i == 0) path.moveTo(x, gy(upper(b))) else path.lineTo(x, gy(upper(b))) }
                    g.profile.reversed().forEach { b -> path.lineTo(gx(b.hour + 0.5), gy(lower(b))) }
                    path.close(); c.drawPath(path, p.fill(colour))
                }
                band({ it.p5 }, { it.p95 }, Color.argb(45, 30, 96, 200))
                band({ it.p25 }, { it.p75 }, Color.argb(95, 30, 96, 200))
                val med = Path(); g.profile.forEachIndexed { i, b -> val x = gx(b.hour + 0.5); if (i == 0) med.moveTo(x, gy(b.p50)) else med.lineTo(x, gy(b.p50)) }
                c.drawPath(med, p.stroke(NAVY, 2f))
                c.drawRect(left, top, left + w, top + h, p.stroke(LINE, 0.8f))
                c.drawText("mmol/L", M, top - 2f, p.text(7.4f, MUTED))
                y = top + h + 24f
                c.drawLine(M, y - 3f, M + 16f, y - 3f, p.stroke(NAVY, 2f)); c.drawText("Median", M + 20f, y, p.text(7.5f, MUTED))
                c.drawRect(M + 60f, y - 7f, M + 74f, y + 1f, p.fill(Color.argb(95, 30, 96, 200))); c.drawText("25–75th percentile", M + 78f, y, p.text(7.5f, MUTED))
                c.drawRect(M + 160f, y - 7f, M + 174f, y + 1f, p.fill(Color.argb(45, 30, 96, 200))); c.drawText("5–95th percentile", M + 178f, y, p.text(7.5f, MUTED))
                c.drawRect(M + 255f, y - 7f, M + 269f, y + 1f, p.fill(Color.argb(30, 46, 160, 90))); c.drawText("Target range 3.9–10.0", M + 273f, y, p.text(7.5f, MUTED))
                y += 8f
            }

            // Meals
            if (d.meals.isNotEmpty()) {
                section("Glucose around meals (largest rises)")
                val cols = floatArrayOf(M, M + 62f, M + 120f, M + 168f, M + 210f, M + 300f)
                if (y + 40f > H - 50f) startPage()
                c.drawRect(M, y, W - M, y + 16f, p.fill(NAVY))
                listOf("DATE", "MEAL", "KCAL", "CARBS", "MEAL → 2 H", "FOODS").forEachIndexed { i, s -> c.drawText(s, cols[i] + 6f, y + 11f, p.text(7.2f, Color.WHITE, bold = true)) }
                y += 16f
                d.meals.sortedByDescending { it.after - it.before }.take(14).forEachIndexed { i, m ->
                    if (y + 18f > H - 50f) { startPage(); section("Glucose around meals (continued)") }
                    if (i % 2 == 0) c.drawRect(M, y, W - M, y + 17f, p.fill(PANEL))
                    val rise = m.after - m.before
                    val t = p.text(7.8f, INK)
                    c.drawText(Dates.uk(m.day), cols[0] + 6f, y + 11.5f, t)
                    c.drawText(m.meal.lowercase().replaceFirstChar { it.uppercase() }, cols[1] + 6f, y + 11.5f, t)
                    c.drawText(f0(m.kcal), cols[2] + 6f, y + 11.5f, t)
                    c.drawText("${f0(m.carbs)} g", cols[3] + 6f, y + 11.5f, t)
                    c.drawText("${f1(m.before)} → ${f1(m.after)}", cols[4] + 6f, y + 11.5f, p.text(7.8f, NAVY, bold = true))
                    c.drawCircle(cols[4] + 82f, y + 8.5f, 3f, p.fill(if (rise >= 3) RED else if (rise >= 1.5) AMBER else GREEN))
                    c.drawText(p.fit(m.foods, W - M - cols[5] - 10f, p.text(7.4f, MUTED)), cols[5] + 6f, y + 11.5f, p.text(7.4f, MUTED))
                    y += 17f
                }
                y += 10f
                c.drawText("Reading at the meal and about 2 hours later. Dot: rise under 1.5 (green), 1.5–3 (amber), 3 or more mmol/L (red). For discussion only.",
                    M, y, p.text(7.4f, MUTED))
            }
        }
        return pageNo
    }

    /** Small paint helper so the drawing code stays readable. */
    private class Paints {
        fun text(size: Float, colour: Int, bold: Boolean = false, spacing: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; color = colour; letterSpacing = spacing
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        fun fill(colour: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour; style = Paint.Style.FILL }
        fun stroke(colour: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour; style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        fun right(c: Canvas, s: String, x: Float, y: Float, paint: Paint) = c.drawText(s, x - paint.measureText(s), y, paint)
        fun center(c: Canvas, s: String, x: Float, y: Float, paint: Paint) = c.drawText(s, x - paint.measureText(s) / 2, y, paint)
        fun fit(s: String, width: Float, paint: Paint): String {
            if (paint.measureText(s) <= width) return s
            var t = s
            while (t.isNotEmpty() && paint.measureText("$t…") > width) t = t.dropLast(1)
            return "$t…"
        }
    }
}
