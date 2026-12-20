package uk.matty77o.leanline.insights

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import uk.matty77o.leanline.engine.LemyStory
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Lemy's story as a tidy A4 PDF: one coloured section per page of the story. */
object StoryPdf {
    private const val W = 595; private const val H = 842; private const val M = 40f

    fun dir(ctx: Context) = File(ctx.filesDir, "reports/lemy").apply { mkdirs() }

    fun render(ctx: Context, s: LemyStory.Story): File {
        val doc = PdfDocument()
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
        var c: Canvas = page.canvas
        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 24f; typeface = Typeface.DEFAULT_BOLD; color = 0xFF1A1A1A.toInt() }
        val sub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f; color = 0xFF5E5E5E.toInt() }
        val kick = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = 0xCCFFFFFF.toInt(); letterSpacing = 0.08f }
        val head = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 16f; typeface = Typeface.DEFAULT_BOLD; color = 0xFFFFFFFF.toInt() }
        val stat = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 22f; typeface = Typeface.DEFAULT_BOLD; color = 0xFFFFFFFF.toInt() }
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = 0xFFFFFFFF.toInt() }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        fun layout(t: String, p: TextPaint, w: Int) = StaticLayout.Builder.obtain(t, 0, t.length, p, w).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
        fun draw(l: StaticLayout, x: Float, y: Float) { c.save(); c.translate(x, y); l.draw(c); c.restore() }

        var y = M
        draw(layout("🐆 ${s.title}", title, (W - 2 * M).toInt()), M, y); y += 34f
        draw(layout(s.subtitle + " · made " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm")), sub, (W - 2 * M).toInt()), M, y); y += 26f

        val inner = (W - 2 * M - 32).toInt()
        s.pages.filter { it.tone != LemyStory.Tone.OUTRO }.forEach { p ->
            val parts = buildList {
                add(layout("${p.emoji}  ${p.kicker.uppercase()}", kick, inner) to 4f)
                add(layout(p.headline, head, inner) to 6f)
                p.stat?.let { add(layout(it + (p.statLabel?.let { l -> "  $l" } ?: ""), stat, inner) to 6f) }
                if (p.body.isNotBlank()) add(layout(p.body, body, inner) to 4f)
                p.bullets.forEach { add(layout("✓  $it", body, inner) to 3f) }
            }
            val h = parts.sumOf { (l, gap) -> (l.height + gap).toDouble() }.toFloat() + 28f
            if (y + h > H - M) { doc.finishPage(page); pageNo++; page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create()); c = page.canvas; y = M }
            fill.color = toneColour(p.tone).toArgb()
            c.drawRoundRect(RectF(M, y, W - M, y + h), 14f, 14f, fill)
            var yy = y + 14f
            parts.forEach { (l, gap) -> draw(l, M + 16f, yy); yy += l.height + gap }
            y += h + 10f
        }
        val foot = "Made by Leanline from your own records. General guidance, not medical advice. Leanline never gives insulin or medication advice."
        if (y + 30 > H - M) { doc.finishPage(page); pageNo++; page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create()); c = page.canvas; y = M }
        draw(layout(foot, sub, (W - 2 * M).toInt()), M, y + 4f)
        doc.finishPage(page)
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HHmm"))
        val file = File(dir(ctx), "${s.title.replace("'", "")} ${s.subtitle.replace("–", "to").replace(Regex("[^A-Za-z0-9 ]"), "")} (made $stamp).pdf".replace(Regex(" +"), " "))
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /** Save (and open) the PDF, or hand it to the share sheet. */
    fun share(ctx: Context, s: LemyStory.Story, saveOnly: Boolean = false) {
        val f = runCatching { render(ctx, s) }.getOrElse { Toast.makeText(ctx, "Couldn't make the PDF", Toast.LENGTH_SHORT).show(); return }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = if (saveOnly) Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
        else Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, f.nameWithoutExtension)
        if (saveOnly) Toast.makeText(ctx, "Saved: ${f.name}", Toast.LENGTH_SHORT).show()
        runCatching { ctx.startActivity(Intent.createChooser(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), if (saveOnly) "Open PDF" else "Share")) }
    }
}
