package com.kimera.craft.formats.document

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal fun xmlEscape(s: String): String = buildString(s.length) {
    for (c in s) when (c) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        else -> if (c < ' ' && c != '\t' && c != '\n') Unit else append(c)
    }
}

internal fun readZip(input: InputStream, wanted: Set<String>): Map<String, ByteArray> {
    val out = HashMap<String, ByteArray>()
    ZipInputStream(input).use { zip ->
        while (true) {
            val e = zip.nextEntry ?: break
            if (e.name in wanted) out[e.name] = zip.readBytes()
        }
    }
    return out
}

internal fun parser(bytes: ByteArray): XmlPullParser = Xml.newPullParser().apply {
    setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
    setInput(ByteArrayInputStream(bytes), "UTF-8")
}

/** Word 2007+ (.docx). */
object DocxIO {
    private const val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val DOC = "word/document.xml"
    private const val STYLES = "word/styles.xml"
    private const val NUMBERING = "word/numbering.xml"

    // ---------------- lettura ----------------

    fun read(input: InputStream): DocModel {
        val files = readZip(input, setOf(DOC, STYLES, NUMBERING))
        val doc = files[DOC] ?: error("File DOCX non valido (manca il documento)")
        val styles = files[STYLES]?.let(::readStyles).orEmpty()
        val numFormats = files[NUMBERING]?.let(::readNumbering).orEmpty()
        return readDocument(doc, styles, numFormats)
    }

    private fun bool(p: XmlPullParser): Boolean {
        val v = p.getAttributeValue(W, "val") ?: return true
        return v !in setOf("0", "false", "off", "none")
    }

    private val headingRe = Regex("(heading|titolo|überschrift|titre|título|kop)\\s*([1-9])", RegexOption.IGNORE_CASE)

    /** Stile di paragrafo: nome leggibile, stile di base ed eventuale elenco associato. */
    private class StyleInfo(var name: String? = null, var basedOn: String? = null, var numId: String? = null)

    private fun headingLevel(styleId: String, styles: Map<String, StyleInfo>): Int {
        val name = styles[styleId]?.name ?: styleId
        headingRe.find(name)?.let { return it.groupValues[2].toInt().coerceAtMost(3) }
        headingRe.find(styleId)?.let { return it.groupValues[2].toInt().coerceAtMost(3) }
        return when (name.lowercase()) {
            "title", "titolo" -> 1
            "subtitle", "sottotitolo" -> 2
            else -> 0
        }
    }

    private fun readStyles(bytes: ByteArray): Map<String, StyleInfo> {
        val p = parser(bytes)
        val map = HashMap<String, StyleInfo>()
        var current: StyleInfo? = null
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.namespace != W) continue
            if (p.eventType == XmlPullParser.END_TAG && p.name == "style") current = null
            if (p.eventType != XmlPullParser.START_TAG) continue
            when (p.name) {
                "style" -> current = StyleInfo().also { info -> p.getAttributeValue(W, "styleId")?.let { map[it] = info } }
                "name" -> current?.name = p.getAttributeValue(W, "val")
                "basedOn" -> current?.basedOn = p.getAttributeValue(W, "val")
                "numId" -> current?.numId = p.getAttributeValue(W, "val")
            }
        }
        return map
    }

    /** Elenco definito dallo stile del paragrafo (come fanno "Elenco puntato" e "Elenco numerato" di Word). */
    private fun styleList(styleId: String, styles: Map<String, StyleInfo>, numFormats: Map<String, Boolean>): ListKind {
        var id: String? = styleId
        var guard = 0
        while (id != null && guard++ < 10) {
            val info = styles[id] ?: break
            info.numId?.let { n -> if (n != "0") return if (numFormats[n] == true) ListKind.NUMBER else ListKind.BULLET }
            id = info.basedOn
        }
        val name = (styles[styleId]?.name ?: styleId).lowercase()
        return when {
            "list bullet" in name || "elenco puntato" in name -> ListKind.BULLET
            "list number" in name || "elenco numerato" in name -> ListKind.NUMBER
            else -> ListKind.NONE
        }
    }

    /** numId -> elenco numerato? (altrimenti puntato) */
    private fun readNumbering(bytes: ByteArray): Map<String, Boolean> {
        val p = parser(bytes)
        val abstractNumbered = HashMap<String, Boolean>()
        val numToAbstract = HashMap<String, String>()
        var abstractId: String? = null
        var numId: String? = null
        var level0 = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.namespace != W) continue
            if (p.eventType == XmlPullParser.START_TAG) when (p.name) {
                "abstractNum" -> abstractId = p.getAttributeValue(W, "abstractNumId")
                "lvl" -> level0 = p.getAttributeValue(W, "ilvl") == "0"
                "numFmt" -> if (level0 && abstractId != null && abstractId !in abstractNumbered) {
                    abstractNumbered[abstractId] = p.getAttributeValue(W, "val") != "bullet"
                }
                "num" -> numId = p.getAttributeValue(W, "numId")
                "abstractNumId" -> numId?.let { n -> p.getAttributeValue(W, "val")?.let { numToAbstract[n] = it } }
            } else if (p.eventType == XmlPullParser.END_TAG && p.name == "abstractNum") abstractId = null
        }
        return numToAbstract.mapValues { (_, a) -> abstractNumbered[a] ?: false }
    }

    private fun readDocument(bytes: ByteArray, styles: Map<String, StyleInfo>, numFormats: Map<String, Boolean>): DocModel {
        val p = parser(bytes)
        val blocks = ArrayList<Block>()
        val lost = LinkedHashSet<String>()

        var runs = ArrayList<Run>()
        var heading = 0
        var list = ListKind.NONE
        var inPPr = false
        var inRPr = false
        var bold = false; var italic = false; var underline = false
        var tableDepth = 0
        var rows: MutableList<List<List<Run>>>? = null
        var row: MutableList<List<Run>>? = null
        var cell: MutableList<Run>? = null
        var skipDepth = 0 // contenuti da ignorare (es. caselle di testo nelle immagini)

        fun endParagraph() {
            val c = cell
            if (c != null) {
                if (c.isNotEmpty() && runs.isNotEmpty()) c += Run(" ")
                c += runs
            } else {
                blocks += Block.Para(runs.compact(), heading, list)
            }
            runs = ArrayList()
        }

        while (p.next() != XmlPullParser.END_DOCUMENT) {
            val ev = p.eventType
            if (ev != XmlPullParser.START_TAG && ev != XmlPullParser.END_TAG) continue
            if (p.namespace != W) {
                if (ev == XmlPullParser.START_TAG && p.name in setOf("graphic", "pict", "imagedata", "inline", "anchor")) lost += "immagini"
                continue
            }
            val name = p.name
            if (skipDepth > 0) {
                if (name == "txbxContent") skipDepth += if (ev == XmlPullParser.START_TAG) 1 else -1
                continue
            }
            if (ev == XmlPullParser.START_TAG) {
                when (name) {
                    "txbxContent" -> { skipDepth = 1; lost += "caselle di testo" }
                    "p" -> { heading = 0; list = ListKind.NONE }
                    "pPr" -> inPPr = true
                    "pStyle" -> if (inPPr) {
                        val id = p.getAttributeValue(W, "val").orEmpty()
                        heading = headingLevel(id, styles)
                        if (heading == 0) list = styleList(id, styles, numFormats)
                    }
                    "outlineLvl" -> if (inPPr) p.getAttributeValue(W, "val")?.toIntOrNull()?.let { if (it < 9) heading = (it + 1).coerceAtMost(3) }
                    "numId" -> if (inPPr) {
                        val id = p.getAttributeValue(W, "val")
                        if (id != null && id != "0") list = if (numFormats[id] == true) ListKind.NUMBER else ListKind.BULLET
                    }
                    "r" -> { bold = false; italic = false; underline = false }
                    "rPr" -> inRPr = true
                    "b" -> if (inRPr) bold = bool(p)
                    "i" -> if (inRPr) italic = bool(p)
                    "u" -> if (inRPr) underline = bool(p)
                    "t" -> if (!inPPr) runs += Run(p.nextText(), bold, italic, underline)
                    "tab" -> if (!inPPr) runs += Run("\t", bold, italic, underline)
                    "br", "cr" -> if (p.getAttributeValue(W, "type") == "page") Unit else {
                        // un "a capo" diventa un nuovo paragrafo con lo stesso stile
                        val (h, l) = heading to list
                        endParagraph(); heading = h; list = l
                    }
                    "noBreakHyphen" -> runs += Run("-", bold, italic, underline)
                    "footnoteReference", "endnoteReference" -> lost += "note a piè di pagina"
                    "commentReference" -> lost += "commenti"
                    "tbl" -> {
                        tableDepth++
                        if (tableDepth == 1) rows = ArrayList() else lost += "tabelle annidate"
                    }
                    "tr" -> if (tableDepth == 1) row = ArrayList()
                    "tc" -> if (tableDepth == 1) cell = ArrayList()
                }
            } else {
                when (name) {
                    "pPr" -> inPPr = false
                    "rPr" -> inRPr = false
                    "p" -> endParagraph()
                    "tc" -> if (tableDepth == 1) { row?.add(cell.orEmpty().compact()); cell = null }
                    "tr" -> if (tableDepth == 1) { row?.let { rows?.add(it) }; row = null }
                    "tbl" -> {
                        if (tableDepth == 1) rows?.let { if (it.isNotEmpty()) blocks += Block.Table(it) }
                        if (tableDepth == 1) rows = null
                        tableDepth--
                    }
                }
            }
        }
        // Word aggiunge spesso un paragrafo vuoto finale: lo togliamo per pulizia
        while (blocks.size > 1 && (blocks.last() as? Block.Para)?.runs?.isEmpty() == true) blocks.removeAt(blocks.lastIndex)
        return DocModel(blocks.ifEmpty { listOf(Block.Para(emptyList())) }, lost)
    }

    // ---------------- scrittura ----------------

    fun write(doc: DocModel, out: OutputStream) {
        // ogni elenco numerato riparte da 1: un <w:num> per elenco
        val numberedLists = ArrayList<Int>() // indice del primo paragrafo di ogni elenco numerato
        doc.blocks.forEachIndexed { i, b ->
            if (b is Block.Para && b.list == ListKind.NUMBER) {
                val prev = doc.blocks.getOrNull(i - 1)
                if (!(prev is Block.Para && prev.list == ListKind.NUMBER)) numberedLists += i
            }
        }

        val body = StringBuilder()
        var numId = 1
        doc.blocks.forEachIndexed { i, b ->
            when (b) {
                is Block.Para -> {
                    if (b.list == ListKind.NUMBER && i in numberedLists) numId = 2 + numberedLists.indexOf(i)
                    body.append(paragraph(b, numId))
                }
                is Block.Table -> body.append(table(b))
            }
        }

        val document = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="$W"><w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1417" w:right="1134" w:bottom="1134" w:left="1134" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr></w:body></w:document>"""

        val nums = StringBuilder("""<w:num w:numId="1"><w:abstractNumId w:val="1"/></w:num>""")
        numberedLists.indices.forEach { k ->
            nums.append("""<w:num w:numId="${k + 2}"><w:abstractNumId w:val="2"/><w:lvlOverride w:ilvl="0"><w:startOverride w:val="1"/></w:lvlOverride></w:num>""")
        }
        val numbering = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:numbering xmlns:w="$W">
<w:abstractNum w:abstractNumId="1"><w:multiLevelType w:val="hybridMultilevel"/><w:lvl w:ilvl="0"><w:start w:val="1"/><w:numFmt w:val="bullet"/><w:lvlText w:val="•"/><w:lvlJc w:val="left"/><w:pPr><w:ind w:left="720" w:hanging="360"/></w:pPr></w:lvl></w:abstractNum>
<w:abstractNum w:abstractNumId="2"><w:multiLevelType w:val="hybridMultilevel"/><w:lvl w:ilvl="0"><w:start w:val="1"/><w:numFmt w:val="decimal"/><w:lvlText w:val="%1."/><w:lvlJc w:val="left"/><w:pPr><w:ind w:left="720" w:hanging="360"/></w:pPr></w:lvl></w:abstractNum>
$nums
</w:numbering>"""

        ZipOutputStream(out).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", CONTENT_TYPES)
            put("_rels/.rels", ROOT_RELS)
            put("word/_rels/document.xml.rels", DOC_RELS)
            put("word/document.xml", document)
            put("word/styles.xml", STYLES_XML)
            put("word/numbering.xml", numbering)
        }
    }

    private fun runsXml(runs: List<Run>): String = buildString {
        for (r in runs.compact()) {
            append("<w:r>")
            if (r.bold || r.italic || r.underline) {
                append("<w:rPr>")
                if (r.bold) append("<w:b/>")
                if (r.italic) append("<w:i/>")
                if (r.underline) append("<w:u w:val=\"single\"/>")
                append("</w:rPr>")
            }
            r.text.split('\t').forEachIndexed { i, part ->
                if (i > 0) append("<w:tab/>")
                if (part.isNotEmpty()) append("<w:t xml:space=\"preserve\">").append(xmlEscape(part)).append("</w:t>")
            }
            append("</w:r>")
        }
    }

    private fun paragraph(p: Block.Para, numberedId: Int): String = buildString {
        append("<w:p>")
        when {
            p.heading > 0 -> append("<w:pPr><w:pStyle w:val=\"Heading${p.heading}\"/></w:pPr>")
            p.list == ListKind.BULLET -> append("<w:pPr><w:pStyle w:val=\"ListParagraph\"/><w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr></w:pPr>")
            p.list == ListKind.NUMBER -> append("<w:pPr><w:pStyle w:val=\"ListParagraph\"/><w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"$numberedId\"/></w:numPr></w:pPr>")
        }
        append(runsXml(p.runs))
        append("</w:p>")
    }

    private fun table(t: Block.Table): String = buildString {
        val cols = t.rows.maxOf { it.size }.coerceAtLeast(1)
        val colW = 9638 / cols
        append("<w:tbl><w:tblPr><w:tblStyle w:val=\"TableGrid\"/><w:tblW w:w=\"0\" w:type=\"auto\"/><w:tblBorders>")
        listOf("top", "left", "bottom", "right", "insideH", "insideV").forEach {
            append("<w:$it w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/>")
        }
        append("</w:tblBorders></w:tblPr><w:tblGrid>")
        repeat(cols) { append("<w:gridCol w:w=\"$colW\"/>") }
        append("</w:tblGrid>")
        for (row in t.rows) {
            append("<w:tr>")
            for (c in 0 until cols) {
                append("<w:tc><w:tcPr><w:tcW w:w=\"$colW\" w:type=\"dxa\"/></w:tcPr><w:p>")
                append(runsXml(row.getOrNull(c).orEmpty()))
                append("</w:p></w:tc>")
            }
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    private const val CONTENT_TYPES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/><Override PartName="/word/numbering.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml"/></Types>"""

    private const val ROOT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>"""

    private const val DOC_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering" Target="numbering.xml"/></Relationships>"""

    private val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="$W">
<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:eastAsia="Calibri" w:cs="Calibri"/><w:sz w:val="22"/><w:szCs w:val="22"/><w:lang w:val="it-IT"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after="120" w:line="276" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>
<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>
<w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/><w:pPr><w:keepNext/><w:spacing w:before="360" w:after="120"/><w:outlineLvl w:val="0"/></w:pPr><w:rPr><w:b/><w:sz w:val="36"/><w:szCs w:val="36"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/><w:pPr><w:keepNext/><w:spacing w:before="240" w:after="80"/><w:outlineLvl w:val="1"/></w:pPr><w:rPr><w:b/><w:sz w:val="30"/><w:szCs w:val="30"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Heading3"><w:name w:val="heading 3"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/><w:pPr><w:keepNext/><w:spacing w:before="200" w:after="60"/><w:outlineLvl w:val="2"/></w:pPr><w:rPr><w:b/><w:sz w:val="26"/><w:szCs w:val="26"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="ListParagraph"><w:name w:val="List Paragraph"/><w:basedOn w:val="Normal"/><w:qFormat/><w:pPr><w:spacing w:after="40"/><w:ind w:left="720"/></w:pPr></w:style>
<w:style w:type="table" w:styleId="TableGrid"><w:name w:val="Table Grid"/><w:tblPr><w:tblCellMar><w:left w:w="108" w:type="dxa"/><w:right w:w="108" w:type="dxa"/></w:tblCellMar></w:tblPr></w:style>
</w:styles>"""
}
