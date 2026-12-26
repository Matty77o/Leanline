package uk.matty77o.leanline.insights

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.data.PersonalData
import uk.matty77o.leanline.engine.DayData
import uk.matty77o.leanline.engine.LemyStory
import uk.matty77o.leanline.engine.TodayRings
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Lemy's story as a letter to you: a personal note, your numbers at a glance, charts of your days (calories against
 * target, your focus nutrient, steps, sleep, weight and glucose where you have them), then what Lemy noticed and
 * what to try next, written as sentences rather than a list.
 */
object StoryPdf {
    private const val W = 595; private const val H = 842; private const val M = 44f
    private const val INK = 0xFF1E1A16.toInt(); private const val MUTED = 0xFF6F665C.toInt(); private const val LINE = 0xFFE9E2D8.toInt()
    private const val PANEL = 0xFFFBF7F1.toInt(); private const val AMBER = 0xFFFF9F2E.toInt(); private const val DEEP = 0xFFE0701E.toInt()
    private const val BLUE = 0xFF3D8BFD.toInt(); private const val GREEN = 0xFF2EB872.toInt(); private const val PURPLE = 0xFF8E6CEF.toInt()
    private const val PINK = 0xFFE5578F.toInt(); private const val TEAL = 0xFF1FB5B0.toInt()

    fun dir(ctx: Context) = File(ctx.filesDir, "reports/lemy").apply { mkdirs() }

    private fun f0(v: Double) = String.format(Locale.UK, "%,.0f", v)
    private fun f1(v: Double) = String.format(Locale.UK, "%.1f", v)
    private fun hm(h: Double) = uk.matty77o.leanline.engine.Hm.of(h)

    /** Which days the charts cover: the last week for daily stories, two weeks for the weekly one, the year for Wrapped. */
    private fun range(s: LemyStory.Story): Pair<Long, Long> {
        val t = Dates.today()
        return when (s.kind) {
            LemyStory.Kind.MORNING -> (t - 7) to (t - 1)
            LemyStory.Kind.EVENING -> (t - 6) to t
            LemyStory.Kind.WEEK -> (t - 7) to (t - 1)
            LemyStory.Kind.YEAR -> (t - 364) to t
        }
    }

    suspend fun render(ctx: Context, s: LemyStory.Story): File {
        val (from, to) = range(s)
        val days = runCatching { PersonalData.days(ctx, from, to) }.getOrDefault(emptyList())
        val name = ctx.getSharedPreferences("me", Context.MODE_PRIVATE).getString("name", "")?.trim()?.split(' ')?.firstOrNull().orEmpty()
        val focus = runCatching { uk.matty77o.leanline.ui.RingPrefs.focus(ctx) }.getOrNull()
        val focusTarget = ctx.getSharedPreferences("lemy", Context.MODE_PRIVATE).getFloat("focus_target", 0f).toDouble().takeIf { it > 0 }
        return withContext(Dispatchers.Default) { draw(ctx, s, days, name, focus, focusTarget) }
    }

    /** Draws pages into a PDF, or into pictures (for previews and tests) when [doc] is null. */
    private class Pen(val doc: PdfDocument?) {
        var n = 0
        var page: PdfDocument.Page? = null
        val bitmaps = mutableListOf<android.graphics.Bitmap>()
        lateinit var c: Canvas
        var y = M
        fun next() {
            if (doc != null) { page?.let { doc.finishPage(it) }; n++; page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, n).create()); c = page!!.canvas }
            else { n++; val b = android.graphics.Bitmap.createBitmap(W * 2, H * 2, android.graphics.Bitmap.Config.ARGB_8888); bitmaps += b
                c = Canvas(b); c.drawColor(0xFFFFFFFF.toInt()); c.scale(2f, 2f) }
            y = M
        }
        fun finish() { if (doc != null) page?.let { doc.finishPage(it) } }
        fun room(h: Float) { if (y + h > H - 56f) { footer(); next() } }
        fun footer() {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 7.5f; color = MUTED }
            c.drawText("Made by Leanline from your own records. General guidance, not medical advice.", M, H - 26f, p)
            c.drawText("Page $n", W - M - p.measureText("Page $n"), H - 26f, p)
        }
    }

    private fun tp(size: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT }
    private fun layout(t: String, p: TextPaint, w: Float) = StaticLayout.Builder.obtain(t, 0, t.length, p, w.toInt())
        .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(3f, 1f).build()
    private fun Pen.text(t: String, p: TextPaint, x: Float = M, w: Float = W - 2 * M, after: Float = 6f): Float {
        val l = layout(t, p, w); room(l.height.toFloat()); c.save(); c.translate(x, y); l.draw(c); c.restore(); y += l.height + after; return l.height.toFloat()
    }

    private fun draw(ctx: Context, s: LemyStory.Story, days: List<DayData>, name: String, focus: TodayRings.Metric?, focusTarget: Double?): File {
        val doc = PdfDocument()
        val pen = Pen(doc); pen.next()
        paint(pen, s, days, name, focus, focusTarget)
        pen.finish()
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HHmm"))
        val file = File(dir(ctx), "${s.title.replace("'", "")} ${s.subtitle.replace("–", "to").replace(Regex("[^A-Za-z0-9 ]"), "")} (made $stamp).pdf".replace(Regex(" +"), " "))
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /** The same pages as pictures (2× scale), for previews and tests. */
    fun preview(s: LemyStory.Story, days: List<DayData>, name: String, focus: TodayRings.Metric?, focusTarget: Double? = null): List<android.graphics.Bitmap> {
        val pen = Pen(null); pen.next(); paint(pen, s, days, name, focus, focusTarget); return pen.bitmaps
    }

    private fun paint(pen: Pen, s: LemyStory.Story, days: List<DayData>, name: String, focus: TodayRings.Metric?, focusTarget: Double?) {
        val c = { pen.c }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val logged = days.filter { it.kcal != null }

        // ---------- Cover band ----------
        fill.shader = LinearGradient(0f, 0f, W.toFloat(), 150f, AMBER, DEEP, Shader.TileMode.CLAMP)
        c().drawRect(0f, 0f, W.toFloat(), 150f, fill); fill.shader = null
        drawLemy(c(), W - M - 56f, 80f, 78f)
        c().drawText("A NOTE FROM LEMY", M, 50f, tp(9f, 0xE6FFFFFF.toInt(), true).apply { letterSpacing = 0.12f })
        c().drawText(s.title, M, 84f, tp(26f, 0xFFFFFFFF.toInt(), true))
        c().drawText(s.subtitle, M, 106f, tp(12f, 0xF2FFFFFF.toInt()))
        c().drawText("Made " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)), M, 126f, tp(9f, 0xCCFFFFFF.toInt()))
        pen.y = 176f

        // ---------- The letter ----------
        val pages = s.pages.filter { it.tone != LemyStory.Tone.OUTRO }
        val intro = pages.firstOrNull()
        pen.text("Hi${if (name.isNotBlank()) " $name" else ""},", tp(15f, INK, true), after = 8f)
        // The first page's headline is a title ("${uk.matty77o.leanline.lemy.LemyName.value}'s week, Sam"), so the letter opens with its words instead.
        val opening = intro?.body?.takeIf { it.isNotBlank() }.orEmpty()
        if (opening.isNotBlank()) pen.text(opening, tp(11.5f, INK), after = 10f)
        pen.text(summarySentence(s, logged, days, focus), tp(11.5f, INK), after = 16f)

        // ---------- At a glance ----------
        tiles(pen, glance(logged, days, focus))

        // ---------- Charts ----------
        val year = s.kind == LemyStory.Kind.YEAR
        val series = if (year) monthly(days) else days.map { it to LocalDate.ofEpochDay(it.day).dayOfWeek.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() } }
        if (logged.isNotEmpty()) {
            section(pen, "Your calories", caloriesCaption(logged))
            bars(pen, series.map { (d, l) -> l to d.kcal }, BLUE, target = logged.mapNotNull { it.targetKcal }.lastOrNull(), unit = "kcal")
        }
        if (focus != null && TodayRings.foodValue(focus, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0) != null && logged.isNotEmpty()) {
            val avg = logged.mapNotNull { it.amount(focus.name) }.average()
            section(pen, "Your ${focus.label.lowercase()}", "You're focusing on ${focus.label.lowercase()}. You averaged ${TodayRings.foodText(focus, avg)} a day on the days you logged.")
            bars(pen, series.map { (d, l) -> l to d.kcal?.let { d.amount(focus.name) } }, PINK, target = focusTarget?.takeIf { it > 0 }, unit = "g",
                overIsBad = focus.kind == TodayRings.Kind.LIMIT)
        }
        val stepDays = days.filter { (it.steps ?: 0) > 0 }
        if (stepDays.isNotEmpty()) {
            val best = stepDays.maxBy { it.steps!! }
            section(pen, "Your steps", "You averaged ${f0(stepDays.map { it.steps!!.toDouble() }.average())} steps a day. Your best was ${f0(best.steps!!.toDouble())} on ${LocalDate.ofEpochDay(best.day).format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK))}.")
            bars(pen, series.map { (d, l) -> l to d.steps?.toDouble() }, GREEN, target = 10000.0, unit = "steps")
        }
        val sleepDays = days.filter { it.sleepH != null }
        if (sleepDays.size >= 2) {
            val avg = sleepDays.map { it.sleepH!! }.average()
            section(pen, "Your sleep", "You slept ${hm(avg)} a night on average. " +
                (if (avg < 7) "That's under the 7 hours most adults need, which can make you hungrier the next day." else "That's in the healthy 7 to 9 hour range. Nice."))
            bars(pen, series.map { (d, l) -> l to d.sleepH }, PURPLE, target = 7.0, unit = "h")
        }
        val weights = days.filter { it.weightKg != null }
        if (weights.size >= 2) {
            val ch = weights.last().weightKg!! - weights.first().weightKg!!
            section(pen, "Your weight", "Your weigh-ins went from ${f1(weights.first().weightKg!!)} kg to ${f1(weights.last().weightKg!!)} kg (" +
                (if (ch <= 0) "down ${f1(-ch)} kg" else "up ${f1(ch)} kg") + "). Day-to-day changes are mostly water, so the trend matters more than any one day.")
            line(pen, weights.map { it.day to it.weightKg!! }, from = days.first().day, to = days.last().day, colour = TEAL)
        }
        val tir = days.filter { it.tirPct != null }
        if (tir.isNotEmpty()) {
            val avg = tir.map { it.tirPct!! }.average()
            section(pen, "Your glucose", "On average you were in range (3.9 to 10.0) ${f0(avg)}% of the time. Many diabetes teams aim for 70% or more.")
            bars(pen, series.map { (d, l) -> l to d.tirPct }, TEAL, target = 70.0, unit = "%", max = 100.0)
        }

        // ---------- What I noticed ----------
        val rest = pages.drop(1)
        if (rest.isNotEmpty()) {
            pen.room(60f); pen.y += 6f
            pen.text("What I noticed", tp(16f, INK, true), after = 8f)
            rest.forEach { p ->
                val para = buildString {
                    append(p.headline.trimEnd('.', '!')).append(". ")
                    // The stat usually repeats a number already in the headline; only add it when it's new.
                    if (p.stat != null && !p.headline.any { it.isDigit() }) append("${p.stat}${p.statLabel?.let { " $it" } ?: ""}. ")
                    if (p.body.isNotBlank()) append(p.body.trim()).append(' ')
                    // Turn any list into a sentence.
                    if (p.bullets.isNotEmpty()) append(sentenceOf(p.bullets))
                }.trim()
                pen.room(40f)
                val l = layout(para, tp(11f, INK), W - 2 * M - 18f)
                pen.room(l.height.toFloat())
                fill.color = AMBER; c().drawRoundRect(RectF(M, pen.y + 2f, M + 4f, pen.y + l.height - 2f), 2f, 2f, fill)
                c().save(); c().translate(M + 16f, pen.y); l.draw(c()); c().restore()
                pen.y += l.height + 12f
            }
        }

        // ---------- Sign-off ----------
        pen.room(70f); pen.y += 6f
        pen.text(closing(s), tp(11.5f, INK), after = 10f)
        pen.text("${uk.matty77o.leanline.lemy.LemyName.value}", tp(16f, DEEP, true), after = 2f)
        pen.text("Your Leanline leopard", tp(9f, MUTED))
        pen.footer()
    }

    // ---------- words ----------
    private fun sentenceOf(items: List<String>): String {
        val t = items.map { it.trim().trimEnd('.').replaceFirstChar { c -> c.lowercase() } }
        val joined = if (t.size == 1) t[0] else t.dropLast(1).joinToString(", ") + " and " + t.last()
        return joined.replaceFirstChar { it.uppercase() } + "."
    }

    private fun summarySentence(s: LemyStory.Story, logged: List<DayData>, days: List<DayData>, focus: TodayRings.Metric?): String {
        if (logged.isEmpty()) return "There isn't much logged for this stretch yet, so this one's short. Log a few days and next time I'll have charts and patterns for you."
        val period = when (s.kind) { LemyStory.Kind.YEAR -> "this year"; LemyStory.Kind.WEEK -> "last week"; else -> "the last few days" }
        val avg = logged.mapNotNull { it.kcal }.average()
        val target = logged.mapNotNull { it.targetKcal }.lastOrNull()
        val vs = target?.let { if (avg <= it) "under your ${f0(it)} kcal target" else "${f0(avg - it)} kcal a day over your target" }
        return "Over $period you logged ${logged.size} of ${days.size} days and averaged ${f0(avg)} kcal a day" + (vs?.let { ", $it" } ?: "") +
            ". Below are your days in pictures, then what stood out to me."
    }

    private fun caloriesCaption(logged: List<DayData>): String {
        val target = logged.mapNotNull { it.targetKcal }.lastOrNull()
        val within = target?.let { t -> logged.count { (it.kcal ?: 0.0) <= t } }
        return "Each bar is a day you logged" + (target?.let { "; the line is your ${f0(it)} kcal target" } ?: "") + "." +
            (within?.let { " You were on or under it on $it of ${logged.size} days." } ?: "")
    }

    private fun closing(s: LemyStory.Story) = when (s.kind) {
        LemyStory.Kind.MORNING -> "Have a good day. I'll be around if you need a nudge."
        LemyStory.Kind.EVENING -> "That's today wrapped up. Get some proper sleep and we'll go again tomorrow."
        LemyStory.Kind.WEEK -> "Small changes add up week by week. Pick one thing from above for the week ahead and I'll keep an eye on it with you."
        LemyStory.Kind.YEAR -> "What a year. Thanks for letting me tag along. Here's to the next one."
    }

    private fun glance(logged: List<DayData>, days: List<DayData>, focus: TodayRings.Metric?): List<Triple<String, String, Int>> = buildList {
        if (logged.isNotEmpty()) add(Triple(f0(logged.mapNotNull { it.kcal }.average()), "kcal a day", BLUE))
        if (focus != null && TodayRings.foodValue(focus, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0) != null && logged.isNotEmpty())
            add(Triple(f0(logged.mapNotNull { it.amount(focus.name) }.average()) + " g", focus.label.lowercase() + " a day", PINK))
        days.mapNotNull { it.steps?.takeIf { s -> s > 0 } }.takeIf { it.isNotEmpty() }?.let { add(Triple(f0(it.average()), "steps a day", GREEN)) }
        days.mapNotNull { it.sleepH }.takeIf { it.isNotEmpty() }?.let { add(Triple(hm(it.average()), "sleep a night", PURPLE)) }
        add(Triple("${logged.size}/${days.size}", "days logged", AMBER))
    }.take(4)

    // ---------- drawing ----------
    private fun tiles(pen: Pen, items: List<Triple<String, String, Int>>) {
        if (items.isEmpty()) return
        pen.room(70f)
        val gap = 10f; val w = (W - 2 * M - gap * (items.size - 1)) / items.size
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        items.forEachIndexed { i, (v, l, col) ->
            val x = M + i * (w + gap)
            fill.color = PANEL; pen.c.drawRoundRect(RectF(x, pen.y, x + w, pen.y + 62f), 12f, 12f, fill)
            fill.color = col; pen.c.drawRoundRect(RectF(x + 12f, pen.y + 12f, x + 30f, pen.y + 15f), 2f, 2f, fill)
            val vp = tp(17f, INK, true); while (vp.measureText(v) > w - 24f && vp.textSize > 10f) vp.textSize -= 0.5f
            pen.c.drawText(v, x + 12f, pen.y + 37f, vp)
            pen.c.drawText(l, x + 12f, pen.y + 52f, tp(8.5f, MUTED))
        }
        pen.y += 80f
    }

    private fun section(pen: Pen, title: String, caption: String) {
        pen.room(170f); pen.y += 4f
        pen.text(title, tp(14f, INK, true), after = 3f)
        pen.text(caption, tp(10f, MUTED), after = 8f)
    }

    private fun bars(pen: Pen, values: List<Pair<String, Double?>>, colour: Int, target: Double? = null, unit: String, max: Double? = null, overIsBad: Boolean = unit == "kcal") {
        val h = 110f; pen.room(h + 26f)
        val c = pen.c; val top = pen.y; val bottom = top + h; val left = M + 30f; val right = W - M.toFloat()
        val present = values.mapNotNull { it.second }
        val hi = max ?: (listOfNotNull(present.maxOrNull(), target).maxOrNull() ?: 1.0) * 1.12
        val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LINE; strokeWidth = 1f }
        val small = tp(7.5f, MUTED)
        for (k in 0..2) { val v = hi * k / 2; val yy = bottom - (v / hi * h).toFloat(); c.drawLine(left, yy, right, yy, axis)
            val lab = if (v >= 1000) f0(v / 1000) + "k" else f0(v); c.drawText(lab, M, yy + 3f, small) }
        val n = values.size.coerceAtLeast(1); val slot = (right - left) / n; val bw = (slot * 0.62f).coerceAtMost(28f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val every = if (n > 16) (n + 11) / 12 else 1
        values.forEachIndexed { i, (label, v) ->
            val cx = left + slot * i + slot / 2
            if (v != null && v > 0) {
                val bh = (v / hi * h).toFloat().coerceAtLeast(2f)
                fill.color = if (target != null && overIsBad && v > target) DEEP else colour
                c.drawRoundRect(RectF(cx - bw / 2, bottom - bh, cx + bw / 2, bottom), 4f, 4f, fill)
            } else {
                fill.color = LINE; c.drawCircle(cx, bottom - 3f, 2f, fill)
            }
            if (i % every == 0) c.drawText(label, cx - small.measureText(label) / 2, bottom + 11f, small)
        }
        target?.let { t -> if (t <= hi) {
            val yy = bottom - (t / hi * h).toFloat()
            val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; strokeWidth = 1.2f; style = Paint.Style.STROKE
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(5f, 4f), 0f) }
            c.drawLine(left, yy, right, yy, dash)
            val lab = "target " + (if (t >= 1000) f0(t) else if (unit == "h") hm(t) else f0(t)) + if (unit == "%") "%" else ""
            c.drawText(lab, right - small.measureText(lab), yy - 3f, small)
        } }
        pen.y = bottom + 24f
    }

    private fun line(pen: Pen, pts: List<Pair<Long, Double>>, from: Long, to: Long, colour: Int) {
        val h = 100f; pen.room(h + 26f)
        val c = pen.c; val top = pen.y; val bottom = top + h; val left = M + 30f; val right = W - M.toFloat()
        val lo = pts.minOf { it.second } - 0.5; val hi = pts.maxOf { it.second } + 0.5
        val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LINE; strokeWidth = 1f }
        val small = tp(7.5f, MUTED)
        for (k in 0..2) { val v = lo + (hi - lo) * k / 2; val yy = bottom - ((v - lo) / (hi - lo) * h).toFloat(); c.drawLine(left, yy, right, yy, axis); c.drawText(f1(v), M, yy + 3f, small) }
        fun x(d: Long) = left + (right - left) * ((d - from).toFloat() / (to - from).coerceAtLeast(1))
        fun y(v: Double) = bottom - ((v - lo) / (hi - lo) * h).toFloat()
        val path = Path(); pts.forEachIndexed { i, (d, v) -> if (i == 0) path.moveTo(x(d), y(v)) else path.lineTo(x(d), y(v)) }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour; strokeWidth = 2.4f; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND })
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour }
        pts.forEach { (d, v) -> c.drawCircle(x(d), y(v), 2.8f, dot) }
        val fmt = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
        c.drawText(LocalDate.ofEpochDay(from).format(fmt), left, bottom + 11f, small)
        LocalDate.ofEpochDay(to).format(fmt).let { c.drawText(it, right - small.measureText(it), bottom + 11f, small) }
        pen.y = bottom + 24f
    }

    /** Months for the yearly story: averages of the logged days in each. */
    private fun monthly(days: List<DayData>): List<Pair<DayData, String>> =
        days.groupBy { LocalDate.ofEpochDay(it.day).withDayOfMonth(1) }.toSortedMap().map { (m, l) ->
            val lg = l.filter { it.kcal != null }
            fun avg(f: (DayData) -> Double?) = l.mapNotNull(f).takeIf { it.isNotEmpty() }?.average()
            DayData(m.toEpochDay(), lg.mapNotNull { it.kcal }.takeIf { it.isNotEmpty() }?.average(),
                carbs = lg.map { it.carbs }.averageOr0(), sugars = lg.map { it.sugars }.averageOr0(), fat = lg.map { it.fat }.averageOr0(),
                satFat = lg.map { it.satFat }.averageOr0(), salt = lg.map { it.salt }.averageOr0(), protein = lg.map { it.protein }.averageOr0(),
                fibre = lg.map { it.fibre }.averageOr0(), steps = avg { it.steps?.toDouble() }?.toInt(), sleepH = avg { it.sleepH },
                tirPct = avg { it.tirPct }, targetKcal = lg.mapNotNull { it.targetKcal }.lastOrNull()) to m.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
        }
    private fun List<Double>.averageOr0() = if (isEmpty()) 0.0 else average()

    /** A simple Lemy face for the cover: round head, ears, spots, eyes and a smile. */
    private fun drawLemy(c: Canvas, cx: Float, cy: Float, size: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = size / 2
        p.color = 0xFFFFD08A.toInt(); c.drawCircle(cx - r * 0.7f, cy - r * 0.75f, r * 0.32f, p); c.drawCircle(cx + r * 0.7f, cy - r * 0.75f, r * 0.32f, p)
        p.color = 0xFFFFC066.toInt(); c.drawCircle(cx, cy, r, p)
        p.color = 0xFFFFF1DC.toInt(); c.drawOval(RectF(cx - r * 0.55f, cy + r * 0.05f, cx + r * 0.55f, cy + r * 0.8f), p)
        p.color = 0xFF8A5A2B.toInt()
        listOf(-0.6f to -0.35f, 0.62f to -0.3f, -0.15f to -0.7f, 0.25f to -0.75f, -0.8f to 0.15f, 0.82f to 0.2f).forEach { (dx, dy) -> c.drawCircle(cx + r * dx, cy + r * dy, r * 0.07f, p) }
        p.color = INK; c.drawCircle(cx - r * 0.32f, cy - r * 0.1f, r * 0.1f, p); c.drawCircle(cx + r * 0.32f, cy - r * 0.1f, r * 0.1f, p)
        p.color = 0xFF4A2C17.toInt(); c.drawOval(RectF(cx - r * 0.13f, cy + r * 0.18f, cx + r * 0.13f, cy + r * 0.32f), p)
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.06f; p.strokeCap = Paint.Cap.ROUND
        c.drawArc(RectF(cx - r * 0.28f, cy + r * 0.2f, cx + r * 0.28f, cy + r * 0.58f), 20f, 140f, false, p)
    }

    /** Save (and open) the PDF, or hand it to the share sheet. Built in the background: a year of data takes a moment. */
    fun share(ctx: Context, s: LemyStory.Story, saveOnly: Boolean = false) {
        Toast.makeText(ctx, "Making your PDF…", Toast.LENGTH_SHORT).show()
        CoroutineScope(Dispatchers.Main).launch {
            val f = runCatching { withContext(Dispatchers.IO) { render(ctx, s) } }.getOrElse { Toast.makeText(ctx, "Couldn't make the PDF", Toast.LENGTH_SHORT).show(); return@launch }
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
            val i = if (saveOnly) Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
            else Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, f.nameWithoutExtension)
            if (saveOnly) Toast.makeText(ctx, "Saved: ${f.name}", Toast.LENGTH_SHORT).show()
            runCatching { ctx.startActivity(Intent.createChooser(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), if (saveOnly) "Open PDF" else "Share")) }
        }
    }
}
