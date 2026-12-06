package com.kimera.craft.core.voice

import androidx.compose.ui.geometry.Rect
import com.kimera.craft.formats.pdf.ScanOcr
import com.kimera.craft.formats.pdf.TextLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class ResamplerTest {
    @Test fun stereo44kBecomesMono16kWithSameDurationAndPitch() {
        val inRate = 44_100
        val seconds = 2
        val freq = 440.0
        // stereo interlacciato, stesso segnale sui due canali
        val stereo = FloatArray(inRate * seconds * 2) { i -> (0.5 * sin(2 * PI * freq * (i / 2) / inRate)).toFloat() }
        val r = Resampler(16_000)
        val out = ArrayList<Float>()
        // a pezzi di dimensioni irregolari, come arrivano dal decoder
        var pos = 0
        var chunk = 1000
        while (pos < stereo.size) {
            val end = minOf(stereo.size, pos + chunk * 2)
            out += r.process(Resampler.downmix(stereo.copyOfRange(pos, end), 2), inRate).toList()
            pos = end
            chunk = if (chunk == 1000) 4410 else 1000
        }
        assertTrue("campioni ${out.size}", abs(out.size - 16_000 * seconds) <= 2)
        // stessa frequenza: conto gli attraversamenti dello zero (2 per periodo)
        var crossings = 0
        for (i in 1 until out.size) if ((out[i - 1] < 0) != (out[i] < 0)) crossings++
        val measured = crossings / 2.0 / seconds
        assertTrue("frequenza $measured", abs(measured - freq) < 3)
        // e niente salti tra un pezzo e l'altro
        val maxStep = (1 until out.size).maxOf { abs(out[it] - out[it - 1]) }
        assertTrue("salto $maxStep", maxStep < 0.1f)
        assertEquals(8, Resampler.toPcm16(floatArrayOf(0f, 1f, -1f, 0.5f)).size)
    }

    @Test fun ocrLinesBecomeParagraphs() {
        fun l(t: String, top: Float) = TextLine(t, Rect(0.1f, top, 0.9f, top + 0.02f), top + 0.016f, 0.02f, true)
        val paragraphs = ScanOcr.linesToParagraphs(
            listOf(
                l("Gentile cliente,", 0.10f),
                l("la fattura è in alle-", 0.15f),
                l("gato e va pagata entro", 0.172f),
                l("il 30 novembre.", 0.194f),
                l("Cordiali saluti", 0.26f),
            ),
        )
        assertEquals(listOf("Gentile cliente,", "la fattura è in allegato e va pagata entro il 30 novembre.", "Cordiali saluti"), paragraphs)
    }
}
