package com.kimera.craft.formats.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Dalla scansione al testo modificabile: OCR di ogni pagina e ricostruzione dei paragrafi. */
object ScanOcr {

    /** Righe di una pagina → paragrafi (una riga per paragrafo, come il formato dei documenti). */
    fun linesToParagraphs(lines: List<TextLine>): List<String> {
        val sorted = lines.filter { it.text.isNotBlank() }.sortedWith(compareBy({ it.box.top }, { it.box.left }))
        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()
        var prev: TextLine? = null
        for (l in sorted) {
            val p = prev
            val newParagraph = p != null && (l.box.top - p.box.bottom) > p.box.height * 0.9f
            if (newParagraph && current.isNotEmpty()) {
                paragraphs += current.toString().trim(); current.clear()
            }
            if (current.isNotEmpty()) {
                // parola spezzata a fine riga con il trattino: si ricongiunge
                if (current.endsWith("-")) current.setLength(current.length - 1) else current.append(' ')
            }
            current.append(l.text.trim())
            prev = l
        }
        if (current.isNotEmpty()) paragraphs += current.toString().trim()
        return paragraphs
    }

    /** OCR di tutto il PDF; [onPage] riceve (pagina corrente, totale). */
    suspend fun pdfToMarkup(file: File, onPage: (Int, Int) -> Unit = { _, _ -> }): String {
        val out = mutableListOf<String>()
        withContext(Dispatchers.IO) {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { r ->
                    for (i in 0 until r.pageCount) {
                        onPage(i + 1, r.pageCount)
                        val bmp = r.openPage(i).use { page ->
                            val w = 2000
                            val h = (w.toFloat() * page.height / page.width).toInt().coerceIn(16, 6000)
                            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                                it.eraseColor(Color.WHITE)
                                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        }
                        try {
                            out += linesToParagraphs(PdfTextLines.fromImage(bmp))
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
            }
        }
        return out.joinToString("\n")
    }
}
