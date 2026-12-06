package com.kimera.craft.core.ai

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import kotlinx.coroutines.flow.collect

/**
 * L'IA che gira dentro il telefono (Gemini Nano tramite AICore): niente internet, niente chiavi,
 * i dati non escono dal telefono. C'è solo sui telefoni che la supportano.
 */
object DeviceAi {
    private var model: GenerativeModel? = null

    private fun client(): GenerativeModel = model ?: Generation.getClient().also { model = it }

    /** Uno di [FeatureStatus]: UNAVAILABLE, DOWNLOADABLE, DOWNLOADING, AVAILABLE. */
    suspend fun status(): Int = runCatching { client().checkStatus() }.getOrDefault(FeatureStatus.UNAVAILABLE)

    fun statusText(status: Int) = when (status) {
        FeatureStatus.AVAILABLE -> "Pronta: funziona offline"
        FeatureStatus.DOWNLOADABLE -> "Disponibile: va scaricata una volta (serve internet)"
        FeatureStatus.DOWNLOADING -> "Download in corso…"
        else -> "Non supportata da questo telefono"
    }

    /** Scarica il modello; [onProgress] riceve 0..1 (o -1 se la dimensione non è nota). */
    suspend fun download(onProgress: (Float) -> Unit) {
        var total = 0L
        client().download().collect { s ->
            when (s) {
                is DownloadStatus.DownloadStarted -> { total = s.bytesToDownload; onProgress(0f) }
                is DownloadStatus.DownloadProgress -> onProgress(if (total > 0) s.totalBytesDownloaded.toFloat() / total else -1f)
                is DownloadStatus.DownloadCompleted -> onProgress(1f)
                is DownloadStatus.DownloadFailed -> throw AiException("Download non riuscito: ${s.e.message}")
                else -> Unit
            }
        }
    }

    suspend fun stream(req: AiRequest, onText: (String) -> Unit): String {
        val m = client()
        when (status()) {
            FeatureStatus.AVAILABLE -> Unit
            FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING ->
                throw AiException("Il modello dell'IA del telefono non è ancora scaricato: scaricalo dalle impostazioni.")
            else -> throw AiException("Questo telefono non supporta l'IA offline (Gemini Nano).")
        }
        // il modello del telefono ha un contesto piccolo: si tiene l'inizio del contenuto
        val limitChars = (runCatching { m.getTokenLimit() }.getOrDefault(4000) * 3).coerceIn(2000, 24_000)
        val text = Ai.flatten(req, maxChars = limitChars - req.prompt.length - req.system.length - 200)
        val prompt = (req.system + "\n\n" + text).let { if (it.length > limitChars) it.take(limitChars) else it }
        val out = StringBuilder()
        try {
            m.generateContentStream(prompt).collect { r ->
                val piece = r.candidates.firstOrNull()?.text.orEmpty()
                // alcuni aggiornamenti contengono tutto il testo finora, altri solo l'aggiunta
                if (piece.startsWith(out)) { out.setLength(0); out.append(piece) } else out.append(piece)
                onText(out.toString())
            }
        } catch (e: AiException) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AiException("IA del telefono: ${e.message ?: "errore"}")
        }
        return out.toString()
    }
}
