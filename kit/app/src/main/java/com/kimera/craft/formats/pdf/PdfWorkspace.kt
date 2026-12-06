package com.kimera.craft.formats.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/**
 * Copia di lavoro di un PDF aperto.
 *
 * Ogni modifica produce una nuova versione del file nella cartella di lavoro:
 * il file originale non viene toccato finché l'utente non salva, e "Annulla"
 * torna semplicemente alla versione precedente.
 */
class PdfWorkspace(private val dir: File) {

    var version by mutableIntStateOf(0)
        private set
    var pageCount by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf(false)
        private set
    val canUndo: Boolean get() = history.size > 1 && version >= 0

    /** true se ci sono modifiche non ancora salvate. */
    var dirty by mutableStateOf(false)
        private set

    private val history = ArrayDeque<File>()
    private var counter = 0
    private val mutex = Mutex()
    private var pfd: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private val cache = object : LruCache<String, Bitmap>(cacheBytes()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    val current: File get() = history.last()

    /** Apre [src]. Se il PDF è protetto serve [password]; la protezione viene rimossa nella copia di lavoro. */
    suspend fun open(src: File, password: String?) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val doc = load(src, password)
            doc.use {
                val first = nextFile()
                if (it.isEncrypted) {
                    it.isAllSecurityToBeRemoved = true
                    it.save(first)
                } else {
                    src.copyTo(first, overwrite = true)
                }
                history.clear()
                history.addLast(first)
            }
            reopenRenderer()
            dirty = false
        }
    }

    /** Applica una modifica al documento e ne crea una nuova versione. */
    suspend fun edit(block: EditScope.() -> Unit) = withContext(Dispatchers.IO) {
        mutex.withLock {
            busy = true
            try {
                val keep = mutableListOf<Closeable>()
                val doc = load(current, null)
                try {
                    EditScope(doc, keep).block()
                    val out = nextFile()
                    doc.save(out)
                    history.addLast(out)
                    while (history.size > MAX_HISTORY) history.removeFirst().delete()
                } finally {
                    doc.close()
                    keep.forEach { runCatching { it.close() } }
                }
                reopenRenderer()
                dirty = true
            } finally {
                busy = false
            }
        }
    }

    /** Esegue un'operazione in sola lettura sul documento corrente. */
    suspend fun <T> read(block: (PDDocument) -> T): T = withContext(Dispatchers.IO) {
        mutex.withLock { load(current, null).use(block) }
    }

    suspend fun undo() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (history.size <= 1) return@withLock
            history.removeLast().delete()
            reopenRenderer()
            dirty = true
        }
    }

    fun markSaved() {
        dirty = false
    }

    /** Dimensione della pagina così come viene mostrata (rotazione inclusa), in punti. */
    suspend fun pageAspect(index: Int): Float = withContext(Dispatchers.IO) {
        mutex.withLock {
            val r = renderer ?: return@withLock 0.707f
            r.openPage(index).use { it.width.toFloat() / it.height.toFloat() }
        }
    }

    suspend fun render(index: Int, widthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$version:$index:$widthPx"
        cache.get(key)?.let { return@withContext it }
        mutex.withLock {
            val r = renderer ?: return@withLock null
            if (index !in 0 until r.pageCount) return@withLock null
            r.openPage(index).use { page ->
                val w = widthPx.coerceIn(16, 4096)
                val h = (w.toFloat() * page.height / page.width).toInt().coerceIn(16, 6000)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                cache.put(key, bmp)
                bmp
            }
        }
    }

    fun close() {
        runCatching { renderer?.close() }
        runCatching { pfd?.close() }
        renderer = null
        pfd = null
        cache.evictAll()
        dir.deleteRecursively()
    }

    private fun reopenRenderer() {
        runCatching { renderer?.close() }
        runCatching { pfd?.close() }
        val fd = ParcelFileDescriptor.open(current, ParcelFileDescriptor.MODE_READ_ONLY)
        pfd = fd
        val r = PdfRenderer(fd)
        renderer = r
        cache.evictAll()
        pageCount = r.pageCount
        version++
    }

    private fun nextFile(): File = File(dir, "v${counter++}.pdf")

    class EditScope(val doc: PDDocument, private val keep: MutableList<Closeable>) {
        /** Tiene aperto [c] fino al salvataggio (serve per pagine importate da altri PDF). */
        fun <T : Closeable> keepOpen(c: T): T = c.also { keep += it }
    }

    companion object {
        private const val MAX_HISTORY = 25

        fun load(file: File, password: String?): PDDocument {
            val mem = MemoryUsageSetting.setupMixed(64L * 1024 * 1024)
            return if (password == null) PDDocument.load(file, mem) else PDDocument.load(file, password, mem)
        }

        private fun cacheBytes(): Int =
            (Runtime.getRuntime().maxMemory() / 6).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
}
