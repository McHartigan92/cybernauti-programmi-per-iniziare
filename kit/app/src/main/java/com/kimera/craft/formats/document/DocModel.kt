package com.kimera.craft.formats.document

/** Pezzo di testo con la stessa formattazione. */
data class Run(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
) {
    fun sameStyle(o: Run) = bold == o.bold && italic == o.italic && underline == o.underline
}

enum class ListKind { NONE, BULLET, NUMBER }

sealed interface Block {
    /** Paragrafo. [heading] 0 = normale, 1..3 = titoli. */
    data class Para(val runs: List<Run>, val heading: Int = 0, val list: ListKind = ListKind.NONE) : Block {
        val text: String get() = runs.joinToString("") { it.text }
    }

    /** Tabella: righe di celle, ogni cella è un elenco di run. */
    data class Table(val rows: List<List<List<Run>>>) : Block
}

/**
 * Documento di testo formattato, indipendente dal formato del file (DOCX, ODT…).
 * [lost] elenca gli elementi del file originale che il modello non conserva (immagini, note…).
 */
data class DocModel(val blocks: List<Block>, val lost: Set<String> = emptySet()) {
    companion object {
        val EMPTY = DocModel(listOf(Block.Para(emptyList())))
    }
}

/** Unisce i run consecutivi con la stessa formattazione e scarta quelli vuoti. */
fun List<Run>.compact(): List<Run> {
    val out = ArrayList<Run>()
    for (r in this) {
        if (r.text.isEmpty()) continue
        val last = out.lastOrNull()
        if (last != null && last.sameStyle(r)) out[out.lastIndex] = last.copy(text = last.text + r.text) else out += r
    }
    return out
}

/**
 * Formato di modifica leggero, una riga per paragrafo:
 *
 *     # Titolo 1   ## Titolo 2   ### Titolo 3
 *     - elenco puntato           1. elenco numerato
 *     **grassetto**  *corsivo*  __sottolineato__
 *     | cella | cella |          (riga di tabella)
 */
object Markup {

    fun toMarkup(doc: DocModel): String = buildString {
        var number = 0
        doc.blocks.forEachIndexed { i, b ->
            if (i > 0) append('\n')
            when (b) {
                is Block.Para -> {
                    number = if (b.list == ListKind.NUMBER) number + 1 else 0
                    when {
                        b.heading > 0 -> append("#".repeat(b.heading.coerceAtMost(3))).append(' ')
                        b.list == ListKind.BULLET -> append("- ")
                        b.list == ListKind.NUMBER -> append(number).append(". ")
                    }
                    append(inline(b.runs))
                }
                is Block.Table -> b.rows.forEachIndexed { ri, row ->
                    if (ri > 0) append('\n')
                    append("| ")
                    append(row.joinToString(" | ") { cell -> inline(cell).replace("|", "/") })
                    append(" |")
                }
            }
        }
    }

    private fun inline(runs: List<Run>): String = buildString {
        for (r in runs.compact()) {
            val t = r.text.replace('\n', ' ')
            // gli spazi restano fuori dai marcatori, così "**ciao** mondo" si rilegge uguale
            val core = t.trim()
            if (core.isEmpty() || (!r.bold && !r.italic && !r.underline)) { append(t); continue }
            append(t.substring(0, t.indexOf(core)))
            if (r.underline) append("__")
            if (r.bold) append("**")
            if (r.italic) append("*")
            append(core)
            if (r.italic) append("*")
            if (r.bold) append("**")
            if (r.underline) append("__")
            append(t.substring(t.indexOf(core) + core.length))
        }
    }

    private val tableRow = Regex("^\\s*\\|.*\\|\\s*$")
    private val tableSeparator = Regex("^\\s*\\|[\\s:|-]+\\|\\s*$")
    private val numbered = Regex("^\\d+[.)]\\s+")

    fun parse(text: String): DocModel {
        val blocks = ArrayList<Block>()
        var table: MutableList<List<List<Run>>>? = null
        fun flushTable() {
            table?.let { if (it.isNotEmpty()) blocks += Block.Table(it.toList()) }
            table = null
        }
        for (line in text.split('\n')) {
            if (tableRow.matches(line)) {
                if (tableSeparator.matches(line) && line.contains('-')) continue
                val cells = line.trim().removePrefix("|").removeSuffix("|").split('|').map { parseInline(it.trim()) }
                (table ?: mutableListOf<List<List<Run>>>().also { table = it }) += cells
                continue
            }
            flushTable()
            val heading = Regex("^(#{1,3})\\s+").find(line)
            blocks += when {
                heading != null -> Block.Para(parseInline(line.substring(heading.range.last + 1)), heading = heading.groupValues[1].length)
                line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") ->
                    Block.Para(parseInline(line.substring(2)), list = ListKind.BULLET)
                numbered.containsMatchIn(line) -> Block.Para(parseInline(line.replaceFirst(numbered, "")), list = ListKind.NUMBER)
                else -> Block.Para(parseInline(line))
            }
        }
        flushTable()
        if (blocks.isEmpty()) blocks += Block.Para(emptyList())
        return DocModel(blocks)
    }

    fun parseInline(s: String): List<Run> {
        val runs = ArrayList<Run>()
        var bold = false
        var italic = false
        var underline = false
        val buf = StringBuilder()
        fun flush() {
            if (buf.isNotEmpty()) runs += Run(buf.toString(), bold, italic, underline)
            buf.clear()
        }
        var i = 0
        while (i < s.length) {
            when {
                s.startsWith("**", i) && (bold || s.indexOf("**", i + 2) > i + 2) -> { flush(); bold = !bold; i += 2 }
                s.startsWith("__", i) && (underline || s.indexOf("__", i + 2) > i + 2) -> { flush(); underline = !underline; i += 2 }
                s[i] == '*' && (italic || s.indexOf('*', i + 1) > i + 1) -> { flush(); italic = !italic; i += 1 }
                else -> { buf.append(s[i]); i++ }
            }
        }
        flush()
        return runs.compact()
    }
}
