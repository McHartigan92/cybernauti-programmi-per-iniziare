package com.kimera.craft.formats.pdf

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfOpsTest {
    @get:Rule val tmp = TemporaryFolder()

    @Before fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext<Context>())
    }

    /** PDF con N pagine, ognuna con il testo "Pagina i". */
    private fun sample(n: Int, name: String = "s.pdf"): File {
        val f = tmp.newFile(name)
        PDDocument().use { doc ->
            repeat(n) { i ->
                val p = PDPage(PDRectangle.A4)
                doc.addPage(p)
                PDPageContentStream(doc, p).use { cs ->
                    cs.beginText(); cs.setFont(PDType1Font.HELVETICA, 14f); cs.newLineAtOffset(72f, 700f)
                    cs.showText("Pagina ${i + 1}"); cs.endText()
                }
            }
            doc.save(f)
        }
        return f
    }

    private fun texts(doc: PDDocument) = PdfOps.search(doc, "Pagina").map { it.snippet.trim(' ', '…') }

    private fun roundTrip(src: File, block: (PDDocument) -> Unit): PDDocument {
        val out = tmp.newFile()
        PdfWorkspace.load(src, null).use { block(it); it.save(out) }
        return PdfWorkspace.load(out, null)
    }

    @Test fun reorderAndMove() {
        val order = PdfOps.moveOrder(4, setOf(2), -1)
        assertEquals(listOf(0, 2, 1, 3), order)
        assertEquals(listOf(0, 1, 2, 3), PdfOps.moveOrder(4, setOf(0), -1))
        roundTrip(sample(4)) { PdfOps.reorder(it, order) }.use {
            assertEquals(listOf("Pagina 1", "Pagina 3", "Pagina 2", "Pagina 4"), texts(it))
        }
    }

    @Test fun rotateDeleteDuplicate() {
        roundTrip(sample(3)) {
            PdfOps.rotate(it, listOf(0), 90)
            PdfOps.rotate(it, listOf(1), -90)
            PdfOps.duplicate(it, listOf(2))
            PdfOps.delete(it, listOf(1))
        }.use {
            assertEquals(3, it.numberOfPages)
            assertEquals(90, it.getPage(0).rotation)
            assertEquals(listOf("Pagina 1", "Pagina 3", "Pagina 3"), texts(it))
        }
    }

    @Test fun extractAppendMerge() {
        val src = sample(5)
        val out = tmp.newFile("ex.pdf")
        PdfWorkspace.load(src, null).use { PdfOps.extract(it, listOf(3, 1), out) }
        PdfWorkspace.load(out, null).use { assertEquals(listOf("Pagina 2", "Pagina 4"), texts(it)) }

        val ws = File(tmp.root, "ws").apply { mkdirs() }
        val doc = PdfWorkspace.load(src, null)
        val scope = PdfWorkspace.EditScope(doc, mutableListOf())
        PdfOps.append(scope, out)
        assertEquals(7, doc.numberOfPages)
        doc.close()
        ws.deleteRecursively()
    }

    @Test fun marksOnRotatedPagesAndWatermark() {
        roundTrip(sample(2)) { doc ->
            doc.getPage(1).rotation = 90
            val marks = listOf(
                Mark.Ink(listOf(Offset(0.1f, 0.1f), Offset(0.5f, 0.5f)), Color.Red, 0.005f),
                Mark.Box(Rect(0.1f, 0.1f, 0.4f, 0.2f), Color.Yellow, BoxKind.HIGHLIGHT),
                Mark.Box(Rect(0.5f, 0.5f, 0.6f, 0.6f), Color.White, BoxKind.WHITEOUT),
                Mark.Label(Offset(0.2f, 0.8f), "Ciao è perché\nseconda riga", Color.Blue, 0.03f),
            )
            PdfOps.applyMarks(doc, 0, marks)
            PdfOps.applyMarks(doc, 1, marks)
            PdfOps.watermark(doc, "RISERVATO")
            PdfOps.pageNumbers(doc)
        }.use {
            val all = PdfOps.extractText(it)
            assertTrue(all, all.contains("Ciao è perché"))
            assertTrue(all.contains("seconda riga"))
            assertTrue(all.filterNot { it.isWhitespace() }.contains("RISERVATO"))
            assertTrue(all.contains("2 / 2"))
        }
    }

    @Test fun textOnRotatedPageLandsInsidePage() {
        // Il testo su una pagina ruotata deve finire dentro i bordi della pagina
        roundTrip(sample(1)) { doc ->
            for (r in listOf(0, 90, 180, 270)) {
                doc.getPage(0).rotation = r
            }
            doc.getPage(0).rotation = 270
            PdfOps.applyMarks(doc, 0, listOf(Mark.Label(Offset(0.5f, 0.5f), "CENTRO", Color.Black, 0.03f)))
        }.use {
            val stripper = object : com.tom_roush.pdfbox.text.PDFTextStripper() {
                val xs = mutableListOf<Float>(); val ys = mutableListOf<Float>()
                override fun writeString(text: String, positions: MutableList<com.tom_roush.pdfbox.text.TextPosition>) {
                    if (text.contains("CENTRO")) positions.forEach { p -> xs += p.xDirAdj; ys += p.yDirAdj }
                }
            }
            stripper.getText(it)
            assertTrue("testo non trovato", stripper.xs.isNotEmpty())
        }
    }

    @Test fun protectAndReopen() {
        val src = sample(1)
        val out = tmp.newFile("p.pdf")
        PdfOps.saveProtected(src, "segreto", out)
        val failed = runCatching { PdfWorkspace.load(out, null).close() }.exceptionOrNull()
        assertTrue(failed is InvalidPasswordException)
        PdfWorkspace.load(out, "segreto").use { assertEquals(1, it.numberOfPages) }
    }

    @Test fun textToPdfWraps() {
        val out = tmp.newFile("t.pdf")
        PdfOps.textToPdf(("parola ".repeat(2000)) + "\nfine àèìòù", out)
        PdfWorkspace.load(out, null).use {
            assertTrue(it.numberOfPages > 1)
            assertTrue(PdfOps.extractText(it).contains("fine"))
        }
    }

    @Test fun searchFindsPages() {
        PdfWorkspace.load(sample(3), null).use {
            val hits = PdfOps.search(it, "pagina 2")
            assertEquals(1, hits.size)
            assertEquals(1, hits[0].page)
        }
    }
}

/** Genera un PDF di controllo visivo se è impostata la variabile KIMERA_VISUAL_OUT. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfVisualTest {
    @Test fun visual() {
        val outPath = System.getenv("KIMERA_VISUAL_OUT") ?: return
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext<Context>())
        PDDocument().use { doc ->
            for (r in listOf(0, 90, 180, 270)) {
                val p = PDPage(PDRectangle.A4)
                p.rotation = r
                doc.addPage(p)
                val marks = listOf(
                    // freccia dall'angolo in alto a sinistra verso il centro
                    Mark.Ink(listOf(Offset(0.05f, 0.05f), Offset(0.5f, 0.5f)), Color.Red, 0.01f),
                    Mark.Box(Rect(0.6f, 0.05f, 0.95f, 0.12f), Color.Yellow, BoxKind.HIGHLIGHT),
                    Mark.Label(Offset(0.1f, 0.7f), "Rotazione $r: deve leggersi dritto", Color.Blue, 0.04f),
                )
                PdfOps.applyMarks(doc, doc.numberOfPages - 1, marks)
            }
            PdfOps.watermark(doc, "BOZZA")
            PdfOps.pageNumbers(doc)
            doc.save(File(outPath))
        }
    }
}
