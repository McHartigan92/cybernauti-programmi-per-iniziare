package com.kimera.craft.formats.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Firme salvate dall'utente (PNG con sfondo trasparente), riutilizzabili su qualsiasi documento. */
class SignatureStore(context: Context) {
    private val dir = File(context.filesDir, "signatures").apply { mkdirs() }

    fun list(): List<File> =
        dir.listFiles { f -> f.extension == "png" }?.sortedByDescending { it.lastModified() }.orEmpty()

    fun delete(file: File) {
        file.delete()
    }

    /**
     * Salva i tratti come immagine ritagliata sul contenuto.
     * [strokes] sono in pixel dello spazio di disegno, [strokeWidth] in pixel.
     */
    fun save(strokes: List<List<Offset>>, strokeWidth: Float, color: Int): File? {
        val pts = strokes.flatten()
        if (pts.isEmpty()) return null
        val pad = strokeWidth * 2
        val minX = pts.minOf { it.x } - pad
        val minY = pts.minOf { it.y } - pad
        val maxX = pts.maxOf { it.x } + pad
        val maxY = pts.maxOf { it.y } + pad
        val scale = 2f // più risoluzione per una stampa nitida
        val w = max(1, ceil((maxX - minX) * scale).toInt())
        val h = max(1, ceil((maxY - minY) * scale).toInt())
        val bmp = Bitmap.createBitmap(min(w, 4000), min(h, 4000), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.scale(scale, scale)
        canvas.translate(-minX, -minY)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (s in strokes) {
            if (s.size == 1) {
                canvas.drawPoint(s[0].x, s[0].y, paint)
                continue
            }
            val path = android.graphics.Path()
            path.moveTo(s[0].x, s[0].y)
            s.drop(1).forEach { path.lineTo(it.x, it.y) }
            canvas.drawPath(path, paint)
        }
        val file = File(dir, "firma-${System.currentTimeMillis()}.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    companion object {
        /** Rapporto altezza/larghezza dell'immagine. */
        fun aspect(file: File): Float {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, o)
            return if (o.outWidth > 0) o.outHeight.toFloat() / o.outWidth else 0.4f
        }
    }
}

/** Riquadro in cui disegnare una nuova firma. */
@Composable
fun SignaturePadDialog(onDismiss: () -> Unit, onSave: (strokes: List<List<Offset>>, widthPx: Float, color: Color) -> Unit) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var color by remember { mutableStateOf(Color(0xFF0D2A7A)) }
    val widthPx = 6f

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
      com.kimera.craft.ui.theme.FeatureTheme(com.kimera.craft.ui.theme.Feature.Sign) {
        Surface(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("Nuova firma", style = MaterialTheme.typography.titleLarge)
                Text("Firma nel riquadro con il dito o una penna.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(2.2f)
                        .background(Color.White, RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                ) {
                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { current = listOf(it) },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        current = current + change.position
                                    },
                                    onDragEnd = { strokes += current; current = emptyList() },
                                    onDragCancel = { current = emptyList() },
                                )
                            },
                    ) {
                        // linea guida
                        drawLine(Color(0xFFDDDDDD), Offset(24f, size.height * 0.75f), Offset(size.width - 24f, size.height * 0.75f), 2f)
                        (strokes + listOf(current)).forEach { s ->
                            if (s.isEmpty()) return@forEach
                            val p = Path().apply {
                                moveTo(s[0].x, s[0].y)
                                if (s.size == 1) lineTo(s[0].x + 0.5f, s[0].y)
                                s.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            drawPath(p, color, style = Stroke(widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(Color(0xFF0D2A7A), Color(0xFF111111)).forEach { c ->
                        Box(
                            Modifier
                                .height(28.dp)
                                .aspectRatio(1f)
                                .background(c, RoundedCornerShape(50))
                                .border(
                                    if (c == color) 3.dp else 1.dp,
                                    if (c == color) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(50),
                                )
                                .clickable { color = c },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { strokes.clear() }) { Text("Pulisci") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Annulla") }
                    TextButton(enabled = strokes.isNotEmpty(), onClick = { onSave(strokes.toList(), widthPx, color) }) {
                        Text("Salva firma")
                    }
                }
            }
        }
      }
    }
}
