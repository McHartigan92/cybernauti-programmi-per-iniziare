package com.kimera.craft.formats.pdf

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfTextEditTest {
    @get:Rule val tmp = TemporaryFolder()

    @Before fun init() = PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext<Context>())

    private fun aspect(doc: PDDocument, i: Int): Float {
        val p = doc.getPage(i); val r = p.rotation % 180 != 0
        return if (r) p.cropBox.height / p.cropBox.width else p.cropBox.width / p.cropBox.height
    }

    @Test fun linesHavePositionsMatchingTheMarksOnRotatedPagesToo() {
        for (rot in listOf(0, 90)) {
            val f = tmp.newFile("r$rot.pdf")
            PDDocument().use { doc ->
                val p = PDPage(PDRectangle.A4); p.rotation = rot; doc.addPage(p)
                PdfOps.applyMarks(doc, 0, listOf(Mark.Label(Offset(0.2f, 0.3f), "Riga di prova", Color.Black, 0.03f)))
                doc.save(f)
            }
            PdfWorkspace.load(f, null).use { doc ->
                val line = PdfTextLines.fromTextLayer(doc, 0).single()
                assertEquals("rot $rot", "Riga di prova", line.text)
                assertTrue("rot $rot left ${line.box.left}", abs(line.box.left - 0.2f) < 0.02f)
                val expectedBaseline = 0.3f + BASELINE * 0.03f * aspect(doc, 0)
                assertTrue("rot $rot baseline ${line.baseline} vs $expectedBaseline", abs(line.baseline - expectedBaseline) < 0.015f)
                assertTrue("rot $rot size ${line.size}", abs(line.size - 0.03f) < 0.006f)
            }
        }
    }

    @Test fun editingALineRemovesTheOldTextForRealInALibreOfficePdf() {
        val src = tmp.newFile("lo.pdf")
        javaClass.classLoader!!.getResourceAsStream("sample-lo.pdf").use { i -> src.outputStream().use { i.copyTo(it) } }
        val out = tmp.newFile("edited.pdf")
        PdfWorkspace.load(src, null).use { doc ->
            val lines = PdfTextLines.fromTextLayer(doc, 0)
            assertTrue(lines.map { it.text }.toString(), lines.any { it.text.contains("Relazione trimestrale") })
            val target = lines.first { it.text.contains("Passo due") }
            PdfOps.applyMarks(doc, 0, PdfOps.replaceLineMarks(target, "Passo tre", aspect(doc, 0), Color.Black))
            doc.save(out)
        }
        PdfWorkspace.load(out, null).use { doc ->
            val text = PdfOps.extractText(doc)
            assertTrue(text, text.contains("Passo tre"))
            assertFalse("il vecchio testo non deve restare nascosto: $text", text.contains("Passo due"))
            assertTrue(text.contains("Passo uno"))
            assertTrue(text.contains("Relazione trimestrale"))
        }
    }

    @Test fun whiteoutDeletesOnlyTheCoveredText() {
        val f = tmp.newFile("w.pdf"); val out = tmp.newFile("w2.pdf")
        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle.A4))
            PdfOps.applyMarks(doc, 0, listOf(
                Mark.Label(Offset(0.1f, 0.2f), "IBAN segreto IT00X", Color.Black, 0.03f),
                Mark.Label(Offset(0.1f, 0.4f), "Testo pubblico", Color.Black, 0.03f),
            ))
            doc.save(f)
        }
        PdfWorkspace.load(f, null).use { doc ->
            val secret = PdfTextLines.fromTextLayer(doc, 0).first { it.text.startsWith("IBAN") }
            PdfOps.applyMarks(doc, 0, listOf(Mark.Box(secret.box, Color.White, BoxKind.WHITEOUT)))
            doc.save(out)
        }
        PdfWorkspace.load(out, null).use { doc ->
            val text = PdfOps.extractText(doc)
            assertFalse(text, text.contains("IBAN"))
            assertTrue(text, text.contains("Testo pubblico"))
        }
    }

    @Test fun invisibleOcrTextMakesScansSearchable() {
        val f = tmp.newFile("s.pdf")
        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle.A4))
            val lines = listOf(
                TextLine("Fattura numero 42", androidx.compose.ui.geometry.Rect(0.1f, 0.1f, 0.6f, 0.13f), 0.125f, 0.03f, fromOcr = true),
                TextLine("Totale 99,50 euro", androidx.compose.ui.geometry.Rect(0.1f, 0.2f, 0.5f, 0.23f), 0.225f, 0.03f, fromOcr = true),
            )
            PdfOps.addInvisibleText(doc, 0, lines)
            doc.save(f)
        }
        PdfWorkspace.load(f, null).use { doc ->
            val hits = PdfOps.search(doc, "99,50")
            assertEquals(1, hits.size)
            val line = PdfTextLines.fromTextLayer(doc, 0).first { it.text.contains("Fattura") }
            assertTrue("posizione ${line.box}", abs(line.box.left - 0.1f) < 0.02f)
            assertTrue("larghezza adattata ${line.box.right}", abs(line.box.right - 0.6f) < 0.05f)
        }
    }
}
