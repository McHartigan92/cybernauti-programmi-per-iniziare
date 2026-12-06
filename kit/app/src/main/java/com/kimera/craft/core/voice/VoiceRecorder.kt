package com.kimera.craft.core.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import java.io.DataOutputStream
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.max

/**
 * Registra dal microfono in WAV (16 kHz, mono, 16 bit): qualità adatta alla voce
 * e formato che il riconoscimento vocale può leggere direttamente.
 */
class VoiceRecorder(private val out: File) {
    var level by mutableFloatStateOf(0f)
        private set
    var elapsedMs by mutableLongStateOf(0L)
        private set

    @Volatile private var running = false

    /** Riceve l'audio man mano che viene registrato (per la trascrizione dal vivo). */
    @Volatile var onPcm: ((ByteArray) -> Unit)? = null
    private var thread: Thread? = null

    @SuppressLint("MissingPermission") // il permesso viene chiesto dall'interfaccia prima di avviare
    fun start() {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, RATE),
        )
        check(rec.state == AudioRecord.STATE_INITIALIZED) { "Microfono non disponibile" }
        running = true
        thread = Thread {
            val buf = ShortArray(RATE / 10)
            var bytes = 0L
            try {
                DataOutputStream(out.outputStream().buffered()).use { o ->
                    o.write(ByteArray(WAV_HEADER)) // intestazione scritta alla fine
                    rec.startRecording()
                    while (running) {
                        val n = rec.read(buf, 0, buf.size)
                        if (n <= 0) continue
                        var peak = 0
                        val bytes16 = ByteArray(n * 2)
                        for (i in 0 until n) {
                            val s = buf[i].toInt()
                            peak = max(peak, abs(s))
                            bytes16[i * 2] = (s and 0xff).toByte()
                            bytes16[i * 2 + 1] = ((s shr 8) and 0xff).toByte()
                        }
                        o.write(bytes16)
                        // stesso audio alla trascrizione dal vivo, se attiva
                        onPcm?.invoke(bytes16)
                        bytes += n * 2
                        level = (peak / 32768f).coerceIn(0f, 1f)
                        elapsedMs = bytes * 1000 / (RATE * 2)
                        if (elapsedMs >= MAX_MS) running = false
                    }
                }
            } finally {
                runCatching { rec.stop() }
                rec.release()
                writeWavHeader(out, bytes)
            }
        }.apply { start() }
    }

    /** Ferma la registrazione e restituisce la durata in millisecondi. */
    fun stop(): Long {
        running = false
        thread?.join()
        return elapsedMs
    }

    val isRunning: Boolean get() = running

    companion object {
        const val RATE = 16_000
        const val WAV_HEADER = 44
        const val MAX_MS = 60L * 60 * 1000 // un'ora

        fun writeWavHeader(file: File, dataBytes: Long) {
            RandomAccessFile(file, "rw").use { f ->
                fun le32(v: Long) = byteArrayOf((v and 0xff).toByte(), (v shr 8 and 0xff).toByte(), (v shr 16 and 0xff).toByte(), (v shr 24 and 0xff).toByte())
                fun le16(v: Int) = byteArrayOf((v and 0xff).toByte(), (v shr 8 and 0xff).toByte())
                f.seek(0)
                f.write("RIFF".toByteArray()); f.write(le32(36 + dataBytes)); f.write("WAVE".toByteArray())
                f.write("fmt ".toByteArray()); f.write(le32(16)); f.write(le16(1)); f.write(le16(1))
                f.write(le32(RATE.toLong())); f.write(le32(RATE * 2L)); f.write(le16(2)); f.write(le16(16))
                f.write("data".toByteArray()); f.write(le32(dataBytes))
            }
        }
    }
}
