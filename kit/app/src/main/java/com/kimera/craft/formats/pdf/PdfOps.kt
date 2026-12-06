package com.kimera.craft.formats.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.kimera.craft.core.FileUtils
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import androidx.compose.ui.geometry.Rect
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Operazioni sui PDF basate su PDFBox. */
object PdfOps {

    // ---------- Pagine ----------

    /** Rende espliciti gli attributi ereditati dal nodo padre, così la pagina può essere spostata in sicurezza. */
    private fun materialize(page: PDPage) {
        page.mediaBox = page.mediaBox
        page.cropBox = page.cropBox
        page.resources = page.resources
        page.rotation = page.rotation
    }

    fun rotate(doc: PDDocument, pages: Collection<Int>, degrees: Int) {
        pages.forEach { i ->
            val p = doc.getPage(i)
            p.rotation = ((p.rotation + degrees) % 360 + 360) % 360
        }
    }

    fun delete(doc: PDDocument, pages: Collection<Int>) {
        require(pages.size < doc.numberOfPages) { "Il documento deve avere almeno una pagina" }
        pages.sortedDescending().forEach { doc.removePage(it) }
    }

    /** Riordina le pagine: [order] contiene i vecchi indici nella nuova sequenza. */
    fun reorder(doc: PDDocument, order: List<Int>) {
        val all = (0 until doc.numberOfPages).map { doc.getPage(it) }
        require(order.sorted() == all.indices.toList()) { "Ordine pagine non valido" }
        all.forEach(::materialize)
        all.forEach { doc.pages.remove(it) }
        order.forEach { doc.addPage(all[it]) }
    }

    /** Calcola il nuovo ordine spostando le pagine selezionate di una posizione ([dir] = -1 o +1). */
    fun moveOrder(count: Int, selected: Set<Int>, dir: Int): List<Int> {
        val order = (0 until count).toMutableList()
        val indices = if (dir < 0) order.indices else order.indices.reversed()
        for (i in indices) {
            val j = i + dir
            if (order[i] in selected && j in order.indices && order[j] !in selected) {
                order[i] = order[j].also { order[j] = order[i] }
            }
        }
        return order
    }

    fun duplicate(doc: PDDocument, pages: Collection<Int>) {
        pages.sortedDescending().forEach { i ->
            val src = doc.getPage(i)
            materialize(src)
            val dict = com.tom_roush.pdfbox.cos.COSDictionary(src.cosObject)
            dict.removeItem(com.tom_roush.pdfbox.cos.COSName.PARENT)
            doc.pages.insertAfter(PDPage(dict), src)
        }
    }

    fun insertBlank(doc: PDDocument, after: Int) {
        val ref = doc.getPage(after.coerceIn(0, doc.numberOfPages - 1))
        val page = PDPage(PDRectangle(ref.mediaBox.width, ref.mediaBox.height))
        page.rotation = ref.rotation
        if (after >= doc.numberOfPages - 1) doc.addPage(page) else doc.pages.insertAfter(page, doc.getPage(after))
    }

    /** Aggiunge in coda le pagine di [other]. */
    fun append(scope: PdfWorkspace.EditScope, other: File) {
        val src = scope.keepOpen(PdfWorkspace.load(other, null))
        PDFMergerUtility().appendDocument(scope.doc, src)
    }

    /** Crea un nuovo PDF con le sole pagine indicate. */
    fun extract(doc: PDDocument, pages: List<Int>, out: File) {
        PDDocument().use { dest ->
            pages.sorted().forEach { i ->
                val p = doc.getPage(i)
                materialize(p)
                val imported = dest.importPage(p)
                imported.mediaBox = p.mediaBox
                imported.cropBox = p.cropBox
                imported.resources = p.resources
                imported.rotation = p.rotation
            }
            dest.save(out)
        }
    }

    /**
     * Interpreta intervalli come "1-3, 5, 8-10": ogni gruppo separato da virgola diventa un file.
     * Le pagine sono numerate da 1; il risultato usa indici da 0.
     */
    fun parseRanges(spec: String, count: Int): List<List<Int>> {
        val groups = spec.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        require(groups.isNotEmpty()) { "Indica almeno un intervallo, es. 1-3, 5" }
        return groups.map { g ->
            val parts = g.split('-').map { it.trim() }
            require(parts.size in 1..2 && parts.all { p -> p.toIntOrNull() != null }) { "Intervallo non valido: $g" }
            val a = parts.first().toInt()
            val b = parts.last().toInt()
            require(a in 1..count && b in 1..count) { "Pagine fuori dal documento (1-$count): $g" }
            (if (a <= b) a..b else b..a).map { it - 1 }
        }
    }

    fun everyN(count: Int, n: Int): List<List<Int>> {
        require(n >= 1) { "Il numero di pagine per file deve essere almeno 1" }
        return (0 until count).chunked(n)
    }

    // ---------- Contenuti ----------

    private fun loadFont(doc: PDDocument): PDFont {
        val candidates = listOf(
            "/system/fonts/NotoSans-Regular.ttf",
            "/system/fonts/Roboto-Regular.ttf",
            "/system/fonts/DroidSans.ttf",
        )
        for (path in candidates) {
            val f = File(path)
            if (f.exists()) runCatching { return PDType0Font.load(doc, f) }
        }
        return PDType1Font.HELVETICA
    }

    private fun PDPageContentStream.showTextSafe(font: PDFont, text: String) {
        try {
            showText(text)
        } catch (e: IllegalArgumentException) {
            // Carattere non disponibile nel font: sostituiscilo invece di fallire.
            val safe = buildString {
                text.forEach { ch ->
                    append(if (runCatching { font.encode(ch.toString()) }.isSuccess) ch else '?')
                }
            }
            showText(safe)
        }
    }

    /** Converte coordinate normalizzate della pagina visualizzata in coordinate PDF. */
    private class PageMapper(page: PDPage) {
        val box: PDRectangle = page.cropBox
        val rot = ((page.rotation % 360) + 360) % 360
        val dispW = if (rot % 180 == 0) box.width else box.height
        val dispH = if (rot % 180 == 0) box.height else box.width

        fun map(nx: Float, ny: Float): Pair<Float, Float> {
            val w = box.width
            val h = box.height
            val (u, v) = when (rot) {
                90 -> ny * w to nx * h
                180 -> (1 - nx) * w to ny * h
                270 -> (1 - ny) * w to (1 - nx) * h
                else -> nx * w to (1 - ny) * h
            }
            return box.lowerLeftX + u to box.lowerLeftY + v
        }
    }

    private fun androidx.compose.ui.graphics.Color.rgb() = floatArrayOf(red, green, blue)

    /** Scrive in modo permanente nella pagina i segni disegnati dall'utente. */
    fun applyMarks(doc: PDDocument, pageIndex: Int, marks: List<Mark>) {
        if (marks.isEmpty()) return
        // il bianchetto cancella davvero il testo che copre, non solo alla vista
        val covers = marks.filterIsInstance<Mark.Box>().filter { it.kind == BoxKind.WHITEOUT }.map { it.rect }
        PdfRedact.removeTextIn(doc, pageIndex, covers)
        val page = doc.getPage(pageIndex)
        val m = PageMapper(page)
        val font by lazy { loadFont(doc) }
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            for (mark in marks) when (mark) {
                is Mark.Box -> {
                    val (x1, y1) = m.map(mark.rect.left, mark.rect.top)
                    val (x2, y2) = m.map(mark.rect.right, mark.rect.bottom)
                    cs.saveGraphicsState()
                    if (mark.kind == BoxKind.HIGHLIGHT) {
                        val gs = PDExtendedGraphicsState()
                        gs.nonStrokingAlphaConstant = HIGHLIGHT_ALPHA
                        cs.setGraphicsStateParameters(gs)
                        val c = mark.color.rgb()
                        cs.setNonStrokingColor(c[0], c[1], c[2])
                    } else {
                        cs.setNonStrokingColor(1f, 1f, 1f)
                    }
                    cs.addRect(min(x1, x2), min(y1, y2), kotlin.math.abs(x2 - x1), kotlin.math.abs(y2 - y1))
                    cs.fill()
                    cs.restoreGraphicsState()
                }

                is Mark.Ink -> {
                    if (mark.points.isEmpty()) continue
                    val c = mark.color.rgb()
                    cs.saveGraphicsState()
                    cs.setStrokingColor(c[0], c[1], c[2])
                    cs.setLineWidth(max(0.3f, mark.width * m.dispW))
                    cs.setLineCapStyle(1)
                    cs.setLineJoinStyle(1)
                    val (sx, sy) = m.map(mark.points[0].x, mark.points[0].y)
                    cs.moveTo(sx, sy)
                    if (mark.points.size == 1) cs.lineTo(sx + 0.01f, sy)
                    for (p in mark.points.drop(1)) {
                        val (x, y) = m.map(p.x, p.y)
                        cs.lineTo(x, y)
                    }
                    cs.stroke()
                    cs.restoreGraphicsState()
                }

                is Mark.Picture -> {
                    val bmp = android.graphics.BitmapFactory.decodeFile(mark.path) ?: continue
                    val img = LosslessFactory.createFromImage(doc, bmp)
                    bmp.recycle()
                    // angoli dell'immagine (in basso a sx, in basso a dx, in alto a sx) nella pagina visualizzata
                    val (x0, y0) = m.map(mark.rect.left, mark.rect.bottom)
                    val (x1, y1) = m.map(mark.rect.right, mark.rect.bottom)
                    val (x2, y2) = m.map(mark.rect.left, mark.rect.top)
                    cs.drawImage(img, Matrix(x1 - x0, y1 - y0, x2 - x0, y2 - y0, x0, y0))
                }

                is Mark.Label -> {
                    val sizePt = mark.size * m.dispW
                    val c = mark.color.rgb()
                    mark.text.lines().forEachIndexed { i, line ->
                        if (line.isEmpty()) return@forEachIndexed
                        val baseY = mark.pos.y + (sizePt * (BASELINE + i * LINE_HEIGHT)) / m.dispH
                        val (x, y) = m.map(mark.pos.x, baseY)
                        cs.beginText()
                        cs.setFont(font, sizePt)
                        cs.setNonStrokingColor(c[0], c[1], c[2])
                        cs.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(m.rot.toDouble()), x, y))
                        cs.showTextSafe(font, line)
                        cs.endText()
                    }
                }
            }
        }
    }

    /** Filigrana diagonale su tutte le pagine. */
    fun watermark(doc: PDDocument, text: String, opacity: Float = 0.2f) {
        val font = loadFont(doc)
        for (page in doc.pages) {
            val m = PageMapper(page)
            val size = m.dispW / max(6, text.length) * 1.4f
            val textW = runCatching { font.getStringWidth(text) / 1000f * size }.getOrDefault(size * text.length * 0.5f)
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                val gs = PDExtendedGraphicsState()
                gs.nonStrokingAlphaConstant = opacity
                cs.setGraphicsStateParameters(gs)
                cs.setNonStrokingColor(0.5f, 0.5f, 0.5f)
                val (cx, cy) = m.map(0.5f, 0.5f)
                val angle = Math.toRadians(m.rot.toDouble() + 45.0)
                val tx = cx - (textW / 2f * kotlin.math.cos(angle)).toFloat() + (size / 3f * kotlin.math.sin(angle)).toFloat()
                val ty = cy - (textW / 2f * kotlin.math.sin(angle)).toFloat() - (size / 3f * kotlin.math.cos(angle)).toFloat()
                cs.beginText()
                cs.setFont(font, size)
                cs.setTextMatrix(Matrix.getRotateInstance(angle, tx, ty))
                cs.showTextSafe(font, text)
                cs.endText()
            }
        }
    }

    /** Numera le pagine in basso al centro: "1 / N". */
    fun pageNumbers(doc: PDDocument) {
        val font = loadFont(doc)
        val n = doc.numberOfPages
        doc.pages.forEachIndexed { i, page ->
            val m = PageMapper(page)
            val size = m.dispW * 0.018f
            val label = "${i + 1} / $n"
            val textW = font.getStringWidth(label) / 1000f * size
            val nx = 0.5f - (textW / 2f) / m.dispW
            val ny = 1f - 0.03f
            val (x, y) = m.map(nx, ny)
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.beginText()
                cs.setFont(font, size)
                cs.setNonStrokingColor(0.2f, 0.2f, 0.2f)
                cs.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(m.rot.toDouble()), x, y))
                cs.showTextSafe(font, label)
                cs.endText()
            }
        }
    }

    fun extractText(doc: PDDocument): String = PDFTextStripper().getText(doc)

    /**
     * Rende ricercabile una pagina scansionata: scrive il testo riconosciuto con l'OCR come testo
     * invisibile sopra l'immagine, nella stessa posizione. Così si può cercare, selezionare e copiare.
     */
    fun addInvisibleText(doc: PDDocument, pageIndex: Int, lines: List<TextLine>) {
        if (lines.isEmpty()) return
        val page = doc.getPage(pageIndex)
        val m = PageMapper(page)
        val font = loadFont(doc)
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.beginText()
            cs.setRenderingMode(com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode.NEITHER)
            for (line in lines) {
                val text = line.text.trim()
                if (text.isEmpty()) continue
                val sizePt = (line.size * m.dispW).coerceAtLeast(1f)
                val natural = runCatching { font.getStringWidth(text) / 1000f * sizePt }.getOrDefault(0f)
                val target = line.box.width * m.dispW
                cs.setFont(font, sizePt)
                // allunga o stringe il testo per farlo combaciare con la riga dell'immagine
                cs.setHorizontalScaling(if (natural > 0f) (100f * target / natural).coerceIn(20f, 500f) else 100f)
                val (x, y) = m.map(line.box.left, line.baseline)
                cs.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(m.rot.toDouble()), x, y))
                cs.showTextSafe(font, text)
            }
            cs.endText()
        }
    }

    /** Sostituisce una riga di testo: la copre e riscrive il nuovo testo nella stessa posizione e dimensione. */
    fun replaceLineMarks(line: TextLine, newText: String, pageAspect: Float, color: androidx.compose.ui.graphics.Color): List<Mark> {
        val padX = line.size * 0.15f
        val padY = line.size * pageAspect * 0.12f
        val cover = Rect(
            (line.box.left - padX).coerceAtLeast(0f), (line.box.top - padY).coerceAtLeast(0f),
            (line.box.right + padX).coerceAtMost(1f), (line.box.bottom + padY).coerceAtMost(1f),
        )
        val marks = mutableListOf<Mark>(Mark.Box(cover, androidx.compose.ui.graphics.Color.White, BoxKind.WHITEOUT))
        if (newText.isNotBlank()) {
            // la posizione dei Label è l'angolo in alto: risale dalla linea di base
            val top = line.baseline - BASELINE * line.size * pageAspect
            marks += Mark.Label(androidx.compose.ui.geometry.Offset(line.box.left, top), newText, color, line.size)
        }
        return marks
    }

    data class SearchHit(val page: Int, val snippet: String)

    /** Cerca [query] nel testo di ogni pagina (senza distinzione maiuscole/minuscole). */
    fun search(doc: PDDocument, query: String, maxHits: Int = 200): List<SearchHit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val hits = mutableListOf<SearchHit>()
        val stripper = PDFTextStripper().apply { sortByPosition = true }
        for (i in 0 until doc.numberOfPages) {
            stripper.startPage = i + 1
            stripper.endPage = i + 1
            val text = stripper.getText(doc).replace(Regex("\\s+"), " ")
            var from = 0
            while (hits.size < maxHits) {
                val at = text.indexOf(q, from, ignoreCase = true)
                if (at < 0) break
                val start = (at - 40).coerceAtLeast(0)
                val end = (at + q.length + 40).coerceAtMost(text.length)
                hits += SearchHit(i, (if (start > 0) "…" else "") + text.substring(start, end) + (if (end < text.length) "…" else ""))
                from = at + q.length
            }
            if (hits.size >= maxHits) break
        }
        return hits
    }

    /** Salva una copia protetta da password (AES 128 bit). */
    fun saveProtected(src: File, password: String, out: File) {
        PdfWorkspace.load(src, null).use { doc ->
            val policy = StandardProtectionPolicy(password, password, AccessPermission())
            policy.encryptionKeyLength = 128
            doc.protect(policy)
            doc.save(out)
        }
    }

    // ---------- Strumenti di creazione ----------

    fun merge(context: Context, uris: List<Uri>, out: File) {
        val tmp = FileUtils.newWorkDir(context, "merge")
        try {
            val opened = mutableListOf<PDDocument>()
            PDDocument().use { dest ->
                val merger = PDFMergerUtility()
                uris.forEachIndexed { i, uri ->
                    val f = File(tmp, "$i.pdf")
                    FileUtils.copyToFile(context, uri, f)
                    val src = PdfWorkspace.load(f, null).also { opened += it }
                    merger.appendDocument(dest, src)
                }
                dest.save(out)
            }
            opened.forEach { runCatching { it.close() } }
        } finally {
            tmp.deleteRecursively()
        }
    }

    private const val PAGE_W = 595f // A4 in punti
    private const val PAGE_H = 842f

    fun imagesToPdf(context: Context, uris: List<Uri>, out: File) {
        PDDocument().use { doc ->
            for (uri in uris) {
                val bmp = decodeImage(context, uri, 2400)
                try {
                    addImagePage(doc, bmp)
                } finally {
                    bmp.recycle()
                }
            }
            doc.save(out)
        }
    }

    fun decodeImage(context: Context, uri: Uri, maxSide: Int): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val scale = maxSide.toFloat() / max(w, h)
            if (scale < 1f) decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
        }
    }

    private fun addImagePage(doc: PDDocument, bmp: Bitmap) {
        val landscape = bmp.width > bmp.height
        val pageRect = if (landscape) PDRectangle(PAGE_H, PAGE_W) else PDRectangle(PAGE_W, PAGE_H)
        val page = PDPage(pageRect)
        doc.addPage(page)
        val img = JPEGFactory.createFromImage(doc, bmp, 0.88f)
        val margin = 18f
        val availW = pageRect.width - 2 * margin
        val availH = pageRect.height - 2 * margin
        val scale = min(availW / bmp.width, availH / bmp.height)
        val w = bmp.width * scale
        val h = bmp.height * scale
        PDPageContentStream(doc, page).use { cs ->
            cs.drawImage(img, (pageRect.width - w) / 2f, (pageRect.height - h) / 2f, w, h)
        }
    }

    /** Impagina testo semplice in un PDF A4 con a capo automatico. */
    fun textToPdf(text: String, out: File) {
        PDDocument().use { doc ->
            val font = loadFont(doc)
            val size = 11f
            val leading = size * 1.4f
            val margin = 56f
            val maxW = PAGE_W - 2 * margin
            fun width(s: String) = runCatching { font.getStringWidth(s) / 1000f * size }.getOrDefault(s.length * size * 0.5f)

            val lines = mutableListOf<String>()
            text.replace("\t", "    ").lines().forEach { raw ->
                if (raw.isEmpty()) { lines += ""; return@forEach }
                var line = StringBuilder()
                raw.split(' ').forEach { word ->
                    val candidate = if (line.isEmpty()) word else "$line $word"
                    if (width(candidate) <= maxW) {
                        line = StringBuilder(candidate)
                    } else {
                        if (line.isNotEmpty()) lines += line.toString()
                        // parola più lunga della riga: spezzala
                        var w = word
                        while (width(w) > maxW && w.length > 1) {
                            var cut = w.length
                            while (cut > 1 && width(w.substring(0, cut)) > maxW) cut--
                            lines += w.substring(0, cut)
                            w = w.substring(cut)
                        }
                        line = StringBuilder(w)
                    }
                }
                lines += line.toString()
            }

            val perPage = ((PAGE_H - 2 * margin) / leading).toInt()
            lines.chunked(perPage.coerceAtLeast(1)).ifEmpty { listOf(listOf("")) }.forEach { chunk ->
                val page = PDPage(PDRectangle(PAGE_W, PAGE_H))
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(font, size)
                    cs.setLeading(leading)
                    cs.newLineAtOffset(margin, PAGE_H - margin - size)
                    chunk.forEach { l ->
                        if (l.isNotEmpty()) cs.showTextSafe(font, l)
                        cs.newLine()
                    }
                    cs.endText()
                }
            }
            doc.save(out)
        }
    }
}
