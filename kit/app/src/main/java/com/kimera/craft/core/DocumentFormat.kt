package com.kimera.craft.core

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector

/** Servizi che l'app offre a un editor di formato. */
interface EditorHost {
    /** Chiude l'editor e torna alla home. */
    fun close()

    /** Apre un altro documento (es. il PDF appena generato da una conversione). */
    fun open(uri: Uri, name: String, mime: String?)

    /** Apre le impostazioni (es. per collegare Claude) sopra l'editor, senza chiuderlo. */
    fun openSettings()
}

/**
 * Un tipo di file gestito da CyberNautiKit.
 *
 * L'app non conosce i dettagli dei singoli formati: chiede al [FormatRegistry]
 * quale modulo sa gestire un file e gli passa il controllo tramite [Editor].
 */
interface DocumentFormat {
    /** Identificatore stabile, es. "pdf". */
    val id: String

    /** Nome mostrato all'utente, es. "PDF". */
    val label: String

    val icon: ImageVector

    /** Colore neon della funzione (lo stesso della sua lama nel logo). */
    val accent: androidx.compose.ui.graphics.Color get() = com.kimera.craft.ui.theme.Kimera.Orange

    /** MIME type gestiti (usati anche dal selettore file di sistema). Sono ammessi i wildcard, es. image/(asterisco). */
    val mimeTypes: List<String>

    /** MIME type mostrati nel selettore file (di solito uguali a [mimeTypes]). */
    val pickerMimeTypes: List<String> get() = mimeTypes

    /** Estensioni gestite, senza punto, usate quando il MIME type non è affidabile. */
    val extensions: List<String>

    fun matches(mime: String?, name: String?): Boolean {
        val m = mime?.lowercase()
        if (m != null && m != "application/octet-stream") {
            if (mimeTypes.any { pattern ->
                    if (pattern.endsWith("/*")) m.startsWith(pattern.dropLast(1)) else m == pattern
                }) return true
        }
        val ext = name?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return ext.isNotEmpty() && ext in extensions
    }

    /**
     * Schermata dell'editor. [action] è lo strumento da avviare subito (es. "sign", "split", "readonly"),
     * scelto dalla lama del coltellino; null = apertura normale.
     */
    @Composable
    fun Editor(uri: Uri, name: String, host: EditorHost, action: String?)
}

object FormatRegistry {
    private val formats = mutableListOf<DocumentFormat>()

    val all: List<DocumentFormat> get() = formats

    fun register(format: DocumentFormat) {
        if (formats.none { it.id == format.id }) formats += format
    }

    fun find(mime: String?, name: String?): DocumentFormat? =
        formats.firstOrNull { it.matches(mime, name) }

    fun byId(id: String): DocumentFormat? = formats.firstOrNull { it.id == id }

    /** Tutti i MIME type supportati, per il selettore file di sistema. */
    val allMimeTypes: Array<String> get() = formats.flatMap { it.pickerMimeTypes }.distinct().toTypedArray()
}
