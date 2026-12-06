package com.kimera.craft.formats.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/** Formati in cui si può salvare un'immagine. */
enum class ImageType(val label: String, val ext: String, val mime: String, val lossy: Boolean, val alpha: Boolean) {
    JPG("JPG", "jpg", "image/jpeg", lossy = true, alpha = false),
    PNG("PNG", "png", "image/png", lossy = false, alpha = true),
    WEBP("WebP", "webp", "image/webp", lossy = true, alpha = true),
}

/** Operazioni sulle immagini, tutte offline. */
object ImageOps {
    fun rotate(src: Bitmap, degrees: Int): Bitmap =
        Bitmap.createBitmap(src, 0, 0, src.width, src.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)

    fun flip(src: Bitmap, horizontal: Boolean = true): Bitmap =
        Bitmap.createBitmap(
            src, 0, 0, src.width, src.height,
            Matrix().apply { if (horizontal) postScale(-1f, 1f) else postScale(1f, -1f) }, true,
        )

    fun crop(src: Bitmap, r: Rect): Bitmap {
        val x = r.left.coerceIn(0, src.width - 1)
        val y = r.top.coerceIn(0, src.height - 1)
        val w = r.width().coerceIn(1, src.width - x)
        val h = r.height().coerceIn(1, src.height - y)
        return Bitmap.createBitmap(src, x, y, w, h)
    }

    fun resize(src: Bitmap, width: Int): Bitmap {
        val w = width.coerceAtLeast(1)
        val h = (src.height * w.toFloat() / src.width).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    /** Il JPG non ha trasparenza: lo sfondo tolto diventa bianco invece che nero. */
    fun onWhite(src: Bitmap): Bitmap {
        if (!src.hasAlpha()) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply { drawColor(Color.WHITE); drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG)) }
        return out
    }

    @Suppress("DEPRECATION")
    fun encode(src: Bitmap, type: ImageType, quality: Int = 90): ByteArray {
        val out = ByteArrayOutputStream()
        val bmp = if (type.alpha) src else onWhite(src)
        val format = when (type) {
            ImageType.JPG -> Bitmap.CompressFormat.JPEG
            ImageType.PNG -> Bitmap.CompressFormat.PNG
            ImageType.WEBP -> if (Build.VERSION.SDK_INT >= 30) {
                if (quality >= 100) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
            } else Bitmap.CompressFormat.WEBP
        }
        bmp.compress(format, quality.coerceIn(1, 100), out)
        return out.toByteArray()
    }

    fun typeOf(name: String, mime: String?): ImageType = when {
        mime == "image/png" || name.endsWith(".png", true) -> ImageType.PNG
        mime == "image/webp" || name.endsWith(".webp", true) -> ImageType.WEBP
        else -> ImageType.JPG
    }

    /**
     * Toglie lo sfondo tenendo il soggetto (persone, animali, oggetti), con il modello di ML Kit
     * che gira sul telefono: offline una volta scaricato (lo scarica Google Play la prima volta).
     */
    suspend fun removeBackground(src: Bitmap): Bitmap {
        val segmenter = SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder().enableForegroundBitmap().build(),
        )
        try {
            val result = suspendCancellableCoroutine { cont ->
                segmenter.process(InputImage.fromBitmap(src, 0))
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
            return result.foregroundBitmap ?: throw IllegalStateException("Nessun soggetto trovato nella foto")
        } finally {
            segmenter.close()
        }
    }
}
