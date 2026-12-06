package com.kimera.craft.formats.document

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import java.io.OutputStream

/** Impagina un [DocModel] in un PDF A4 usando il motore di testo di Android (tutte le lingue ed emoji). */
object DocPdf {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 56f
    private const val CONTENT_W = PAGE_W - 2 * MARGIN

    private fun spannable(runs: List<Run>, prefix: String = ""): CharSequence {
        val sb = SpannableStringBuilder(prefix)
        for (r in runs.compact()) {
            val start = sb.length
            sb.append(r.text)
            val style = when {
                r.bold && r.italic -> Typeface.BOLD_ITALIC
                r.bold -> Typeface.BOLD
                r.italic -> Typeface.ITALIC
                else -> null
            }
            style?.let { sb.setSpan(StyleSpan(it), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            if (r.underline) sb.setSpan(UnderlineSpan(), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb
    }

    private fun layout(text: CharSequence, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(10))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.2f)
            .setIncludePad(false)
            .build()

    fun write(doc: DocModel, out: OutputStream) {
        val pdf = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = MARGIN

        fun newPage(): Canvas {
            page?.let { pdf.finishPage(it) }
            pageNo++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
            y = MARGIN
            return page!!.canvas
        }
        var canvas = newPage()
        val bottom = PAGE_H - MARGIN

        fun ensure(h: Float) {
            if (y + h > bottom && y > MARGIN) canvas = newPage()
        }

        /** Disegna un testo riga per riga, andando a pagina nuova quando serve. */
        fun drawFlow(l: StaticLayout, x: Float) {
            for (line in 0 until l.lineCount) {
                val top = l.getLineTop(line).toFloat()
                val h = l.getLineBottom(line) - top
                ensure(h)
                canvas.save()
                canvas.translate(x, y - top)
                canvas.clipRect(0f, top, l.width.toFloat(), top + h)
                l.draw(canvas)
                canvas.restore()
                y += h
            }
        }

        val border = Paint().apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 0.5f }
        var number = 0

        for (b in doc.blocks) when (b) {
            is Block.Para -> {
                val size = when (b.heading) { 1 -> 20f; 2 -> 16f; 3 -> 13.5f; else -> 11f }
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = size
                    color = Color.BLACK
                    typeface = if (b.heading > 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                }
                number = if (b.list == ListKind.NUMBER) number + 1 else 0
                val indent = if (b.list != ListKind.NONE) 18f else 0f
                if (b.heading > 0) y += size * 0.6f
                if (b.list != ListKind.NONE) {
                    val marker = if (b.list == ListKind.BULLET) "•" else "$number."
                    val l = layout(spannable(b.runs.ifEmpty { listOf(Run(" ")) }), paint, (CONTENT_W - indent).toInt())
                    ensure((l.getLineBottom(0) - l.getLineTop(0)).toFloat())
                    canvas.drawText(marker, MARGIN + 2f, y + l.getLineBaseline(0), paint)
                    drawFlow(l, MARGIN + indent)
                    y += 3f
                } else {
                    val l = layout(spannable(b.runs.ifEmpty { listOf(Run(" ")) }), paint, CONTENT_W.toInt())
                    drawFlow(l, MARGIN)
                    y += if (b.heading > 0) size * 0.3f else 6f
                }
            }
            is Block.Table -> {
                number = 0
                val cols = b.rows.maxOf { it.size }.coerceAtLeast(1)
                val colW = CONTENT_W / cols
                val pad = 4f
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = Color.BLACK }
                for (row in b.rows) {
                    val layouts = (0 until cols).map { c -> layout(spannable(row.getOrNull(c).orEmpty()), paint, (colW - 2 * pad).toInt()) }
                    val rowH = layouts.maxOf { it.height } + 2 * pad
                    ensure(rowH)
                    layouts.forEachIndexed { c, l ->
                        val x = MARGIN + c * colW
                        canvas.drawRect(x, y, x + colW, y + rowH, border)
                        canvas.save()
                        canvas.translate(x + pad, y + pad)
                        l.draw(canvas)
                        canvas.restore()
                    }
                    y += rowH
                }
                y += 8f
            }
        }
        page?.let { pdf.finishPage(it) }
        pdf.writeTo(out)
        pdf.close()
    }

    /** Testo semplice (per "Esporta come testo"). */
    fun plainText(doc: DocModel): String = buildString {
        var number = 0
        doc.blocks.forEachIndexed { i, b ->
            if (i > 0) append('\n')
            when (b) {
                is Block.Para -> {
                    number = if (b.list == ListKind.NUMBER) number + 1 else 0
                    if (b.list == ListKind.BULLET) append("• ")
                    if (b.list == ListKind.NUMBER) append("$number. ")
                    append(b.text)
                }
                is Block.Table -> b.rows.forEachIndexed { r, row ->
                    if (r > 0) append('\n')
                    append(row.joinToString("\t") { cell -> cell.joinToString("") { it.text } })
                }
            }
        }
    }
}
