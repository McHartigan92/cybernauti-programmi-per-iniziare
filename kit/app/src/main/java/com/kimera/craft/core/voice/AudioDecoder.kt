package com.kimera.craft.core.voice

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import kotlin.math.floor

/** Ricampionamento lineare continuo (pezzo dopo pezzo) verso [outRate] Hz. */
class Resampler(private val outRate: Int) {
    private var prev = 0f
    private var pos = 0.0 // posizione relativa: 0 = ultimo campione del pezzo precedente

    fun process(input: FloatArray, inRate: Int): FloatArray {
        if (input.isEmpty()) return FloatArray(0)
        val ratio = inRate.toDouble() / outRate
        val buf = FloatArray(input.size + 1)
        buf[0] = prev
        input.copyInto(buf, 1)
        val out = ArrayList<Float>((input.size / ratio).toInt() + 2)
        while (pos < buf.size - 1) {
            val i = floor(pos).toInt()
            val f = (pos - i).toFloat()
            out += buf[i] * (1 - f) + buf[i + 1] * f
            pos += ratio
        }
        pos -= (buf.size - 1)
        prev = buf.last()
        return out.toFloatArray()
    }

    companion object {
        /** Media dei canali (stereo → mono). [interleaved] in -1..1. */
        fun downmix(interleaved: FloatArray, channels: Int): FloatArray {
            if (channels <= 1) return interleaved
            val frames = interleaved.size / channels
            return FloatArray(frames) { f ->
                var s = 0f
                for (c in 0 until channels) s += interleaved[f * channels + c]
                s / channels
            }
        }

        fun toPcm16(samples: FloatArray): ByteArray {
            val out = ByteArray(samples.size * 2)
            samples.forEachIndexed { i, v ->
                val s = (v.coerceIn(-1f, 1f) * 32767f).toInt()
                out[i * 2] = (s and 0xff).toByte()
                out[i * 2 + 1] = ((s shr 8) and 0xff).toByte()
            }
            return out
        }
    }
}

/** Decodifica un file audio qualsiasi (mp3, m4a, ogg/opus, wav, flac, amr…) in PCM 16 kHz mono 16 bit. */
object AudioDecoder {

    fun durationMs(context: Context, uri: Uri): Long = runCatching {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, uri, null)
            (0 until ex.trackCount).map { ex.getTrackFormat(it) }
                .firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?.takeIf { it.containsKey(MediaFormat.KEY_DURATION) }?.getLong(MediaFormat.KEY_DURATION)?.div(1000) ?: 0L
        } finally {
            ex.release()
        }
    }.getOrDefault(0L)

    /**
     * Passa l'audio decodificato a [onPcm] a pezzi. [onProgress] riceve 0..1.
     * Si ferma prima se [cancelled] diventa vero.
     */
    fun decode(context: Context, uri: Uri, onPcm: (ByteArray) -> Unit, onProgress: (Float) -> Unit = {}, cancelled: () -> Boolean = { false }) {
        val ex = MediaExtractor()
        ex.setDataSource(context, uri, null)
        val track = (0 until ex.trackCount).firstOrNull {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: run { ex.release(); error("Nessuna traccia audio nel file") }
        ex.selectTrack(track)
        val format = ex.getTrackFormat(track)
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var encoding = AudioFormat.ENCODING_PCM_16BIT
        val resampler = Resampler(VoiceRecorder.RATE)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        try {
            while (!outputDone && !cancelled()) {
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = f.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                    o >= 0 -> {
                        val b = codec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN)
                        b.position(info.offset)
                        b.limit(info.offset + info.size)
                        val samples = if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
                            val fb = b.asFloatBuffer(); FloatArray(fb.remaining()).also { fb.get(it) }
                        } else {
                            val sb = b.asShortBuffer(); FloatArray(sb.remaining()) { sb.get() / 32768f }
                        }
                        val mono = Resampler.downmix(samples, channels)
                        val out = resampler.process(mono, rate)
                        if (out.isNotEmpty()) onPcm(Resampler.toPcm16(out))
                        if (durationUs > 0) onProgress((info.presentationTimeUs.toFloat() / durationUs).coerceIn(0f, 1f))
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
            ex.release()
        }
    }
}
