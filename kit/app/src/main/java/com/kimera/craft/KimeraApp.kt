package com.kimera.craft

import android.app.Application
import com.kimera.craft.core.FormatRegistry
import com.kimera.craft.formats.audio.AudioFormat
import com.kimera.craft.formats.document.WordFormat
import com.kimera.craft.formats.image.ImageFormat
import com.kimera.craft.formats.pdf.PdfFormat
import com.kimera.craft.formats.text.TextFormat
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class KimeraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)

        // Ogni tipo di file supportato è un modulo registrato qui.
        // Per aggiungere un nuovo formato basta implementare DocumentFormat e registrarlo.
        FormatRegistry.register(PdfFormat)
        FormatRegistry.register(WordFormat)
        FormatRegistry.register(ImageFormat)
        FormatRegistry.register(AudioFormat)
        FormatRegistry.register(TextFormat)
    }
}
