package com.kimera.craft.formats.pdf

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class PdfFeaturesTest {
    @get:Rule val tmp = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun init() = PDFBoxResourceLoader.init(context)

    private fun formFile(): File {
        val f = tmp.newFile("form.pdf")
        javaClass.classLoader!!.getResourceAsStream("form.pdf").use { i -> f.outputStream().use { i.copyTo(it) } }
        return f
    }

    @Test fun splitRanges() {
        assertEquals(listOf(listOf(0, 1, 2), listOf(4), listOf(6, 7)), PdfOps.parseRanges("1-3, 5; 7-8", 10))
        assertEquals(listOf(listOf(2, 3, 4)), PdfOps.parseRanges("5-3", 10))
        assertEquals(listOf(listOf(0, 1), listOf(2, 3), listOf(4)), PdfOps.everyN(5, 2))
        assertTrue(runCatching { PdfOps.parseRanges("1-20", 10) }.isFailure)
        assertTrue(runCatching { PdfOps.parseRanges("a-b", 10) }.isFailure)
        assertTrue(runCatching { PdfOps.parseRanges(" , ", 10) }.isFailure)
    }

    @Test fun readAndFillForm() {
        val src = formFile()
        val fields = PdfWorkspace.load(src, null).use(PdfForms::read)
        val byName = fields.associateBy { it.name }
        assertEquals(FormField.Kind.TEXT, byName["nome"]?.kind)
        assertEquals(FormField.Kind.CHECKBOX, byName["privacy"]?.kind)
        assertEquals("false", byName["privacy"]?.value)
        assertEquals(FormField.Kind.CHOICE, byName["citta"]?.kind)
        assertEquals(listOf("Roma", "Milano", "Napoli"), byName["citta"]?.options)
        assertEquals(FormField.Kind.RADIO, byName["taglia"]?.kind)
        assertEquals(listOf("M", "S"), byName["taglia"]?.options)

        val out = tmp.newFile("filled.pdf")
        PdfWorkspace.load(src, null).use { doc ->
            val failed = PdfForms.fill(
                doc, mapOf("nome" to "Mario Rossi", "privacy" to "true", "citta" to "Milano", "taglia" to "M"), flatten = false,
            )
            assertEquals(emptyList<String>(), failed)
            doc.save(out)
        }
        val after = PdfWorkspace.load(out, null).use(PdfForms::read).associateBy { it.name }
        assertEquals("Mario Rossi", after["nome"]?.value)
        assertEquals("true", after["privacy"]?.value)
        assertEquals("Milano", after["citta"]?.value)
        assertEquals("M", after["taglia"]?.value)

        // appiattito: niente più campi, ma il testo resta visibile nella pagina
        val flat = tmp.newFile("flat.pdf")
        PdfWorkspace.load(out, null).use { doc -> PdfForms.fill(doc, emptyMap(), flatten = true); doc.save(flat) }
        PdfWorkspace.load(flat, null).use { doc ->
            assertTrue(PdfForms.read(doc).isEmpty())
            assertTrue(PdfOps.extractText(doc).contains("Mario Rossi"))
        }
    }

    @Test fun signatureStoreAndPictureMark() {
        val store = SignatureStore(context)
        val file = store.save(listOf(listOf(Offset(10f, 10f), Offset(200f, 60f)), listOf(Offset(30f, 70f))), 6f, 0xFF0D2A7A.toInt())
        assertNotNull(file)
        assertTrue(store.list().contains(file))

        val out = tmp.newFile("signed.pdf")
        PDDocument().use { doc ->
            val p = PDPage(PDRectangle.A4)
            p.rotation = 90
            doc.addPage(p)
            PdfOps.applyMarks(doc, 0, listOf(Mark.Picture(Rect(0.6f, 0.8f, 0.9f, 0.9f), file!!.path)))
            doc.save(out)
        }
        PdfWorkspace.load(out, null).use { doc ->
            val res = doc.getPage(0).resources
            val images = res.xObjectNames.map { res.getXObject(it) }.filterIsInstance<PDImageXObject>()
            assertEquals(1, images.size)
        }
        store.delete(file!!)
        assertTrue(file !in store.list())
    }
}
