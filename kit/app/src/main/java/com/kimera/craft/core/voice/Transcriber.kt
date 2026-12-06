package com.kimera.craft.core.voice

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue

class TranscriptionException(message: String, val onDeviceUnavailable: Boolean = false) : Exception(message)

/**
 * Trascrizione continua: riceve l'audio (PCM 16 kHz mono) man mano, lo passa al riconoscimento vocale
 * di Android e, se il riconoscitore chiude la sessione prima della fine (pause lunghe, limiti interni),
 * ne apre subito un'altra che riprende dal punto esatto. Così viene trascritto tutto il messaggio.
 *
 * Richiede Android 13+ (riconoscimento da una sorgente audio fornita dall'app).
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class LiveTranscriber(
    private val context: Context,
    private val onDevice: Boolean,
    /** Testo complessivo finora (frasi confermate + frase in corso), chiamato sul thread principale. */
    private val onText: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val queue = LinkedBlockingQueue<ByteArray>()
    private val segments = mutableListOf<String>()
    private var partial = ""

    @Volatile private var out: OutputStream? = null
    @Volatile private var eofWritten = false
    @Volatile private var closed = false
    @Volatile private var inputDone = false
    private var recognizer: SpeechRecognizer? = null
    private var readSide: ParcelFileDescriptor? = null
    private var session = 0
    private var failuresInARow = 0
    private val result = CompletableDeferred<String>()
    private var fatal: TranscriptionException? = null

    fun start() {
        main.post { startSession() }
        Thread(::writeLoop, "trascrizione").start()
    }

    /** Aggiunge audio (PCM 16 bit little endian). */
    fun feed(pcm: ByteArray) {
        if (!closed && pcm.isNotEmpty()) queue.put(pcm)
    }

    /** L'audio è finito: la trascrizione si conclude dopo l'ultimo pezzo. */
    fun finishInput() {
        if (inputDone) return
        inputDone = true
        queue.put(EOF)
    }

    /** Attende la fine e restituisce il testo; lancia [TranscriptionException] se non è stato possibile trascrivere. */
    suspend fun await(): String {
        val text = result.await()
        fatal?.let { if (text.isBlank()) throw it }
        return text
    }

    fun cancel() {
        closed = true
        queue.put(EOF)
        main.post { finish() }
    }

    private fun text(): String = (segments + listOf(partial)).filter { it.isNotBlank() }.joinToString(" ").trim()

    private fun writeLoop() {
        while (!closed) {
            val chunk = queue.take()
            if (chunk === EOF) {
                eofWritten = true
                runCatching { out?.close() } // il riconoscitore vede la fine dell'audio
                return
            }
            var written = false
            var waited = 0
            while (!written && !closed) {
                val o = out
                if (o == null) {
                    Thread.sleep(20); waited += 20
                    if (waited > 20_000) return // nessuna sessione da 20 s: si arrende
                    continue
                }
                try {
                    o.write(chunk); written = true
                } catch (e: IOException) {
                    // la sessione si è chiusa mentre scrivevamo: si aspetta la prossima e si riprova lo stesso pezzo
                    if (out === o) out = null
                    Thread.sleep(20)
                }
            }
        }
    }

    private fun intent(source: ParcelFileDescriptor) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, onDevice)
        putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, source)
        putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
        putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, VoiceRecorder.RATE)
        // una sessione unica divisa in frasi, fino alla fine dell'audio
        putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
        // non chiudere alle pause brevi
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 10_000L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 10_000L)
    }

    private fun startSession() {
        if (closed || result.isCompleted) return
        teardown()
        val id = ++session
        val pipe = ParcelFileDescriptor.createPipe()
        readSide = pipe[0]
        val r = if (onDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(Listener(id))
        r.startListening(intent(pipe[0]))
        val stream = ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])
        if (eofWritten) runCatching { stream.close() } else out = stream
    }

    private fun best(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()

    private inner class Listener(val id: Int) : RecognitionListener {
        private fun current() = id == session && !closed

        override fun onSegmentResults(segmentResults: Bundle) {
            if (!current()) return
            best(segmentResults).takeIf { it.isNotEmpty() }?.let { segments += it }
            partial = ""
            failuresInARow = 0
            onText(text())
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!current()) return
            partial = best(partialResults)
            onText(text())
        }

        override fun onResults(results: Bundle?) {
            if (!current()) return
            best(results).takeIf { it.isNotEmpty() }?.let { segments += it }
            partial = ""
            onText(text())
            sessionEnded(null)
        }

        override fun onEndOfSegmentedSession() {
            if (current()) sessionEnded(null)
        }

        override fun onError(error: Int) {
            if (current()) sessionEnded(error)
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun sessionEnded(error: Int?) {
        // una frase rimasta "in corso" quando la sessione si chiude va comunque tenuta
        if (partial.isNotBlank()) { segments += partial; partial = "" }
        out = null
        val languageMissing = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
        if (languageMissing && segments.isEmpty()) {
            fatal = TranscriptionException("Il riconoscimento dell'italiano sul telefono non è disponibile.", onDeviceUnavailable = onDevice)
            finish(); return
        }
        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            fatal = TranscriptionException("Permesso microfono mancante."); finish(); return
        }
        val moreAudio = !eofWritten || queue.isNotEmpty()
        if (!moreAudio) { finish(); return }
        if (error != null && error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) failuresInARow++
        if (failuresInARow > 6) {
            if (segments.isEmpty()) fatal = TranscriptionException(
                if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || error == SpeechRecognizer.ERROR_SERVER)
                    "Servizio di trascrizione non raggiungibile: controlla la connessione."
                else "Trascrizione non riuscita (codice $error).",
                onDeviceUnavailable = onDevice && error == SpeechRecognizer.ERROR_CLIENT,
            )
            finish(); return
        }
        // riparte subito dal punto in cui si era fermato
        main.postDelayed({ startSession() }, if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 300L else 30L)
    }

    private fun teardown() {
        runCatching { recognizer?.destroy() }
        recognizer = null
        runCatching { readSide?.close() }
        readSide = null
    }

    private fun finish() {
        if (result.isCompleted) return
        closed = true
        teardown()
        runCatching { out?.close() }
        out = null
        result.complete(text())
    }

    private companion object {
        val EOF = ByteArray(0)
    }
}

/** Trascrizione di registrazioni già salvate (file WAV), con le stesse riprese automatiche. */
object Transcriber {
    fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun onDeviceAvailable(context: Context): Boolean =
        supported() && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    fun onlineAvailable(context: Context): Boolean = supported() && SpeechRecognizer.isRecognitionAvailable(context)

    /**
     * Trascrive tutto il file. L'audio viene passato un po' più veloce del tempo reale (circa 2x):
     * abbastanza rapido, ma senza sommergere il riconoscitore.
     * [onProgress] riceve la frazione di audio già inviata (0..1).
     */
    suspend fun transcribe(
        context: Context,
        wav: File,
        onDevice: Boolean,
        onProgress: (Float) -> Unit = {},
        onPartial: (String) -> Unit,
    ): String {
        if (!supported()) throw TranscriptionException("La trascrizione automatica richiede Android 13 o più recente.")
        val live = withContext(Dispatchers.Main) { LiveTranscriber(context, onDevice, onPartial).also { it.start() } }
        val total = (wav.length() - VoiceRecorder.WAV_HEADER).coerceAtLeast(1)
        val feeder = Thread {
            try {
                wav.inputStream().use { input ->
                    input.skip(VoiceRecorder.WAV_HEADER.toLong())
                    val buf = ByteArray(VoiceRecorder.RATE * 2 / 10) // 100 ms di audio
                    var sent = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        live.feed(buf.copyOf(n))
                        sent += n
                        onProgress(sent.toFloat() / total)
                        Thread.sleep(50) // ~2x tempo reale
                    }
                }
            } catch (e: InterruptedException) {
                return@Thread
            } finally {
                live.finishInput()
            }
        }.apply { start() }
        try {
            return live.await()
        } finally {
            feeder.interrupt()
            live.cancel()
        }
    }

    /** Trascrive un file audio qualsiasi (mp3, m4a, ogg, wav…), tutto, con le stesse riprese automatiche. */
    suspend fun transcribeAudio(
        context: Context,
        uri: android.net.Uri,
        onDevice: Boolean,
        onProgress: (Float) -> Unit = {},
        onPartial: (String) -> Unit,
    ): String {
        if (!supported()) throw TranscriptionException("La trascrizione automatica richiede Android 13 o più recente.")
        val live = withContext(Dispatchers.Main) { LiveTranscriber(context, onDevice, onPartial).also { it.start() } }
        val stop = java.util.concurrent.atomic.AtomicBoolean(false)
        val feeder = Thread {
            try {
                AudioDecoder.decode(
                    context, uri,
                    onPcm = { pcm ->
                        live.feed(pcm)
                        // ~2x il tempo reale: 32 byte = 1 ms a 16 kHz mono 16 bit
                        Thread.sleep((pcm.size / 32L / 2).coerceAtLeast(1))
                    },
                    onProgress = onProgress,
                    cancelled = { stop.get() },
                )
            } catch (e: InterruptedException) {
                return@Thread
            } catch (e: Exception) {
                android.util.Log.w("Transcriber", "decodifica audio", e)
            } finally {
                live.finishInput()
            }
        }.apply { start() }
        try {
            return live.await()
        } finally {
            stop.set(true)
            feeder.interrupt()
            live.cancel()
        }
    }
}
