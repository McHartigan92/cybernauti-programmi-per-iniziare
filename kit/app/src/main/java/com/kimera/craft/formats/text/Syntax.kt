package com.kimera.craft.formats.text

/** Categoria di un frammento di testo, usata per colorarlo. */
enum class Tok { KEYWORD, TYPE, STRING, NUMBER, COMMENT, FUNCTION, TAG, ATTR, HEADING }

data class TokSpan(val start: Int, val end: Int, val tok: Tok)

enum class SyntaxMode { CODE, MARKUP, MARKDOWN, PLAIN }

data class Language(
    val name: String,
    val extensions: Set<String>,
    val keywords: Set<String> = emptySet(),
    val lineComments: List<String> = emptyList(),
    val blockComment: Pair<String, String>? = null,
    val quotes: String = "\"'",
    /** Virgolette che possono andare a capo (es. ` in JavaScript). */
    val multilineQuotes: String = "",
    val tripleQuotes: Boolean = false,
    val mode: SyntaxMode = SyntaxMode.CODE,
    /** Stringhe seguite da ":" sono chiavi (JSON). */
    val keyStrings: Boolean = false,
    val ignoreCase: Boolean = false,
    /** Righe che terminano con ":" aumentano il rientro (Python, YAML). */
    val colonIndent: Boolean = false,
)

object Languages {
    private fun kw(s: String) = s.trim().split(Regex("\\s+")).toSet()

    private val cLike = "if else for while do switch case default break continue return goto sizeof typedef struct union enum " +
        "static const volatile extern inline void char short int long float double signed unsigned bool true false NULL nullptr"

    val PLAIN = Language("Testo", setOf("txt", "text", "log"), mode = SyntaxMode.PLAIN)

    val all: List<Language> = listOf(
        Language(
            "Kotlin", setOf("kt", "kts"),
            kw(
                "package import class interface object fun val var if else when for while do return break continue " +
                    "try catch finally throw in is as null true false this super override open abstract sealed data enum " +
                    "private protected internal public companion lateinit by init constructor suspend inline reified typealias const vararg",
            ),
            listOf("//"), "/*" to "*/", multilineQuotes = "", tripleQuotes = true,
        ),
        Language(
            "Java", setOf("java"),
            kw(
                "package import class interface enum extends implements new if else for while do switch case default return break " +
                    "continue try catch finally throw throws this super null true false static final abstract public private protected " +
                    "void int long short byte char boolean float double var record synchronized volatile transient instanceof",
            ),
            listOf("//"), "/*" to "*/",
        ),
        Language("C / C++", setOf("c", "h", "cpp", "cc", "cxx", "hpp", "hh", "ino"),
            kw("$cLike class namespace using template typename public private protected virtual override new delete this auto #include #define"),
            listOf("//"), "/*" to "*/"),
        Language("C#", setOf("cs"),
            kw("using namespace class interface struct enum public private protected internal static readonly const new if else for foreach " +
                "while do switch case default return break continue try catch finally throw this base null true false var void int string bool " +
                "async await override virtual abstract sealed get set"),
            listOf("//"), "/*" to "*/"),
        Language(
            "JavaScript / TypeScript", setOf("js", "mjs", "cjs", "jsx", "ts", "tsx"),
            kw(
                "var let const function return if else for while do switch case default break continue new delete typeof instanceof " +
                    "in of try catch finally throw class extends super this null undefined true false import export from as async await " +
                    "yield interface type enum implements public private protected readonly",
            ),
            listOf("//"), "/*" to "*/", quotes = "\"'`", multilineQuotes = "`",
        ),
        Language(
            "Python", setOf("py", "pyw"),
            kw(
                "def class return if elif else for while break continue pass import from as try except finally raise with lambda " +
                    "yield global nonlocal assert del in is not and or None True False async await self",
            ),
            listOf("#"), tripleQuotes = true, colonIndent = true,
        ),
        Language("Shell", setOf("sh", "bash", "zsh", "env"),
            kw("if then else elif fi for while until do done case esac function return in export local echo exit set unset source"),
            listOf("#")),
        Language("Go", setOf("go"),
            kw("package import func var const type struct interface map chan if else for range switch case default return break " +
                "continue go defer select fallthrough nil true false"),
            listOf("//"), "/*" to "*/", quotes = "\"'`", multilineQuotes = "`"),
        Language("Rust", setOf("rs"),
            kw("fn let mut const static struct enum impl trait pub use mod crate self super if else match for while loop return " +
                "break continue as ref move where unsafe async await dyn true false Some None Ok Err"),
            listOf("//"), "/*" to "*/", quotes = "\""),
        Language("Swift", setOf("swift"),
            kw("import class struct enum protocol extension func var let if else guard for while repeat switch case default return " +
                "break continue in try catch throw throws nil true false self public private internal static"),
            listOf("//"), "/*" to "*/"),
        Language("PHP", setOf("php"),
            kw("function class public private protected static return if else elseif foreach for while echo new null true false array use namespace"),
            listOf("//", "#"), "/*" to "*/"),
        Language("Ruby", setOf("rb"),
            kw("def class module end if elsif else unless while until for in do return yield begin rescue ensure nil true false self require"),
            listOf("#")),
        Language(
            "SQL", setOf("sql"),
            kw(
                "select from where insert into values update set delete create table drop alter add index primary key foreign references " +
                    "join left right inner outer on group by order having limit offset as and or not null is in like between distinct union " +
                    "count sum avg min max case when then else end",
            ),
            listOf("--"), "/*" to "*/", ignoreCase = true,
        ),
        Language("JSON", setOf("json", "geojson"), kw("true false null"), keyStrings = true, quotes = "\""),
        Language("YAML", setOf("yml", "yaml"), kw("true false null yes no"), listOf("#"), colonIndent = true),
        Language("TOML / INI", setOf("toml", "ini", "cfg", "conf", "properties"), kw("true false"), listOf("#", ";")),
        Language("CSS", setOf("css", "scss", "less"), kw("important"), blockComment = "/*" to "*/"),
        Language("HTML / XML", setOf("html", "htm", "xml", "svg", "xhtml", "plist", "xsd", "xsl"), mode = SyntaxMode.MARKUP),
        Language("Markdown", setOf("md", "markdown"), mode = SyntaxMode.MARKDOWN),
        Language("CSV", setOf("csv", "tsv"), mode = SyntaxMode.PLAIN),
        PLAIN,
    )

    fun forName(name: String): Language {
        val ext = name.substringAfterLast('.', "").lowercase()
        return all.firstOrNull { ext in it.extensions } ?: PLAIN
    }

    val allExtensions: Set<String> get() = all.flatMap { it.extensions }.toSet()
}

object Highlighter {
    /** Oltre questa lunghezza non si colora, per restare fluidi. */
    const val MAX_CHARS = 200_000

    fun tokenize(text: String, lang: Language): List<TokSpan> {
        if (text.length > MAX_CHARS) return emptyList()
        return when (lang.mode) {
            SyntaxMode.CODE -> code(text, lang)
            SyntaxMode.MARKUP -> markup(text)
            SyntaxMode.MARKDOWN -> markdown(text)
            SyntaxMode.PLAIN -> emptyList()
        }
    }

    private fun isIdStart(c: Char) = c.isLetter() || c == '_' || c == '$'
    private fun isId(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

    private fun code(t: String, lang: Language): List<TokSpan> {
        val out = ArrayList<TokSpan>()
        val n = t.length
        val keywords = if (lang.ignoreCase) lang.keywords.map { it.lowercase() }.toSet() else lang.keywords
        var i = 0
        while (i < n) {
            val c = t[i]
            val block = lang.blockComment
            if (block != null && t.startsWith(block.first, i)) {
                val end = t.indexOf(block.second, i + block.first.length).let { if (it < 0) n else it + block.second.length }
                out += TokSpan(i, end, Tok.COMMENT); i = end; continue
            }
            val lc = lang.lineComments.firstOrNull { t.startsWith(it, i) }
            if (lc != null) {
                val end = t.indexOf('\n', i).let { if (it < 0) n else it }
                out += TokSpan(i, end, Tok.COMMENT); i = end; continue
            }
            if (lang.tripleQuotes && (t.startsWith("\"\"\"", i) || t.startsWith("'''", i))) {
                val q = t.substring(i, i + 3)
                val end = t.indexOf(q, i + 3).let { if (it < 0) n else it + 3 }
                out += TokSpan(i, end, Tok.STRING); i = end; continue
            }
            if (c in lang.quotes) {
                var j = i + 1
                while (j < n) {
                    val d = t[j]
                    if (d == '\\') { j += 2; continue }
                    if (d == c) { j++; break }
                    if (d == '\n' && c !in lang.multilineQuotes) break
                    j++
                }
                j = j.coerceAtMost(n)
                var tok = Tok.STRING
                if (lang.keyStrings) {
                    var k = j
                    while (k < n && (t[k] == ' ' || t[k] == '\t')) k++
                    if (k < n && t[k] == ':') tok = Tok.ATTR
                }
                out += TokSpan(i, j, tok); i = j; continue
            }
            if (c.isDigit() && (i == 0 || !isId(t[i - 1]))) {
                var j = i + 1
                while (j < n && (t[j].isLetterOrDigit() || t[j] == '.' || t[j] == '_')) j++
                out += TokSpan(i, j, Tok.NUMBER); i = j; continue
            }
            if (c == '@' && i + 1 < n && isIdStart(t[i + 1])) {
                var j = i + 1
                while (j < n && isId(t[j])) j++
                out += TokSpan(i, j, Tok.TYPE); i = j; continue
            }
            if (isIdStart(c) || (c == '#' && i + 1 < n && t[i + 1].isLetter() && "#include" in lang.keywords)) {
                var j = i + 1
                while (j < n && isId(t[j])) j++
                val word = t.substring(i, j)
                val key = if (lang.ignoreCase) word.lowercase() else word
                var k = j
                while (k < n && t[k] == ' ') k++
                val tok = when {
                    key in keywords -> Tok.KEYWORD
                    k < n && t[k] == '(' -> Tok.FUNCTION
                    word[0].isUpperCase() && word.length > 1 -> Tok.TYPE
                    else -> null
                }
                if (tok != null) out += TokSpan(i, j, tok)
                i = j; continue
            }
            i++
        }
        return out
    }

    private fun markup(t: String): List<TokSpan> {
        val out = ArrayList<TokSpan>()
        val n = t.length
        var i = 0
        while (i < n) {
            if (t.startsWith("<!--", i)) {
                val end = t.indexOf("-->", i + 4).let { if (it < 0) n else it + 3 }
                out += TokSpan(i, end, Tok.COMMENT); i = end; continue
            }
            if (t[i] == '<') {
                var j = i + 1
                if (j < n && (t[j] == '/' || t[j] == '?' || t[j] == '!')) j++
                while (j < n && (t[j].isLetterOrDigit() || t[j] in ":-_.")) j++
                out += TokSpan(i, j, Tok.TAG)
                // attributi fino a ">"
                while (j < n && t[j] != '>' && t[j] != '<') {
                    val c = t[j]
                    when {
                        c == '"' || c == '\'' -> {
                            val end = t.indexOf(c, j + 1).let { if (it < 0) n else it + 1 }
                            out += TokSpan(j, end, Tok.STRING); j = end
                        }
                        c.isLetter() -> {
                            var k = j
                            while (k < n && (t[k].isLetterOrDigit() || t[k] in ":-_.")) k++
                            out += TokSpan(j, k, Tok.ATTR); j = k
                        }
                        c == '/' || c == '?' -> { out += TokSpan(j, j + 1, Tok.TAG); j++ }
                        else -> j++
                    }
                }
                if (j < n && t[j] == '>') { out += TokSpan(j, j + 1, Tok.TAG); j++ }
                i = j; continue
            }
            if (t[i] == '&') {
                val semi = t.indexOf(';', i)
                if (semi in (i + 2)..(i + 10)) { out += TokSpan(i, semi + 1, Tok.NUMBER); i = semi + 1; continue }
            }
            i++
        }
        return out
    }

    private val inlineCode = Regex("`[^`\n]+`")
    private val strong = Regex("(\\*\\*|__)[^\n]+?\\1")
    private val link = Regex("!?\\[[^\\]\n]*]\\([^)\n]*\\)")

    private fun markdown(t: String): List<TokSpan> {
        val out = ArrayList<TokSpan>()
        var pos = 0
        var fenced = false
        for (line in t.split('\n')) {
            val end = pos + line.length
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("```") -> { fenced = !fenced; out += TokSpan(pos, end, Tok.STRING) }
                fenced -> out += TokSpan(pos, end, Tok.STRING)
                trimmed.startsWith("#") -> out += TokSpan(pos, end, Tok.HEADING)
                trimmed.startsWith(">") -> out += TokSpan(pos, end, Tok.COMMENT)
                else -> {
                    Regex("^\\s*([-*+]|\\d+[.)])\\s").find(line)?.let { m ->
                        out += TokSpan(pos + m.groups[1]!!.range.first, pos + m.groups[1]!!.range.last + 1, Tok.KEYWORD)
                    }
                    inlineCode.findAll(line).forEach { out += TokSpan(pos + it.range.first, pos + it.range.last + 1, Tok.STRING) }
                    strong.findAll(line).forEach { out += TokSpan(pos + it.range.first, pos + it.range.last + 1, Tok.KEYWORD) }
                    link.findAll(line).forEach { out += TokSpan(pos + it.range.first, pos + it.range.last + 1, Tok.ATTR) }
                }
            }
            pos = end + 1
        }
        return out
    }
}
