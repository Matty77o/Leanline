package uk.matty77o.leanline.plan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import uk.matty77o.leanline.engine.PlanParse

/** Turns a meal plan or shopping list file into plain text, on the phone. PDFs are read page by page with on-device text recognition. */
object PlanImport {
    fun text(ctx: Context, uri: Uri): String {
        val type = ctx.contentResolver.getType(uri).orEmpty()
        val name = uri.lastPathSegment.orEmpty().lowercase()
        return when {
            type == "application/pdf" || name.endsWith(".pdf") -> pdfText(ctx, uri)
            else -> {
                val raw = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
                when {
                    type.contains("html") || name.endsWith(".html") || name.endsWith(".htm") || raw.trimStart().startsWith("<") -> PlanParse.htmlToText(raw)
                    type.contains("csv") || type.contains("comma") || name.endsWith(".csv") -> PlanParse.csvToText(raw)
                    else -> raw
                }
            }
        }
    }

    /** Text from a screenshot or photo (an order, a receipt), read on the phone. Rows keep their order; cells are tab-separated. */
    fun imageText(ctx: Context, uri: Uri): String {
        val recogniser = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val result = runCatching { Tasks.await(recogniser.process(InputImage.fromFilePath(ctx, uri))) }.getOrNull()
        recogniser.close()
        val lines = result?.textBlocks?.flatMap { it.lines }.orEmpty()
        if (lines.isEmpty()) return ""
        val h = lines.mapNotNull { it.boundingBox?.height() }.average().takeIf { !it.isNaN() }?.toInt()?.coerceAtLeast(8) ?: 30
        val out = StringBuilder(); var lastRow = Int.MIN_VALUE
        lines.sortedWith(compareBy({ (it.boundingBox?.centerY() ?: 0) / h }, { it.boundingBox?.left ?: 0 })).forEach { l ->
            val row = (l.boundingBox?.centerY() ?: 0) / h
            if (lastRow != Int.MIN_VALUE) out.append(if (row != lastRow) '\n' else '\t')
            out.append(l.text); lastRow = row
        }
        return out.toString()
    }

    private fun pdfText(ctx: Context, uri: Uri): String {
        val pfd = ctx.contentResolver.openFileDescriptor(uri, "r") ?: return ""
        val recogniser = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val out = StringBuilder()
        pfd.use {
            PdfRenderer(it).use { pdf ->
                for (i in 0 until minOf(pdf.pageCount, 10)) {
                    pdf.openPage(i).use { page ->
                        val scale = 2
                        val bmp = Bitmap.createBitmap(page.width * scale, page.height * scale, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val result = runCatching { Tasks.await(recogniser.process(InputImage.fromBitmap(bmp, 0))) }.getOrNull()
                        // Lines in reading order: top to bottom, then left to right, so table rows stay together.
                        val lines = result?.textBlocks?.flatMap { b -> b.lines }.orEmpty()
                            .sortedWith(compareBy({ ((it.boundingBox?.centerY() ?: 0) / 18) }, { it.boundingBox?.left ?: 0 }))
                        var lastRow = Int.MIN_VALUE
                        lines.forEach { l ->
                            val row = (l.boundingBox?.centerY() ?: 0) / 18
                            if (row != lastRow && lastRow != Int.MIN_VALUE) out.append('\n') else if (lastRow != Int.MIN_VALUE) out.append('\t')
                            out.append(l.text); lastRow = row
                        }
                        out.append('\n')
                        bmp.recycle()
                    }
                }
            }
        }
        recogniser.close()
        return out.toString()
    }
}
