package com.kimera.craft.formats.image

import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.kimera.craft.core.DocumentFormat
import com.kimera.craft.core.EditorHost
import com.kimera.craft.core.FileUtils
import com.kimera.craft.formats.pdf.PdfOps
import com.kimera.craft.ui.BusyOverlay
import com.kimera.craft.ui.theme.Kimera
import com.kimera.craft.ui.theme.LocalAccent
import com.kimera.craft.ui.toast
import com.kimera.craft.ui.userMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class Mode { VIEW, CROP }

object ImageFormat : DocumentFormat {
    override val id = "image"
    override val label = "Immagini"
    override val icon: ImageVector get() = Icons.Filled.Image
    override val accent get() = com.kimera.craft.ui.theme.Feature.Images
    override val mimeTypes = listOf("image/*")
    override val extensions = listOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp")

    /**
     * Editor immagini: ritaglia, ruota, specchia, ridimensiona, togli sfondo e salva come JPG / PNG / WebP.
     * Le modifiche si salvano sempre in un file nuovo: l'originale non viene toccato.
     * [action]: "crop", "bg", "resize", "convert", "pdf" avviano subito quello strumento.
     */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Editor(uri: Uri, name: String, host: EditorHost, action: String?) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val accent = LocalAccent.current
        var busy by remember { mutableStateOf<String?>(null) }
        var img by remember { mutableStateOf<Bitmap?>(null) }
        var loadError by remember { mutableStateOf<String?>(null) }
        val history = remember { mutableStateListOf<Bitmap>() }
        var mode by remember { mutableStateOf(Mode.VIEW) }
        var showResize by remember { mutableStateOf(false) }
        var showSave by remember { mutableStateOf(false) }
        val srcType = remember { ImageOps.typeOf(name, FileUtils.mimeType(context, uri)) }
        var saveType by remember { mutableStateOf(srcType) }
        var quality by remember { mutableFloatStateOf(90f) }
        var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }
        var scale by remember { mutableFloatStateOf(1f) }
        var pan by remember { mutableStateOf(Offset.Zero) }

        LaunchedEffect(uri) {
            withContext(Dispatchers.IO) { runCatching { PdfOps.decodeImage(context, uri, 4096) } }
                .onSuccess { img = it }
                .onFailure { loadError = it.userMessage() }
        }

        fun apply(label: String, op: suspend (Bitmap) -> Bitmap) {
            val cur = img ?: return
            scope.launch {
                busy = label
                try {
                    val next = withContext(Dispatchers.Default) { op(cur) }
                    history.add(cur)
                    if (history.size > 6) history.removeAt(0)
                    img = next
                    scale = 1f; pan = Offset.Zero
                } catch (e: Throwable) {
                    context.toast(e.userMessage())
                } finally {
                    busy = null
                }
            }
        }

        fun removeBackground() = apply("Tolgo lo sfondo… (la prima volta scarica il modello)") { ImageOps.removeBackground(it) }

        val saveAs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/*")) { dest ->
            val bytes = pendingBytes
            pendingBytes = null
            if (dest == null || bytes == null) return@rememberLauncherForActivityResult
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(dest, "wt")!!.use { it.write(bytes) } }
                    context.toast("Salvata: ${FileUtils.displayName(context, dest)}")
                } catch (e: Throwable) {
                    context.toast("Errore: ${e.userMessage()}")
                }
            }
        }

        fun startSave() {
            val cur = img ?: return
            val type = saveType
            val q = quality.roundToInt()
            scope.launch {
                busy = "Preparo il file…"
                pendingBytes = withContext(Dispatchers.Default) { ImageOps.encode(cur, type, q) }
                busy = null
                saveAs.launch(FileUtils.baseName(name) + "-modificata." + type.ext)
            }
        }

        val toPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { dest ->
            val cur = img
            if (dest == null || cur == null) return@rememberLauncherForActivityResult
            scope.launch {
                busy = "Conversione in PDF…"
                try {
                    withContext(Dispatchers.IO) {
                        val png = File(context.cacheDir, "img2pdf-${System.nanoTime()}.jpg")
                        png.writeBytes(ImageOps.encode(cur, ImageType.JPG, 92))
                        val tmp = File(context.cacheDir, "img2pdf-${System.nanoTime()}.pdf")
                        PdfOps.imagesToPdf(context, listOf(Uri.fromFile(png)), tmp)
                        FileUtils.writeToUri(context, tmp, dest)
                        tmp.delete(); png.delete()
                    }
                    host.open(dest, FileUtils.displayName(context, dest), "application/pdf")
                } catch (e: Throwable) {
                    context.toast("Errore: ${e.userMessage()}")
                } finally {
                    busy = null
                }
            }
        }

        // strumento scelto dal coltellino: parte appena l'immagine è pronta
        var started by remember { mutableStateOf(false) }
        LaunchedEffect(img) {
            if (img == null || started) return@LaunchedEffect
            started = true
            when (action) {
                "pdf" -> toPdf.launch(FileUtils.baseName(name) + ".pdf")
                "crop" -> mode = Mode.CROP
                "bg" -> removeBackground()
                "resize" -> showResize = true
                "convert" -> { saveType = if (srcType == ImageType.PNG) ImageType.JPG else ImageType.PNG; showSave = true }
            }
        }

        BackHandler(enabled = mode == Mode.CROP) { mode = Mode.VIEW }

        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = { IconButton(onClick = host::close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro") } },
                    title = {
                        Column {
                            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            img?.let {
                                Text(
                                    "${it.width} × ${it.height}" + if (it.hasAlpha()) " · trasparente" else "",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = Kimera.Mono),
                                    color = Kimera.Faint,
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(enabled = history.isNotEmpty() && busy == null, onClick = {
                            img = history.removeAt(history.lastIndex); scale = 1f; pan = Offset.Zero
                        }) { Icon(Icons.AutoMirrored.Filled.Undo, "Annulla") }
                        IconButton(onClick = { toPdf.launch(FileUtils.baseName(name) + ".pdf") }) {
                            Icon(Icons.Filled.PictureAsPdf, "Converti in PDF")
                        }
                        IconButton(onClick = {
                            val cur = img ?: return@IconButton
                            scope.launch {
                                val type = if (cur.hasAlpha()) ImageType.PNG else srcType
                                val f = File(context.cacheDir, "img-share.${type.ext}")
                                withContext(Dispatchers.IO) { f.writeBytes(ImageOps.encode(cur, type, 92)) }
                                FileUtils.share(context, f, FileUtils.baseName(name) + "." + type.ext, type.mime)
                            }
                        }) { Icon(Icons.Filled.Share, "Condividi") }
                    },
                )
            },
            bottomBar = {
                if (mode == Mode.VIEW && img != null) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(Kimera.Bg2)
                            .navigationBarsPadding()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                    ) {
                        ToolButton(Modifier.weight(1f), Icons.Filled.Crop, "Ritaglia") { mode = Mode.CROP }
                        ToolButton(Modifier.weight(1f), Icons.Filled.RotateRight, "Ruota") { apply("Ruoto…") { ImageOps.rotate(it, 90) } }
                        ToolButton(Modifier.weight(1f), Icons.Filled.Flip, "Specchia") { apply("Specchio…") { ImageOps.flip(it) } }
                        ToolButton(Modifier.weight(1f), Icons.Filled.PhotoSizeSelectLarge, "Misura") { showResize = true }
                        ToolButton(Modifier.weight(1f), Icons.Filled.AutoFixHigh, "Sfondo") { removeBackground() }
                        ToolButton(Modifier.weight(1f), Icons.Filled.SaveAs, "Salva") { showSave = true }
                    }
                }
            },
        ) { padding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(Color.Black)
                    .clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                val cur = img
                when {
                    loadError != null -> Text("Impossibile aprire l'immagine: $loadError", color = Color.White)
                    cur == null -> CircularProgressIndicator()
                    mode == Mode.CROP -> CropView(
                        cur,
                        onCancel = { mode = Mode.VIEW },
                        onDone = { r -> mode = Mode.VIEW; apply("Ritaglio…") { ImageOps.crop(it, r) } },
                    )
                    else -> Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTransformGestures { _, p, zoom, _ ->
                                    scale = (scale * zoom).coerceIn(1f, 8f)
                                    pan = if (scale == 1f) Offset.Zero else pan + p
                                }
                            }
                            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = 1f; pan = Offset.Zero }) },
                    ) {
                        if (cur.hasAlpha()) Checkerboard(Modifier.fillMaxSize())
                        Image(
                            cur.asImageBitmap(), name,
                            Modifier.fillMaxSize().graphicsLayer {
                                scaleX = scale; scaleY = scale
                                translationX = pan.x; translationY = pan.y
                            },
                        )
                    }
                }
                busy?.let { BusyOverlay(it) }
            }
        }

        if (showResize) img?.let { cur ->
            ResizeDialog(cur.width, cur.height, onDismiss = { showResize = false }) { w ->
                showResize = false
                apply("Ridimensiono…") { ImageOps.resize(it, w) }
            }
        }

        if (showSave) {
            AlertDialog(
                onDismissRequest = { showSave = false },
                title = { Text("Salva come") },
                text = {
                    Column {
                        Text("Formato", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ImageType.entries.forEach { t -> Chip(t.label, t == saveType) { saveType = t } }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            when (saveType) {
                                ImageType.JPG -> "Foto, file leggero. Niente trasparenza: lo sfondo tolto diventa bianco."
                                ImageType.PNG -> "Senza perdita di qualità, con trasparenza. File più grande."
                                ImageType.WEBP -> "Leggero e con trasparenza. Qualità 100 = senza perdita."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Kimera.Muted,
                        )
                        if (saveType.lossy) {
                            Spacer(Modifier.height(10.dp))
                            Text("Qualità ${quality.roundToInt()}", style = MaterialTheme.typography.labelLarge)
                            Slider(value = quality, onValueChange = { quality = it }, valueRange = 30f..100f)
                        }
                        Text("Viene creato un file nuovo: l'originale resta com'è.", style = MaterialTheme.typography.bodySmall, color = Kimera.Faint)
                    }
                },
                confirmButton = { TextButton(onClick = { showSave = false; startSave() }) { Text("Salva", color = accent) } },
                dismissButton = { TextButton(onClick = { showSave = false }) { Text("Annulla") } },
            )
        }
    }
}

@Composable
private fun ToolButton(modifier: Modifier, icon: ImageVector, label: String, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(24.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Kimera.White, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) Kimera.Bg else Kimera.White,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) accent else Kimera.Panel)
            .border(1.dp, if (selected) accent else Kimera.Line2, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** Scacchiera grigia: si vede dove l'immagine è trasparente. */
@Composable
private fun Checkerboard(modifier: Modifier) {
    Canvas(modifier) {
        val s = 12.dp.toPx()
        var y = 0f
        var row = 0
        while (y < size.height) {
            var x = 0f
            var col = row % 2
            while (x < size.width) {
                drawRect(if (col % 2 == 0) Color(0xFF2A2D36) else Color(0xFF1C1E25), Offset(x, y), Size(s, s))
                x += s; col++
            }
            y += s; row++
        }
    }
}

@Composable
private fun ResizeDialog(w0: Int, h0: Int, onDismiss: () -> Unit, onResize: (Int) -> Unit) {
    var text by remember { mutableStateOf(w0.toString()) }
    val w = text.toIntOrNull()
    val accent = LocalAccent.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dimensioni") },
        text = {
            Column {
                Text("Ora: $w0 × $h0 px", style = MaterialTheme.typography.bodyMedium, color = Kimera.Muted)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(75, 50, 25).forEach { p -> Chip("$p%", text == (w0 * p / 100).toString()) { text = (w0 * p / 100).toString() } }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1920, 1280, 800).filter { it < w0 }.forEach { px -> Chip("$px px", text == px.toString()) { text = px.toString() } }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(5) },
                    label = { Text("Larghezza (px)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                if (w != null && w > 0) {
                    Text("Diventa $w × ${(h0 * w.toFloat() / w0).roundToInt()} px", style = MaterialTheme.typography.bodySmall, color = Kimera.Faint)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = w != null && w in 16..8000 && w != w0, onClick = { onResize(w!!) }) { Text("Applica", color = accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

/** Proporzioni del ritaglio: null = libero. */
private val RATIOS = listOf<Pair<String, Float?>>("Libero" to null, "1:1" to 1f, "4:3" to 4f / 3f, "3:4" to 3f / 4f, "16:9" to 16f / 9f, "9:16" to 9f / 16f)

/** Ritaglio: si trascinano gli angoli o tutto il riquadro. */
@Composable
private fun CropView(bmp: Bitmap, onCancel: () -> Unit, onDone: (Rect) -> Unit) {
    val accent = LocalAccent.current
    // riquadro in coordinate dell'immagine (pixel)
    var l by remember(bmp) { mutableFloatStateOf(bmp.width * 0.08f) }
    var t by remember(bmp) { mutableFloatStateOf(bmp.height * 0.08f) }
    var r by remember(bmp) { mutableFloatStateOf(bmp.width * 0.92f) }
    var b by remember(bmp) { mutableFloatStateOf(bmp.height * 0.92f) }
    var ratio by remember { mutableStateOf<Float?>(null) }
    val minSide = max(16f, min(bmp.width, bmp.height) * 0.05f)

    fun setRatio(q: Float?) {
        ratio = q
        if (q == null) return
        val cx = (l + r) / 2; val cy = (t + b) / 2
        var w = min(bmp.width.toFloat(), bmp.height * q) * 0.9f
        var h = w / q
        if (h > bmp.height * 0.9f) { h = bmp.height * 0.9f; w = h * q }
        l = (cx - w / 2).coerceIn(0f, bmp.width - w); t = (cy - h / 2).coerceIn(0f, bmp.height - h)
        r = l + w; b = t + h
    }

    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(16.dp)) {
            val density = LocalDensity.current
            val bw = with(density) { maxWidth.toPx() }
            val bh = with(density) { maxHeight.toPx() }
            val s = min(bw / bmp.width, bh / bmp.height)
            val ox = (bw - bmp.width * s) / 2
            val oy = (bh - bmp.height * s) / 2
            val grab = with(density) { 32.dp.toPx() }
            Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(bmp, s) {
                        var handle = -1 // 0..3 angoli, 4 = sposta
                        detectDragGestures(
                            onDragStart = { p ->
                                val corners = listOf(l to t, r to t, r to b, l to b).map { (x, y) -> Offset(ox + x * s, oy + y * s) }
                                val near = corners.withIndex().minBy { (it.value - p).getDistance() }
                                handle = when {
                                    (near.value - p).getDistance() < grab -> near.index
                                    p.x in ox + l * s..ox + r * s && p.y in oy + t * s..oy + b * s -> 4
                                    else -> -1
                                }
                            },
                        ) { change, d ->
                            change.consume()
                            val dx = d.x / s; val dy = d.y / s
                            val W = bmp.width.toFloat(); val H = bmp.height.toFloat()
                            when (handle) {
                                4 -> {
                                    val w = r - l; val h = b - t
                                    l = (l + dx).coerceIn(0f, W - w); t = (t + dy).coerceIn(0f, H - h)
                                    r = l + w; b = t + h
                                }
                                in 0..3 -> {
                                    val left = handle == 0 || handle == 3
                                    val top = handle == 0 || handle == 1
                                    if (left) l = (l + dx).coerceIn(0f, r - minSide) else r = (r + dx).coerceIn(l + minSide, W)
                                    if (top) t = (t + dy).coerceIn(0f, b - minSide) else b = (b + dy).coerceIn(t + minSide, H)
                                    ratio?.let { q ->
                                        // proporzioni fisse: l'altezza segue la larghezza
                                        val h = (r - l) / q
                                        if (top) t = (b - h).coerceAtLeast(0f) else b = (t + h).coerceAtMost(H)
                                        val w = (b - t) * q
                                        if (left) l = r - w else r = l + w
                                    }
                                }
                            }
                        }
                    },
            ) {
                val rl = ox + l * s; val rt = oy + t * s; val rr = ox + r * s; val rb = oy + b * s
                val shade = Color.Black.copy(alpha = 0.6f)
                drawRect(shade, Offset(0f, 0f), Size(size.width, rt))
                drawRect(shade, Offset(0f, rb), Size(size.width, size.height - rb))
                drawRect(shade, Offset(0f, rt), Size(rl, rb - rt))
                drawRect(shade, Offset(rr, rt), Size(size.width - rr, rb - rt))
                drawRect(accent, Offset(rl, rt), Size(rr - rl, rb - rt), style = Stroke(2.dp.toPx()))
                for (i in 1..2) {
                    val x = rl + (rr - rl) * i / 3; val y = rt + (rb - rt) * i / 3
                    drawLine(Color.White.copy(alpha = 0.35f), Offset(x, rt), Offset(x, rb), 1f)
                    drawLine(Color.White.copy(alpha = 0.35f), Offset(rl, y), Offset(rr, y), 1f)
                }
                listOf(Offset(rl, rt), Offset(rr, rt), Offset(rr, rb), Offset(rl, rb)).forEach { drawCircle(accent, 8.dp.toPx(), it) }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(Kimera.Bg2).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RATIOS.forEach { (label, q) -> Chip(label, ratio == q) { setRatio(q) } }
        }
        Row(
            Modifier.fillMaxWidth().background(Kimera.Bg2).navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel) { Icon(Icons.Filled.Close, null); Spacer(Modifier.width(6.dp)); Text("Annulla") }
            Spacer(Modifier.weight(1f))
            Text("${(r - l).roundToInt()} × ${(b - t).roundToInt()}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Kimera.Mono), color = Kimera.Faint)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { onDone(Rect(l.roundToInt(), t.roundToInt(), r.roundToInt(), b.roundToInt())) }) {
                Icon(Icons.Filled.Check, null, tint = accent); Spacer(Modifier.width(6.dp)); Text("Ritaglia", color = accent)
            }
        }
    }
}
