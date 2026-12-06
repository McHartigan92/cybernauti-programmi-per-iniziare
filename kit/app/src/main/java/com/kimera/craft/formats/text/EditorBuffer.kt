package com.kimera.craft.formats.text

import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Come era codificato il file, per riscriverlo allo stesso modo. */
data class TextEncoding(val charset: Charset, val bom: Boolean, val lineSeparator: String) {
    val label: String
        get() = charset.displayName().uppercase() + (if (bom) " BOM" else "") +
            " · " + when (lineSeparator) { "\r\n" -> "CRLF"; "\r" -> "CR"; else -> "LF" }

    companion object {
        val DEFAULT = TextEncoding(Charsets.UTF_8, false, "\n")
    }
}

object TextCodec {
    class BinaryFileException : Exception("Il file sembra binario, non è testo modificabile")

    fun decode(bytes: ByteArray): Pair<String, TextEncoding> {
        val (charset, bom, skip) = when {
            bytes.startsWith(0xEF, 0xBB, 0xBF) -> Triple(Charsets.UTF_8, true, 3)
            bytes.startsWith(0xFF, 0xFE) -> Triple(Charsets.UTF_16LE, true, 2)
            bytes.startsWith(0xFE, 0xFF) -> Triple(Charsets.UTF_16BE, true, 2)
            else -> Triple(null, false, 0)
        }
        if (charset == null && bytes.take(8192).any { it == 0.toByte() }) throw BinaryFileException()

        val text = if (charset != null) {
            String(bytes, skip, bytes.size - skip, charset)
        } else {
            try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString()
            } catch (e: CharacterCodingException) {
                return decodeWith(bytes, Charset.forName("windows-1252"))
            }
        }
        return normalize(text, charset ?: Charsets.UTF_8, bom)
    }

    private fun decodeWith(bytes: ByteArray, cs: Charset) = normalize(String(bytes, cs), cs, false)

    private fun normalize(raw: String, cs: Charset, bom: Boolean): Pair<String, TextEncoding> {
        val sep = when {
            raw.contains("\r\n") -> "\r\n"
            raw.contains('\r') -> "\r"
            else -> "\n"
        }
        val text = raw.replace("\r\n", "\n").replace('\r', '\n')
        return text to TextEncoding(cs, bom, sep)
    }

    fun encode(text: String, enc: TextEncoding): ByteArray {
        val body = (if (enc.lineSeparator == "\n") text else text.replace("\n", enc.lineSeparator)).toByteArray(enc.charset)
        if (!enc.bom) return body
        val bom = when (enc.charset) {
            Charsets.UTF_8 -> byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
            Charsets.UTF_16LE -> byteArrayOf(0xFF.toByte(), 0xFE.toByte())
            Charsets.UTF_16BE -> byteArrayOf(0xFE.toByte(), 0xFF.toByte())
            else -> byteArrayOf()
        }
        return bom + body
    }

    private fun ByteArray.startsWith(vararg b: Int) = size >= b.size && b.indices.all { this[it] == b[it].toByte() }
}

/** Un file aperto in una scheda dell'editor, con la sua cronologia di annullamento. */
class EditorBuffer(uri: Uri?, name: String, text: String, val encoding: TextEncoding) {
    var uri by mutableStateOf(uri)
    var name by mutableStateOf(name)
    var value by mutableStateOf(TextFieldValue(text))
        private set
    var savedText by mutableStateOf(text)

    /** In sola lettura il testo si legge, si cerca e si copia, ma non si modifica. */
    var readOnly by mutableStateOf(false)
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    val dirty: Boolean get() = value.text != savedText
    val language: Language get() = Languages.forName(name)

    /** Unità di rientro: tabulazione se il file la usa già, altrimenti 4 spazi. */
    val indentUnit: String by lazy {
        val tabs = Regex("(?m)^\t").findAll(text).count()
        val spaces = Regex("(?m)^ {2,}").findAll(text).count()
        if (tabs > spaces) "\t" else "    "
    }

    private val undoStack = ArrayDeque<TextFieldValue>()
    private val redoStack = ArrayDeque<TextFieldValue>()
    private var lastEdit = 0L
    /** Il prossimo cambiamento inizia un nuovo passo di annullamento. */
    private var breakNext = true

    fun update(new: TextFieldValue) {
        if (new.text != value.text) {
            val now = SystemClock.uptimeMillis()
            // raggruppa le battiture ravvicinate in un solo passo di annullamento
            if (breakNext || undoStack.isEmpty() || now - lastEdit > 800 || new.text.length - value.text.length !in -1..1) {
                undoStack.addLast(value)
                if (undoStack.size > 500) undoStack.removeFirst()
            }
            lastEdit = now
            breakNext = false
            redoStack.clear()
        }
        value = new
        refresh()
    }

    /** Sostituisce la selezione con [insert] (o lo inserisce al cursore). */
    fun insert(insert: String) {
        val v = value
        val s = v.selection.min
        val e = v.selection.max
        breakNext = true
        update(TextFieldValue(v.text.replaceRange(s, e, insert), TextRange(s + insert.length)))
    }

    fun select(start: Int, end: Int = start) {
        value = value.copy(selection = TextRange(start.coerceIn(0, value.text.length), end.coerceIn(0, value.text.length)))
    }

    fun replaceAll(text: String) {
        breakNext = true
        update(TextFieldValue(text, TextRange(value.selection.min.coerceAtMost(text.length))))
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(value)
        value = prev
        breakNext = true
        refresh()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(value)
        value = next
        breakNext = true
        refresh()
    }

    private fun refresh() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }
}

/** Ricerca nel testo: semplice o con espressione regolare. */
object TextSearch {
    fun find(text: String, query: String, matchCase: Boolean, regex: Boolean, limit: Int = 5000): Result<List<IntRange>> = runCatching {
        if (query.isEmpty()) return@runCatching emptyList()
        val options = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
        val re = if (regex) Regex(query, options + RegexOption.MULTILINE) else Regex(Regex.escape(query), options)
        re.findAll(text).filter { !it.range.isEmpty() }.take(limit).map { it.range }.toList()
    }

    fun replaceAll(text: String, query: String, replacement: String, matchCase: Boolean, regex: Boolean): String {
        val options = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
        return if (regex) {
            Regex(query, options + RegexOption.MULTILINE).replace(text, replacement)
        } else {
            Regex(Regex.escape(query), options).replace(text, Regex.escapeReplacement(replacement))
        }
    }

    /** Sostituisce una singola occorrenza (con riferimenti $1 se è una regex). */
    fun replaceOne(text: String, range: IntRange, query: String, replacement: String, matchCase: Boolean, regex: Boolean): String {
        val found = text.substring(range.first, range.last + 1)
        val rep = if (regex) {
            val options = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
            Regex(query, options + RegexOption.MULTILINE).replaceFirst(found, replacement)
        } else {
            replacement
        }
        return text.replaceRange(range.first, range.last + 1, rep)
    }
}
