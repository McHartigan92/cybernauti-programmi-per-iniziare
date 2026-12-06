package com.kimera.craft.formats.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DocumentIOTest {
    private fun res(name: String) = javaClass.classLoader!!.getResourceAsStream(name)!!

    private fun paras(doc: DocModel) = doc.blocks.filterIsInstance<Block.Para>()

    /** Controlli comuni: lo stesso documento letto da DOCX (Word) e da ODT (LibreOffice). */
    private fun checkSample(doc: DocModel) {
        val p = paras(doc)
        val title = p.first { it.text == "Relazione trimestrale" }
        assertEquals(1, title.heading)
        assertEquals(2, p.first { it.text == "Obiettivi" }.heading)

        val styled = p.first { it.text.startsWith("Testo ") }
        assertEquals("Testo grassetto e corsivo e sottolineato — àèìòù €.", styled.text)
        assertTrue(styled.runs.any { it.text == "grassetto" && it.bold && !it.italic })
        assertTrue(styled.runs.any { it.text == "corsivo" && it.italic && !it.bold })
        assertTrue(styled.runs.any { it.text == "sottolineato" && it.underline })

        assertEquals(ListKind.BULLET, p.first { it.text == "Primo punto" }.list)
        assertEquals(ListKind.NUMBER, p.first { it.text == "Passo due" }.list)

        val table = doc.blocks.filterIsInstance<Block.Table>().single()
        assertEquals(2, table.rows.size)
        assertEquals("Ricavi", table.rows[0][1].joinToString("") { it.text })
        assertEquals("1.200 €", table.rows[1][1].joinToString("") { it.text })

        assertTrue(doc.lost.toString(), "immagini" in doc.lost)
        assertTrue(p.any { it.text == "Fine." })
    }

    @Test fun readsWordDocx() = checkSample(res("sample.docx").use(DocxIO::read))

    @Test fun readsLibreOfficeOdt() = checkSample(res("sample.odt").use(OdtIO::read))

    private val markup = """
        # Titolo principale
        Paragrafo con **grassetto**, *corsivo*, __sottolineato__ e ***entrambi***.
        ## Sezione
        - mela
        - pera
        1. primo
        2. secondo
        | Nome | Età |
        | Anna | 30 |
        Testo	con tab   e  spazi multipli & <simboli> "virgolette"
        ### Fine
        Altro elenco:
        1. di nuovo uno
    """.trimIndent()

    @Test fun markupRoundTrip() {
        val doc = Markup.parse(markup)
        assertEquals(markup, Markup.toMarkup(doc))
        val p = paras(doc)
        assertTrue(p[1].runs.any { it.text == "entrambi" && it.bold && it.italic })
        assertEquals(Block.Table::class, doc.blocks.first { it is Block.Table }::class)
    }

    @Test fun docxWriteReadRoundTrip() {
        val doc = Markup.parse(markup)
        val bytes = ByteArrayOutputStream().also { DocxIO.write(doc, it) }.toByteArray()
        val back = DocxIO.read(ByteArrayInputStream(bytes))
        assertEquals(markup, Markup.toMarkup(back))
        System.getenv("KIMERA_DOC_OUT")?.let { File(it, "written.docx").writeBytes(bytes) }
    }

    @Test fun odtWriteReadRoundTrip() {
        val doc = Markup.parse(markup)
        val bytes = ByteArrayOutputStream().also { OdtIO.write(doc, it) }.toByteArray()
        val back = OdtIO.read(ByteArrayInputStream(bytes))
        assertEquals(markup, Markup.toMarkup(back))
        System.getenv("KIMERA_DOC_OUT")?.let { File(it, "written.odt").writeBytes(bytes) }
    }

    @Test fun inlineEdgeCases() {
        assertEquals(listOf(Run("2 * 3 = 6")), Markup.parseInline("2 * 3 = 6"))
        assertEquals(listOf(Run("a "), Run("b", bold = true)), Markup.parseInline("a **b**"))
        assertEquals("**a** b", Markup.toMarkup(DocModel(listOf(Block.Para(listOf(Run("a ", bold = true), Run("b")))))).let {
            // lo spazio finale del grassetto esce dai marcatori
            it
        })
    }
}
