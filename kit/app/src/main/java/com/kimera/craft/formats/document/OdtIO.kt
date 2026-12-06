package com.kimera.craft.formats.document

import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** OpenDocument Text (.odt), il formato di LibreOffice. */
object OdtIO {
    private const val TEXT = "urn:oasis:names:tc:opendocument:xmlns:text:1.0"
    private const val STYLE = "urn:oasis:names:tc:opendocument:xmlns:style:1.0"
    private const val FO = "urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0"
    private const val TABLE = "urn:oasis:names:tc:opendocument:xmlns:table:1.0"
    private const val DRAW = "urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
    private const val OFFICE = "urn:oasis:names:tc:opendocument:xmlns:office:1.0"

    private data class Fmt(val bold: Boolean = false, val italic: Boolean = false, val underline: Boolean = false) {
        fun plus(o: Fmt) = Fmt(bold || o.bold, italic || o.italic, underline || o.underline)
    }

    // ---------------- lettura ----------------

    fun read(input: InputStream): DocModel {
        val files = readZip(input, setOf("content.xml", "styles.xml"))
        val content = files["content.xml"] ?: error("File ODT non valido (manca il contenuto)")
        val styles = HashMap<String, Fmt>()
        val numberedLists = HashMap<String, Boolean>()
        files["styles.xml"]?.let { readStyles(it, styles, numberedLists) }
        readStyles(content, styles, numberedLists)
        return readContent(content, styles, numberedLists)
    }

    private fun readStyles(bytes: ByteArray, styles: MutableMap<String, Fmt>, lists: MutableMap<String, Boolean>) {
        val p = parser(bytes)
        var style: String? = null
        var parent: String? = null
        var listStyle: String? = null
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG) {
                when {
                    p.namespace == STYLE && p.name == "style" -> {
                        style = p.getAttributeValue(STYLE, "name")
                        parent = p.getAttributeValue(STYLE, "parent-style-name")
                        style?.let { s -> styles[s] = parent?.let { styles[it] } ?: Fmt() }
                    }
                    p.namespace == STYLE && p.name == "text-properties" && style != null -> {
                        val weight = p.getAttributeValue(FO, "font-weight")
                        val bold = weight == "bold" || (weight?.toIntOrNull() ?: 0) >= 600
                        val italic = p.getAttributeValue(FO, "font-style") in setOf("italic", "oblique")
                        val u = p.getAttributeValue(STYLE, "text-underline-style")
                        val underline = u != null && u != "none"
                        styles[style!!] = (styles[style!!] ?: Fmt()).plus(Fmt(bold, italic, underline))
                    }
                    p.namespace == TEXT && p.name == "list-style" -> listStyle = p.getAttributeValue(STYLE, "name")
                    p.namespace == TEXT && (p.name == "list-level-style-number" || p.name == "list-level-style-bullet") -> {
                        val ls = listStyle
                        if (ls != null && p.getAttributeValue(TEXT, "level") == "1") lists[ls] = p.name == "list-level-style-number"
                    }
                }
            } else if (p.eventType == XmlPullParser.END_TAG) {
                if (p.namespace == STYLE && p.name == "style") style = null
                if (p.namespace == TEXT && p.name == "list-style") listStyle = null
            }
        }
    }

    private fun readContent(bytes: ByteArray, styles: Map<String, Fmt>, numbered: Map<String, Boolean>): DocModel {
        val p = parser(bytes)
        val blocks = ArrayList<Block>()
        val lost = LinkedHashSet<String>()

        var inBody = false
        var runs = ArrayList<Run>()
        var inPara = false
        var heading = 0
        val fmtStack = ArrayDeque<Fmt>()
        val listStack = ArrayDeque<ListKind>()
        var skipDepth = 0
        var tableDepth = 0
        var rows: MutableList<List<List<Run>>>? = null
        var row: MutableList<List<Run>>? = null
        var cell: MutableList<Run>? = null

        fun add(text: String) {
            if (text.isEmpty()) return
            val f = fmtStack.lastOrNull() ?: Fmt()
            runs += Run(text, f.bold, f.italic, f.underline)
        }

        fun endParagraph() {
            val c = cell
            val list = listStack.lastOrNull() ?: ListKind.NONE
            // normalizza gli spazi come fa ODF
            val normalized = runs.compact()
            if (c != null) {
                if (c.isNotEmpty() && normalized.isNotEmpty()) c += Run(" ")
                c += normalized
            } else {
                blocks += Block.Para(normalized, heading, if (heading > 0) ListKind.NONE else list)
            }
            runs = ArrayList()
        }

        while (p.next() != XmlPullParser.END_DOCUMENT) {
            val ev = p.eventType
            if (ev == XmlPullParser.START_TAG && p.namespace == OFFICE && p.name == "text") { inBody = true; continue }
            if (!inBody) continue
            if (skipDepth > 0) {
                if (ev == XmlPullParser.START_TAG) skipDepth++
                if (ev == XmlPullParser.END_TAG) skipDepth--
                continue
            }
            when (ev) {
                XmlPullParser.START_TAG -> {
                    val ns = p.namespace
                    val name = p.name
                    when {
                        ns == TEXT && (name == "p" || name == "h") -> {
                            inPara = true
                            heading = if (name == "h") (p.getAttributeValue(TEXT, "outline-level")?.toIntOrNull() ?: 1).coerceIn(1, 3) else 0
                            fmtStack.clear()
                            // nei titoli il grassetto viene dallo stile "Titolo": non è formattazione del testo
                            fmtStack.addLast(if (heading > 0) Fmt() else styles[p.getAttributeValue(TEXT, "style-name")] ?: Fmt())
                        }
                        ns == TEXT && name == "span" -> {
                            val base = fmtStack.lastOrNull() ?: Fmt()
                            fmtStack.addLast(base.plus(styles[p.getAttributeValue(TEXT, "style-name")] ?: Fmt()))
                        }
                        ns == TEXT && name == "s" -> add(" ".repeat(p.getAttributeValue(TEXT, "c")?.toIntOrNull()?.coerceIn(1, 200) ?: 1))
                        ns == TEXT && name == "tab" -> add("\t")
                        ns == TEXT && name == "line-break" -> {
                            val h = heading
                            endParagraph(); heading = h
                        }
                        ns == TEXT && name == "list" -> {
                            val styleName = p.getAttributeValue(TEXT, "style-name")
                            val inherited = listStack.lastOrNull() ?: ListKind.BULLET
                            listStack.addLast(
                                when (styleName?.let { numbered[it] }) {
                                    true -> ListKind.NUMBER
                                    false -> ListKind.BULLET
                                    null -> inherited
                                },
                            )
                        }
                        ns == TEXT && (name == "note" || name == "tracked-changes") -> {
                            if (name == "note") lost += "note a piè di pagina"
                            skipDepth = 1
                        }
                        ns == OFFICE && name == "annotation" -> { lost += "commenti"; skipDepth = 1 }
                        ns == DRAW && (name == "frame" || name == "image") -> { lost += "immagini"; skipDepth = 1 }
                        ns == TABLE && name == "table" -> {
                            tableDepth++
                            if (tableDepth == 1) rows = ArrayList() else lost += "tabelle annidate"
                        }
                        ns == TABLE && name == "table-row" && tableDepth == 1 -> row = ArrayList()
                        ns == TABLE && (name == "table-cell" || name == "covered-table-cell") && tableDepth == 1 -> cell = ArrayList()
                    }
                }
                XmlPullParser.TEXT -> if (inPara) add(p.text.replace(Regex("[\\s]+"), " "))
                XmlPullParser.END_TAG -> {
                    val ns = p.namespace
                    val name = p.name
                    when {
                        ns == TEXT && (name == "p" || name == "h") -> { endParagraph(); inPara = false }
                        ns == TEXT && name == "span" -> if (fmtStack.size > 1) fmtStack.removeLast()
                        ns == TEXT && name == "list" -> listStack.removeLastOrNull()
                        ns == TABLE && (name == "table-cell" || name == "covered-table-cell") && tableDepth == 1 -> {
                            row?.add(cell.orEmpty().compact()); cell = null
                        }
                        ns == TABLE && name == "table-row" && tableDepth == 1 -> { row?.let { rows?.add(it) }; row = null }
                        ns == TABLE && name == "table" -> {
                            if (tableDepth == 1) { rows?.let { if (it.isNotEmpty()) blocks += Block.Table(it) }; rows = null }
                            tableDepth--
                        }
                        ns == OFFICE && name == "text" -> inBody = false
                    }
                }
            }
        }
        // spazi iniziali/finali dei paragrafi non sono significativi in ODF
        val cleaned = blocks.map { b ->
            if (b is Block.Para && b.runs.isNotEmpty()) {
                val r = b.runs.toMutableList()
                r[0] = r[0].copy(text = r[0].text.trimStart())
                r[r.lastIndex] = r[r.lastIndex].copy(text = r[r.lastIndex].text.trimEnd())
                b.copy(runs = r.compact())
            } else b
        }
        return DocModel(cleaned.ifEmpty { listOf(Block.Para(emptyList())) }, lost)
    }

    // ---------------- scrittura ----------------

    private fun styleName(r: Run) = "T" + (if (r.bold) "B" else "") + (if (r.italic) "I" else "") + (if (r.underline) "U" else "")

    private fun textXml(s: String): String = buildString {
        // ODF richiede <text:s/> per più spazi consecutivi e <text:tab/> per le tabulazioni
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '\t' -> { append("<text:tab/>"); i++ }
                c == ' ' -> {
                    var j = i
                    while (j < s.length && s[j] == ' ') j++
                    val n = j - i
                    val leading = i == 0
                    if (leading) append("<text:s text:c=\"$n\"/>")
                    else { append(' '); if (n > 1) append("<text:s text:c=\"${n - 1}\"/>") }
                    i = j
                }
                else -> { append(xmlEscape(c.toString())); i++ }
            }
        }
    }

    private fun runsXml(runs: List<Run>): String = buildString {
        for (r in runs.compact()) {
            if (r.bold || r.italic || r.underline) {
                append("<text:span text:style-name=\"${styleName(r)}\">").append(textXml(r.text)).append("</text:span>")
            } else {
                append(textXml(r.text))
            }
        }
    }

    fun write(doc: DocModel, out: OutputStream) {
        val body = StringBuilder()
        var i = 0
        var tableNo = 0
        val blocks = doc.blocks
        while (i < blocks.size) {
            when (val b = blocks[i]) {
                is Block.Para -> when {
                    b.heading > 0 -> {
                        body.append("<text:h text:style-name=\"H${b.heading}\" text:outline-level=\"${b.heading}\">")
                            .append(runsXml(b.runs)).append("</text:h>")
                        i++
                    }
                    b.list != ListKind.NONE -> {
                        val kind = b.list
                        body.append("<text:list text:style-name=\"${if (kind == ListKind.NUMBER) "LNum" else "LBul"}\">")
                        while (i < blocks.size && (blocks[i] as? Block.Para)?.let { it.list == kind && it.heading == 0 } == true) {
                            body.append("<text:list-item><text:p text:style-name=\"Standard\">")
                                .append(runsXml((blocks[i] as Block.Para).runs)).append("</text:p></text:list-item>")
                            i++
                        }
                        body.append("</text:list>")
                    }
                    else -> {
                        body.append("<text:p text:style-name=\"Standard\">").append(runsXml(b.runs)).append("</text:p>")
                        i++
                    }
                }
                is Block.Table -> {
                    tableNo++
                    val cols = b.rows.maxOf { it.size }.coerceAtLeast(1)
                    body.append("<table:table table:name=\"Tabella$tableNo\" table:style-name=\"Tbl\">")
                    body.append("<table:table-column table:number-columns-repeated=\"$cols\"/>")
                    for (row in b.rows) {
                        body.append("<table:table-row>")
                        for (c in 0 until cols) {
                            body.append("<table:table-cell table:style-name=\"Cell\" office:value-type=\"string\"><text:p text:style-name=\"Standard\">")
                                .append(runsXml(row.getOrNull(c).orEmpty())).append("</text:p></table:table-cell>")
                        }
                        body.append("</table:table-row>")
                    }
                    body.append("</table:table>")
                    i++
                }
            }
        }

        val textStyles = buildString {
            for (b in listOf(false, true)) for (it in listOf(false, true)) for (u in listOf(false, true)) {
                if (!b && !it && !u) continue
                val r = Run("", b, it, u)
                append("<style:style style:name=\"${styleName(r)}\" style:family=\"text\"><style:text-properties")
                if (b) append(" fo:font-weight=\"bold\" style:font-weight-asian=\"bold\" style:font-weight-complex=\"bold\"")
                if (it) append(" fo:font-style=\"italic\" style:font-style-asian=\"italic\" style:font-style-complex=\"italic\"")
                if (u) append(" style:text-underline-style=\"solid\" style:text-underline-width=\"auto\" style:text-underline-color=\"font-color\"")
                append("/></style:style>")
            }
        }
        val levelProps = "<style:list-level-properties text:list-level-position-and-space-mode=\"label-alignment\">" +
            "<style:list-level-label-alignment text:label-followed-by=\"listtab\" text:list-tab-stop-position=\"1.27cm\" " +
            "fo:text-indent=\"-0.635cm\" fo:margin-left=\"1.27cm\"/></style:list-level-properties>"

        val ns = "xmlns:office=\"$OFFICE\" xmlns:style=\"$STYLE\" xmlns:text=\"$TEXT\" xmlns:table=\"$TABLE\" " +
            "xmlns:fo=\"$FO\" xmlns:draw=\"$DRAW\" office:version=\"1.3\""

        val content = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content $ns>
<office:automatic-styles>
$textStyles
<style:style style:name="H1" style:family="paragraph" style:parent-style-name="Heading_20_1"><style:paragraph-properties fo:margin-top="0.4cm" fo:margin-bottom="0.2cm"/><style:text-properties fo:font-size="18pt" fo:font-weight="bold"/></style:style>
<style:style style:name="H2" style:family="paragraph" style:parent-style-name="Heading_20_2"><style:paragraph-properties fo:margin-top="0.35cm" fo:margin-bottom="0.15cm"/><style:text-properties fo:font-size="15pt" fo:font-weight="bold"/></style:style>
<style:style style:name="H3" style:family="paragraph" style:parent-style-name="Heading_20_3"><style:paragraph-properties fo:margin-top="0.3cm" fo:margin-bottom="0.1cm"/><style:text-properties fo:font-size="13pt" fo:font-weight="bold"/></style:style>
<style:style style:name="Tbl" style:family="table"><style:table-properties style:width="17cm" table:align="margins"/></style:style>
<style:style style:name="Cell" style:family="table-cell"><style:table-cell-properties fo:padding="0.1cm" fo:border="0.5pt solid #000000"/></style:style>
<text:list-style style:name="LBul"><text:list-level-style-bullet text:level="1" text:bullet-char="•">$levelProps</text:list-level-style-bullet></text:list-style>
<text:list-style style:name="LNum"><text:list-level-style-number text:level="1" style:num-suffix="." style:num-format="1">$levelProps</text:list-level-style-number></text:list-style>
</office:automatic-styles>
<office:body><office:text>$body</office:text></office:body>
</office:document-content>"""

        val stylesXml = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-styles $ns>
<office:styles>
<style:style style:name="Standard" style:family="paragraph" style:class="text"><style:paragraph-properties fo:margin-bottom="0.21cm" fo:line-height="115%"/><style:text-properties fo:font-size="11pt"/></style:style>
<style:style style:name="Heading" style:family="paragraph" style:parent-style-name="Standard" style:class="text"/>
<style:style style:name="Heading_20_1" style:display-name="Heading 1" style:family="paragraph" style:parent-style-name="Heading" style:default-outline-level="1" style:class="text"/>
<style:style style:name="Heading_20_2" style:display-name="Heading 2" style:family="paragraph" style:parent-style-name="Heading" style:default-outline-level="2" style:class="text"/>
<style:style style:name="Heading_20_3" style:display-name="Heading 3" style:family="paragraph" style:parent-style-name="Heading" style:default-outline-level="3" style:class="text"/>
</office:styles>
<office:automatic-styles><style:page-layout style:name="PL"><style:page-layout-properties fo:page-width="21cm" fo:page-height="29.7cm" fo:margin-top="2cm" fo:margin-bottom="2cm" fo:margin-left="2cm" fo:margin-right="2cm"/></style:page-layout></office:automatic-styles>
<office:master-styles><style:master-page style:name="Standard" style:page-layout-name="PL"/></office:master-styles>
</office:document-styles>"""

        val manifest = """<?xml version="1.0" encoding="UTF-8"?>
<manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.3">
<manifest:file-entry manifest:full-path="/" manifest:version="1.3" manifest:media-type="application/vnd.oasis.opendocument.text"/>
<manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
<manifest:file-entry manifest:full-path="styles.xml" manifest:media-type="text/xml"/>
</manifest:manifest>"""

        ZipOutputStream(out).use { zip ->
            // "mimetype" deve essere il primo file e non compresso
            val mime = "application/vnd.oasis.opendocument.text".toByteArray(Charsets.US_ASCII)
            val entry = ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mime.size.toLong()
                compressedSize = mime.size.toLong()
                crc = CRC32().apply { update(mime) }.value
            }
            zip.putNextEntry(entry); zip.write(mime); zip.closeEntry()
            fun put(name: String, s: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(s.toByteArray(Charsets.UTF_8)); zip.closeEntry()
            }
            put("content.xml", content)
            put("styles.xml", stylesXml)
            put("META-INF/manifest.xml", manifest)
        }
    }
}
