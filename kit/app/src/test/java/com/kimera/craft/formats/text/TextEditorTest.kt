package com.kimera.craft.formats.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TextEditorTest {

    private fun toks(code: String, file: String) =
        Highlighter.tokenize(code, Languages.forName(file)).map { code.substring(it.start, it.end) to it.tok }

    @Test fun kotlinHighlighting() {
        val t = toks("fun main() { val s = \"ciao // no\" // commento\n  println(42) }", "a.kt")
        assertTrue(("fun" to Tok.KEYWORD) in t)
        assertTrue(("main" to Tok.FUNCTION) in t)
        assertTrue(("\"ciao // no\"" to Tok.STRING) in t)
        assertTrue(("// commento" to Tok.COMMENT) in t)
        assertTrue(("42" to Tok.NUMBER) in t)
    }

    @Test fun pythonJsonHtmlMarkdown() {
        assertTrue(("\"\"\"doc\nstring\"\"\"" to Tok.STRING) in toks("def f():\n    \"\"\"doc\nstring\"\"\"\n# c", "x.py"))
        val j = toks("{\"nome\": \"Anna\", \"ok\": true}", "d.json")
        assertTrue(("\"nome\"" to Tok.ATTR) in j)
        assertTrue(("\"Anna\"" to Tok.STRING) in j)
        assertTrue(("true" to Tok.KEYWORD) in j)
        val h = toks("<a href=\"x\">t</a><!-- c -->", "p.html")
        assertTrue(("<a" to Tok.TAG) in h)
        assertTrue(("href" to Tok.ATTR) in h)
        assertTrue(("\"x\"" to Tok.STRING) in h)
        assertTrue(("<!-- c -->" to Tok.COMMENT) in h)
        assertTrue(("# Titolo" to Tok.HEADING) in toks("# Titolo\ntesto", "r.md"))
        assertTrue(("SELECT" to Tok.KEYWORD) in toks("SELECT * FROM t", "q.sql"))
    }

    @Test fun unterminatedStringsDoNotHang() {
        Highlighter.tokenize("val s = \"aperta\n/* mai chiuso", Languages.forName("a.kt"))
        Highlighter.tokenize("<a href=\"x", Languages.forName("a.html"))
    }

    @Test fun codecKeepsEncodingAndLineEndings() {
        val crlf = "uno\r\ndue\r\n".toByteArray()
        val (text, enc) = TextCodec.decode(crlf)
        assertEquals("uno\ndue\n", text)
        assertEquals("\r\n", enc.lineSeparator)
        assertEquals(crlf.toList(), TextCodec.encode(text, enc).toList())

        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "è".toByteArray()
        val (t2, e2) = TextCodec.decode(bom)
        assertEquals("è", t2)
        assertEquals(bom.toList(), TextCodec.encode(t2, e2).toList())

        val latin = "perché".toByteArray(charset("windows-1252"))
        val (t3, e3) = TextCodec.decode(latin)
        assertEquals("perché", t3)
        assertEquals(latin.toList(), TextCodec.encode(t3, e3).toList())

        assertTrue(runCatching { TextCodec.decode(byteArrayOf(1, 0, 2, 0)) }.exceptionOrNull() is TextCodec.BinaryFileException)
    }

    @Test fun searchAndReplace() {
        val text = "Ciao mondo, ciao a tutti. foo1 foo22"
        assertEquals(2, TextSearch.find(text, "ciao", matchCase = false, regex = false).getOrThrow().size)
        assertEquals(1, TextSearch.find(text, "ciao", matchCase = true, regex = false).getOrThrow().size)
        assertEquals(listOf(26..29, 31..35), TextSearch.find(text, "foo\\d+", false, true).getOrThrow())
        assertTrue(TextSearch.find(text, "(", false, true).isFailure)
        assertEquals("Ciao mondo, ciao a tutti. bar-1 bar-22", TextSearch.replaceAll(text, "foo(\\d+)", "bar-$1", false, true))
        assertEquals("a.b \$x", TextSearch.replaceAll("a.b c", "c", "\$x", false, false))
        assertEquals("Salve mondo", TextSearch.replaceOne("Ciao mondo", 0..3, "ciao", "Salve", false, false))
    }

    @Test fun bufferUndoRedo() {
        val b = EditorBuffer(null, "a.txt", "abc", TextEncoding.DEFAULT)
        b.insert("X")
        assertEquals("Xabc", b.value.text)
        b.insert("Y")
        b.undo()
        assertEquals("Xabc", b.value.text)
        b.undo()
        assertEquals("abc", b.value.text)
        b.redo()
        assertEquals("Xabc", b.value.text)
        assertTrue(b.dirty)
    }
}
