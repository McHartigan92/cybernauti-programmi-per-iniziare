package com.kimera.craft.formats.pdf

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max

/**
 * Una riga di testo su una pagina, in coordinate normalizzate 0..1 della pagina visualizzata
 * (come i [Mark]). [size] è la dimensione del carattere come frazione della larghezza pagina.
 */
data class TextLine(val text: String, val box: Rect, val baseline: Float, val size: Float, val fromOcr: Boolean = false)

object PdfTextLines {

    private class Word(val text: String, val x: Float, val right: Float, val baseline: Float, val size: Float)

    /** Righe del livello di testo del PDF (vuoto per le scansioni senza testo). */
    fun fromTextLayer(doc: PDDocument, pageIndex: Int): List<TextLine> {
        val page = doc.getPage(pageIndex)
        val box = page.cropBox
        val rot = ((page.rotation % 360) + 360) % 360
        val w = if (rot % 180 == 0) box.width else box.height
        val h = if (rot % 180 == 0) box.height else box.width
        val words = mutableListOf<Word>()
        val stripper = object : PDFTextStripper() {
            override fun writeString(text: String, positions: MutableList<TextPosition>) {
                if (text.isBlank() || positions.isEmpty()) return
                val first = positions.first()
                val last = positions.last()
                val size = positions.maxOf { tp -> max(tp.fontSizeInPt, tp.heightDir / 0.72f) }
                words += Word(text, first.x, last.x + last.width, first.y, size)
            }
        }
        stripper.sortByPosition = true
        stripper.startPage = pageIndex + 1
        stripper.endPage = pageIndex + 1
        stripper.getText(doc)

        // raggruppa le parole in righe: stessa linea di base e vicine in orizzontale
        val lines = mutableListOf<MutableList<Word>>()
        for (wd in words.sortedWith(compareBy({ it.baseline }, { it.x }))) {
            val line = lines.lastOrNull { l ->
                val ref = l.last()
                abs(ref.baseline - wd.baseline) < ref.size * 0.4f && wd.x - ref.right < ref.size * 2.5f && wd.x >= ref.x
            }
            if (line != null) line += wd else lines += mutableListOf(wd)
        }
        return lines.map { l ->
            val size = l.maxOf { it.size }
            val baseline = l.map { it.baseline }.average().toFloat()
            val left = l.minOf { it.x }
            val right = l.maxOf { it.right }
            val text = buildString {
                l.forEachIndexed { i, wd ->
                    if (i > 0 && wd.x - l[i - 1].right > size * 0.15f) append(' ')
                    append(wd.text)
                }
            }
            TextLine(
                text = text,
                box = Rect(left / w, (baseline - size * 0.85f) / h, right / w, (baseline + size * 0.25f) / h),
                baseline = baseline / h,
                size = size / w,
            )
        }
    }

    /** Righe riconosciute con l'OCR su un'immagine della pagina (scansioni). Funziona sul telefono. */
    suspend fun fromImage(bitmap: Bitmap): List<TextLine> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val result = suspendCancellableCoroutine { cont ->
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
            val bw = bitmap.width.toFloat()
            val bh = bitmap.height.toFloat()
            return result.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                val r = line.boundingBox ?: return@mapNotNull null
                val heightPx = r.height().toFloat()
                TextLine(
                    text = line.text,
                    box = Rect(r.left / bw, r.top / bh, r.right / bw, r.bottom / bh),
                    baseline = (r.bottom - heightPx * 0.2f) / bh,
                    size = heightPx * 0.78f / bw,
                    fromOcr = true,
                )
            }
        } finally {
            recognizer.close()
        }
    }
}

/**
 * Cancella davvero il testo che cade dentro le aree indicate (coordinate normalizzate della pagina):
 * le istruzioni che lo disegnano vengono svuotate nel contenuto della pagina, così il vecchio testo
 * non resta "nascosto" sotto la copertura (non si ritrova cercando o copiando).
 */
object PdfRedact {

    private class Collector : PDFTextStripper() {
        /** indice dell'operatore (solo contenuto principale della pagina) -> centri dei caratteri che disegna */
        val glyphs = HashMap<Int, MutableList<Pair<Float, Float>>>()
        private var index = -1
        private var current = -1
        private var depth = 0

        override fun processOperator(operator: com.tom_roush.pdfbox.contentstream.operator.Operator, operands: MutableList<com.tom_roush.pdfbox.cos.COSBase>) {
            if (depth == 0) {
                index++
                current = index
            }
            super.processOperator(operator, operands)
        }

        override fun showForm(form: com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject) {
            // il testo dentro i "moduli" annidati non si tocca: conterebbe operatori di un altro flusso
            depth++
            val saved = current
            current = -1
            try { super.showForm(form) } finally { depth--; current = saved }
        }

        override fun processTextPosition(text: TextPosition) {
            if (current >= 0) {
                glyphs.getOrPut(current) { mutableListOf() } += (text.x + text.width / 2) to (text.y - text.heightDir / 2)
            }
            super.processTextPosition(text)
        }
    }

    /** Restituisce quante istruzioni di testo sono state svuotate. */
    fun removeTextIn(doc: PDDocument, pageIndex: Int, areas: List<Rect>): Int {
        if (areas.isEmpty()) return 0
        val page = doc.getPage(pageIndex)
        val box = page.cropBox
        val rot = ((page.rotation % 360) + 360) % 360
        val w = if (rot % 180 == 0) box.width else box.height
        val h = if (rot % 180 == 0) box.height else box.width

        val c = Collector()
        c.startPage = pageIndex + 1
        c.endPage = pageIndex + 1
        c.getText(doc)

        val remove = c.glyphs.filter { (_, pts) ->
            val inside = pts.count { (x, y) -> areas.any { it.contains(androidx.compose.ui.geometry.Offset(x / w, y / h)) } }
            inside * 2 >= pts.size
        }.keys
        if (remove.isEmpty()) return 0

        val parser = com.tom_roush.pdfbox.pdfparser.PDFStreamParser(page)
        parser.parse()
        val tokens = parser.tokens
        var op = -1
        var changed = 0
        for (i in tokens.indices) {
            val t = tokens[i] as? com.tom_roush.pdfbox.contentstream.operator.Operator ?: continue
            op++
            if (op !in remove) continue
            when (t.name) {
                "Tj", "'" -> (tokens.getOrNull(i - 1) as? com.tom_roush.pdfbox.cos.COSString)?.let {
                    tokens[i - 1] = com.tom_roush.pdfbox.cos.COSString(ByteArray(0)); changed++
                }
                "\"" -> (tokens.getOrNull(i - 1) as? com.tom_roush.pdfbox.cos.COSString)?.let {
                    tokens[i - 1] = com.tom_roush.pdfbox.cos.COSString(ByteArray(0)); changed++
                }
                "TJ" -> (tokens.getOrNull(i - 1) as? com.tom_roush.pdfbox.cos.COSArray)?.let { it.clear(); changed++ }
            }
        }
        if (changed == 0) return 0
        val stream = com.tom_roush.pdfbox.pdmodel.common.PDStream(doc)
        stream.createOutputStream(com.tom_roush.pdfbox.cos.COSName.FLATE_DECODE).use { out ->
            com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter(out).writeTokens(tokens)
        }
        page.setContents(stream)
        return changed
    }
}
