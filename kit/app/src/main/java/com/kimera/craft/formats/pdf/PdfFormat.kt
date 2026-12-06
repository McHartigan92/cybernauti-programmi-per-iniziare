package com.kimera.craft.formats.pdf

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.kimera.craft.core.DocumentFormat
import com.kimera.craft.core.EditorHost

object PdfFormat : DocumentFormat {
    override val id = "pdf"
    override val label = "PDF"
    override val icon: ImageVector get() = Icons.Filled.PictureAsPdf
    override val accent get() = com.kimera.craft.ui.theme.Feature.Pdf
    override val mimeTypes = listOf("application/pdf")
    override val extensions = listOf("pdf")

    @Composable
    override fun Editor(uri: Uri, name: String, host: EditorHost, action: String?) = PdfEditorScreen(uri, name, host, action)
}
