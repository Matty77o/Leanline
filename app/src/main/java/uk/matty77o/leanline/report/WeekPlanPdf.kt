package uk.matty77o.leanline.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import uk.matty77o.leanline.data.WeekPlanStore
import uk.matty77o.leanline.data.WeekPlanner
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The weekly meal plan as an A4 PDF: the week at a glance, each recipe, then the shopping list. */
object WeekPlanPdf {
    private const val W = 595; private const val H = 842; private const val M = 40f
    private val INK = Color.rgb(20, 24, 31); private val MUTED = Color.rgb(100, 108, 120)
    private val ACCENT = Color.rgb(46, 125, 246); private val LINE = Color.rgb(222, 226, 233); private val TINT = Color.rgb(240, 245, 255)
    val LABEL = mapOf("breakfast" to "Breakfast", "lunch" to "Lunch", "dinner" to "Dinner", "snack" to "Snack")

    internal fun tp(size: Float, color: Int = INK, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL) }

    private class Pen(val start: (Int) -> Canvas, val end: () -> Unit) {
        var n = 0; var canvas: Canvas? = null; var y = 0f
        val c: Canvas get() = canvas!!
        fun newPage() {
            if (canvas != null) finishPage()
            n++; canvas = start(n); y = M
        }
        fun finishPage() { c.drawText("Leanline · page $n", M, H - 22f, tp(8f, MUTED)); end() }
        fun need(h: Float) { if (canvas == null || y + h > H - 48) newPage() }
        fun layout(text: String, paint: TextPaint, width: Float) =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        /** Writes wrapped text at x and moves down. */
        fun text(text: String, paint: TextPaint, x: Float = M, width: Float = W - M - x, gap: Float = 3f) {
            val l = layout(text, paint, width); need(l.height.toFloat())
            c.save(); c.translate(x, y); l.draw(c); c.restore(); y += l.height + gap
        }
        fun finish() { if (canvas != null) finishPage(); canvas = null }
    }

    private val dayFmt = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.UK)

    const val PAGE_W = W; const val PAGE_H = H

    fun write(ctx: Context, plan: WeekPlanStore.Plan, shopping: List<Pair<String, String>>, kit: uk.matty77o.leanline.engine.Kitchen.Kit = uk.matty77o.leanline.engine.Kitchen.Kit()): File {
        val doc = PdfDocument()
        var page: PdfDocument.Page? = null
        render(plan, shopping, kit, { n -> doc.startPage(PdfDocument.PageInfo.Builder(W, H, n).create()).also { page = it }.canvas }, { doc.finishPage(page) })
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        val f = File(dir, "Meal plan week of ${LocalDate.ofEpochDay(plan.monday)}.pdf")
        f.outputStream().use { doc.writeTo(it) }; doc.close()
        return f
    }

    /** Draws the plan page by page (the PDF, or pictures in tests). Returns the number of pages. */
    fun render(plan: WeekPlanStore.Plan, shopping: List<Pair<String, String>>, kit: uk.matty77o.leanline.engine.Kitchen.Kit, startPage: (Int) -> Canvas, endPage: () -> Unit): Int {
        val pen = Pen(startPage, endPage)
        val monday = LocalDate.ofEpochDay(plan.monday)
        pen.newPage()
        pen.text("Meal plan", tp(24f, bold = true), gap = 2f)
        pen.text("Week of ${monday.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK))} · ${plan.cuisines.joinToString(", ")}" +
            (if (plan.split) " · lunches: one each" else ""), tp(10f, MUTED), gap = 14f)

        if (plan.note.isNotBlank()) pen.text(plan.note, tp(9f, ACCENT), gap = 10f)
        // The week at a glance: one box per day.
        val boxW = (W - 2 * M - 12) / 2
        plan.days.chunked(2).forEach { pair ->
            val h = 26f + pair.maxOf { d -> d.meals.values.sumOf { it.size } + (if (d.portions.any { it.value != 1.0 }) 1 else 0) } * 15f + 18f
            pen.need(h)
            val top = pen.y
            pair.forEachIndexed { col, d ->
                val x = M + col * (boxW + 12)
                pen.c.drawRoundRect(RectF(x, top, x + boxW, top + h), 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TINT })
                pen.c.drawText(LocalDate.ofEpochDay(d.epochDay).format(dayFmt), x + 10, top + 18, tp(11f, ACCENT, true))
                var yy = top + 34
                listOf("breakfast", "lunch", "dinner", "snack").forEach { k -> d.meals[k].orEmpty().forEach { sv -> val r = sv.recipe
                    pen.c.drawText(sv.person?.let { ellipsize(it, tp(8.5f), 50f) } ?: LABEL.getValue(k), x + 10, yy, tp(8.5f, if (sv.person != null) ACCENT else MUTED))
                    val k2 = "${Math.round(r.perPortion.kcal)} kcal"
                    pen.c.drawText(ellipsize(r.name, tp(9f), boxW - 62 - 10 - tp(8.5f).measureText(k2) - 8), x + 62, yy, tp(9f))
                    pen.c.drawText(k2, x + boxW - 10 - tp(8.5f, MUTED).measureText(k2), yy, tp(8.5f, MUTED))
                    yy += 15
                } }
                if (d.portions.any { it.value != 1.0 }) {
                    pen.c.drawText(ellipsize("Portions: " + d.portions.entries.joinToString(" · ") { "${it.key} ${WeekPlanner.portionText(it.value)}" }, tp(8.5f, ACCENT), boxW - 20), x + 10, yy, tp(8.5f, ACCENT))
                }
                val dayText = if (plan.split || d.portions.isNotEmpty()) "Day: " + plan.people.joinToString(" · ") { "$it ${Math.round(plan.kcalFor(d, it))}" } + " kcal"
                    else "Day: ${Math.round(plan.kcalFor(d, null))} kcal (one portion of each)"
                pen.c.drawText(ellipsize(dayText, tp(8.5f, INK, true), boxW - 20), x + 10, top + h - 10, tp(8.5f, INK, true))
            }
            pen.y = top + h + 10
        }
        pen.text("Calories are worked out from UK food data (CoFID 2021), with each person's portions; herbs, spices and stock aren't counted.", tp(8f, MUTED))

        // Recipes, once each.
        pen.newPage()
        pen.text("Recipes", tp(20f, bold = true), gap = 2f)
        if (!kit.isEmpty) pen.text("Written for your kitchen: ${kit.describe()}.", tp(9f, MUTED), gap = 10f)
        plan.days.flatMap { d -> listOf("breakfast", "lunch", "dinner", "snack").flatMap { d.meals[it].orEmpty().map { sv -> sv.recipe } } }.distinctBy { it.name }.forEach { r ->
            pen.need(90f)
            pen.c.drawLine(M, pen.y, W - M, pen.y, Paint().apply { color = LINE; strokeWidth = 1f }); pen.y += 10
            pen.text(r.name, tp(13f, bold = true), gap = 1f)
            val p = r.perPortion
            pen.text("${r.cuisine} · ${r.minutes} min · serves ${r.portions}" + (if (r.ai) " · AI idea" else "") +
                " · per portion ${Math.round(p.kcal)} kcal, ${Math.round(p.protein)} g protein, ${Math.round(p.carbs)} g carbs, ${Math.round(p.fat)} g fat", tp(8.5f, MUTED), gap = 6f)
            pen.text(r.ingredients.joinToString("   •   ") { "${it.shop} ${Math.round(it.grams)} g" } +
                if (r.extras.isNotEmpty()) "   •   Plus: " + r.extras.joinToString(", ") else "", tp(9.5f), gap = 6f)
            r.steps.forEachIndexed { i, s -> pen.text("${i + 1}.  ${uk.matty77o.leanline.engine.Kitchen.adapt(s, kit)}", tp(9.5f), x = M + 8, gap = 2f) }
            pen.y += 10
        }

        // Shopping list.
        pen.newPage()
        pen.text("Shopping list", tp(20f, bold = true), gap = 4f)
        if (shopping.isEmpty()) pen.text("Nothing to buy: you've already got everything (or it was ticked off).", tp(10f, MUTED))
        else {
            pen.text("Only what you still need, after checking What have I got.", tp(9f, MUTED), gap = 10f)
            shopping.sortedBy { it.first.lowercase() }.forEach { (n, a) ->
                pen.need(18f)
                pen.c.drawRect(RectF(M, pen.y + 2, M + 9, pen.y + 11), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MUTED; style = Paint.Style.STROKE; strokeWidth = 1f })
                pen.text("$n  ·  $a", tp(10.5f), x = M + 18, gap = 5f)
            }
        }
        val pages = pen.n
        pen.finish()
        return pages
    }

    private fun ellipsize(s: String, p: TextPaint, w: Float): String {
        if (p.measureText(s) <= w) return s
        var t = s
        while (t.isNotEmpty() && p.measureText("$t…") > w) t = t.dropLast(1)
        return t.trimEnd() + "…"
    }
}
