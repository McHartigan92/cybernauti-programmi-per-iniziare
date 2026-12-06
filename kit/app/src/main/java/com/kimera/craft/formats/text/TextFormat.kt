package com.kimera.craft.formats.text

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.kimera.craft.core.DocumentFormat
import com.kimera.craft.core.EditorHost

/** Testo semplice e codice sorgente, con un editor in stile editor di codice. */
object TextFormat : DocumentFormat {
    override val id = "text"
    override val label = "Testo e codice"
    override val icon: ImageVector get() = Icons.Filled.Code
    override val accent get() = com.kimera.craft.ui.theme.Feature.Code
    override val mimeTypes = listOf(
        "text/*", "application/json", "application/xml", "application/javascript", "application/x-javascript",
        "application/x-sh", "application/x-yaml", "application/yaml", "application/toml", "application/sql",
        "application/x-python", "application/x-kotlin",
    )
    override val extensions: List<String> = (Languages.allExtensions + setOf("gradle", "gitignore", "dockerfile", "makefile", "bat", "ps1", "lua", "r", "dart", "vue", "svelte")).toList()

    /** Molti file di codice vengono segnalati come "binari generici": li rendiamo selezionabili. */
    override val pickerMimeTypes = mimeTypes + "application/octet-stream"

    @Composable
    override fun Editor(uri: Uri, name: String, host: EditorHost, action: String?) = CodeEditorScreen(uri, name, host, action)
}
