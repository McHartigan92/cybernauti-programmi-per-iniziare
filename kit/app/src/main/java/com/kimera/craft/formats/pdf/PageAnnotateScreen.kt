package com.kimera.craft.formats.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material3.AssistChip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import java.io.File
import android.graphics.Paint
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FormatColorReset
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.kimera.craft.ui.BusyOverlay
import com.kimera.craft.ui.ConfirmDialog
import com.kimera.craft.ui.TextInputDialog
import com.kimera.craft.ui.toast
import com.kimera.craft.ui.userMessage
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

private enum class Tool(val label: String) { EDIT("Modifica testo"), PAN("Sposta"), PEN("Penna"), HIGHLIGHT("Evidenzia"), TEXT("Testo"), SIGN("Firma"), WHITEOUT("Bianchetto") }

private val Palette = listOf(
    Color(0xFF111111), Color(0xFF1E5BD8), Color(0xFFD32F2F), Color(0xFF2E7D32), Color(0xFF6E3FD8), Color(0xFFFFD600),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PageAnnotateScreen(ws: PdfWorkspace, index: Int, initialTool: String? = null, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val marks = remember { mutableStateListOf<Mark>() }
    var draft by remember { mutableStateOf<Mark?>(null) }
    var tool by remember {
        mutableStateOf(
            when (initialTool) {
                "annotate" -> Tool.PEN
                "sign" -> Tool.SIGN
                else -> Tool.EDIT
            },
        )
    }
    // righe di testo della pagina (dal PDF o, per le scansioni, dall'OCR)
    var lines by remember { mutableStateOf<List<TextLine>?>(null) }
    var linesStatus by remember { mutableStateOf("") }
    var usedOcr by remember { mutableStateOf(false) }
    var editLine by remember { mutableStateOf<TextLine?>(null) }
    var editedLines by remember { mutableStateOf(setOf<TextLine>()) }
    var pageAspect by remember { mutableFloatStateOf(0.707f) }
    LaunchedEffect(Unit) { pageAspect = ws.pageAspect(index) }
    LaunchedEffect(tool) {
        if (tool != Tool.EDIT || lines != null) return@LaunchedEffect
        linesStatus = "Cerco il testo nella pagina…"
        try {
            var found = ws.read { PdfTextLines.fromTextLayer(it, index) }
            if (found.isEmpty()) {
                linesStatus = "Pagina scansionata: riconoscimento del testo (OCR)…"
                val page = ws.render(index, 2000)
                found = if (page != null) PdfTextLines.fromImage(page) else emptyList()
                usedOcr = true
            }
            lines = found
            linesStatus = ""
        } catch (e: Throwable) {
            lines = emptyList()
            linesStatus = "OCR non disponibile: ${e.userMessage()}"
        }
    }
    var color by remember { mutableStateOf(Palette[1]) }
    var penWidth by remember { mutableFloatStateOf(0.004f) }
    var textSize by remember { mutableFloatStateOf(0.03f) }
    var textAt by remember { mutableStateOf<Offset?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var deleteSignature by remember { mutableStateOf<File?>(null) }
    var saving by remember { mutableStateOf(false) }

    val signatureStore = remember { SignatureStore(context) }
    var signatures by remember { mutableStateOf(signatureStore.list()) }
    var signature by remember { mutableStateOf(signatures.firstOrNull()) }
    var signWidth by remember { mutableFloatStateOf(0.3f) }
    var showPad by remember { mutableStateOf(false) }
    val images = remember { mutableMapOf<String, ImageBitmap?>() }
    val editAccent = MaterialTheme.colorScheme.primary
    val imageFor: (String) -> ImageBitmap? = { path ->
        images.getOrPut(path) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    fun close() = if (marks.isEmpty()) onClose() else confirmDiscard = true
    BackHandler { close() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = ::close) { Icon(Icons.Filled.Close, "Chiudi") } },
                title = { Text("Pagina ${index + 1}") },
                actions = {
                    IconButton(enabled = marks.isNotEmpty(), onClick = { marks.removeAt(marks.lastIndex) }) {
                        Icon(Icons.AutoMirrored.Filled.Undo, "Annulla ultimo")
                    }
                    IconButton(enabled = marks.isNotEmpty() && !saving, onClick = {
                        saving = true
                        val toApply = marks.toList()
                        scope.launch {
                            try {
                                ws.edit { PdfOps.applyMarks(doc, index, toApply) }
                                onClose()
                            } catch (e: Throwable) {
                                context.toast("Errore: ${e.userMessage()}")
                            } finally {
                                saving = false
                            }
                        }
                    }) { Icon(Icons.Filled.Check, "Applica") }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Tool.entries.forEach { t ->
                            FilterChip(
                                selected = tool == t,
                                onClick = { tool = t },
                                label = { Text(t.label) },
                                leadingIcon = {
                                    Icon(
                                        when (t) {
                                            Tool.EDIT -> Icons.Filled.EditNote
                                            Tool.PAN -> Icons.Filled.PanTool
                                            Tool.PEN -> Icons.Filled.Draw
                                            Tool.HIGHLIGHT -> Icons.Filled.Highlight
                                            Tool.TEXT -> Icons.Filled.TextFields
                                            Tool.SIGN -> Icons.Filled.Gesture
                                            Tool.WHITEOUT -> Icons.Filled.FormatColorReset
                                        },
                                        null,
                                        Modifier.size(18.dp),
                                    )
                                },
                            )
                        }
                    }
                    if (tool == Tool.PEN || tool == Tool.HIGHLIGHT || tool == Tool.TEXT) {
                        Row(
                            Modifier.padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Palette.forEach { c ->
                                Box(
                                    Modifier
                                        .size(28.dp)
                                        .background(c, CircleShape)
                                        .border(
                                            if (c == color) 3.dp else 1.dp,
                                            if (c == color) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            CircleShape,
                                        )
                                        .clickable { color = c },
                                )
                            }
                        }
                    }
                    when (tool) {
                        Tool.PEN -> LabeledSlider("Spessore", penWidth, 0.0015f..0.02f) { penWidth = it }
                        Tool.TEXT -> LabeledSlider("Dimensione", textSize, 0.012f..0.08f) { textSize = it }
                        Tool.PAN -> Text(
                            "Pizzica per ingrandire, trascina per spostarti. Tocca due volte per reimpostare.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Tool.EDIT -> Text(
                            when {
                                linesStatus.isNotEmpty() -> linesStatus
                                lines.isNullOrEmpty() -> "Nessun testo trovato in questa pagina."
                                usedOcr -> "Testo letto con l'OCR. Tocca una riga per correggerla: la nuova viene scritta al suo posto."
                                else -> "Tocca una riga per modificarla. Il vecchio testo viene cancellato davvero."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Tool.WHITEOUT -> Text(
                            "Trascina un rettangolo: copre e cancella davvero il testo sotto. Poi usa \"Testo\" per riscrivere.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Tool.SIGN -> {
                            Row(
                                Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                signatures.forEach { f ->
                                    val img = imageFor(f.path)
                                    Box(
                                        Modifier
                                            .size(width = 96.dp, height = 44.dp)
                                            .background(Color.White, RoundedCornerShape(8.dp))
                                            .border(
                                                if (f == signature) 3.dp else 1.dp,
                                                if (f == signature) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                RoundedCornerShape(8.dp),
                                            )
                                            .combinedClickable(
                                                onClick = { signature = f },
                                                onLongClick = { deleteSignature = f },
                                            )
                                            .padding(4.dp),
                                    ) {
                                        if (img != null) Image(img, "Firma", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                    }
                                }
                                AssistChip(
                                    onClick = { showPad = true },
                                    label = { Text("Nuova firma") },
                                    leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)) },
                                )
                            }
                            LabeledSlider("Larghezza", signWidth, 0.1f..0.7f) { signWidth = it }
                            Text(
                                "Tocca la pagina dove vuoi la firma. Tieni premuta una firma per eliminarla.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Tool.HIGHLIGHT -> Unit
                    }
                }
            }
        },
    ) { padding ->
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clipToBounds()
                .pointerInput(tool) {
                    if (tool == Tool.PAN) {
                        detectTransformGestures { _, p, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            pan = if (scale == 1f) Offset.Zero else pan + p
                        }
                    }
                }
                .pointerInput(tool) {
                    if (tool == Tool.PAN) detectTapGestures(onDoubleTap = { scale = 1f; pan = Offset.Zero })
                },
            contentAlignment = Alignment.Center,
        ) {
            val density = LocalDensity.current
            val maxWpx = with(density) { maxWidth.toPx() }
            val maxHpx = with(density) { maxHeight.toPx() }
            val renderPx = (maxWpx * 2).toInt().coerceIn(600, 2400)
            val bmp by produceState<Bitmap?>(null, ws.version, index) { value = ws.render(index, renderPx) }

            val page = bmp
            if (page == null) {
                CircularProgressIndicator()
            } else {
                val aspect = page.width.toFloat() / page.height
                val margin = with(density) { 12.dp.toPx() }
                val fitW = min(maxWpx - 2 * margin, (maxHpx - 2 * margin) * aspect)
                val fitH = fitW / aspect
                Box(
                    Modifier
                        .size(with(density) { fitW.toDp() }, with(density) { fitH.toDp() })
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = pan.x
                            translationY = pan.y
                        }
                        .background(Color.White),
                ) {
                    Image(page.asImageBitmap(), "Pagina ${index + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(tool, color, penWidth, signature, signWidth, lines, editedLines) {
                                fun norm(o: Offset) = Offset(
                                    (o.x / size.width).coerceIn(0f, 1f),
                                    (o.y / size.height).coerceIn(0f, 1f),
                                )
                                when (tool) {
                                    Tool.PEN -> detectDragGestures(
                                        onDragStart = { draft = Mark.Ink(listOf(norm(it)), color, penWidth) },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            (draft as? Mark.Ink)?.let { d -> draft = d.copy(points = d.points + norm(change.position)) }
                                        },
                                        onDragEnd = { draft?.let(marks::add); draft = null },
                                        onDragCancel = { draft = null },
                                    )
                                    Tool.HIGHLIGHT, Tool.WHITEOUT -> {
                                        val kind = if (tool == Tool.HIGHLIGHT) BoxKind.HIGHLIGHT else BoxKind.WHITEOUT
                                        var start = Offset.Zero
                                        detectDragGestures(
                                            onDragStart = {
                                                start = norm(it)
                                                draft = Mark.Box(Rect(start, start), color, kind)
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val e = norm(change.position)
                                                draft = Mark.Box(
                                                    Rect(min(start.x, e.x), min(start.y, e.y), max(start.x, e.x), max(start.y, e.y)),
                                                    color, kind,
                                                )
                                            },
                                            onDragEnd = {
                                                (draft as? Mark.Box)?.takeIf { it.rect.width > 0.003f && it.rect.height > 0.002f }
                                                    ?.let(marks::add)
                                                draft = null
                                            },
                                            onDragCancel = { draft = null },
                                        )
                                    }
                                    Tool.TEXT -> detectTapGestures(onTap = { textAt = norm(it) })
                                    Tool.SIGN -> detectTapGestures(onTap = { at ->
                                        val sig = signature
                                        if (sig == null) {
                                            showPad = true
                                        } else {
                                            val c = norm(at)
                                            // altezza normalizzata: rispetta le proporzioni della firma e della pagina
                                            val h = signWidth * SignatureStore.aspect(sig) * size.width / size.height
                                            val l = (c.x - signWidth / 2).coerceIn(0f, 1f - signWidth)
                                            val t = (c.y - h / 2).coerceIn(0f, (1f - h).coerceAtLeast(0f))
                                            marks += Mark.Picture(Rect(l, t, l + signWidth, t + h), sig.path)
                                        }
                                    })
                                    Tool.EDIT -> detectTapGestures(onTap = { p ->
                                        val n = norm(p)
                                        lines.orEmpty().filter { it !in editedLines }
                                            .firstOrNull { l -> Rect(l.box.left - 0.01f, l.box.top - 0.006f, l.box.right + 0.01f, l.box.bottom + 0.006f).contains(n) }
                                            ?.let { editLine = it }
                                    })
                                    Tool.PAN -> Unit
                                }
                            },
                    ) {
                        if (tool == Tool.EDIT) {
                            lines.orEmpty().filter { it !in editedLines }.forEach { l ->
                                drawRect(
                                    editAccent.copy(alpha = 0.55f),
                                    Offset(l.box.left * size.width, l.box.top * size.height),
                                    Size(l.box.width * size.width, l.box.height * size.height),
                                    style = Stroke(1.5f),
                                )
                            }
                        }
                        marks.forEach { drawMark(it, imageFor) }
                        draft?.let { drawMark(it, imageFor) }
                    }
                }
            }
            if (saving) BusyOverlay("Applico le modifiche…")
        }
    }

    editLine?.let { line ->
        TextInputDialog(
            title = "Modifica riga",
            label = "Testo",
            initial = line.text,
            confirm = "Sostituisci",
            message = if (line.fromOcr) "Testo letto con l'OCR: controlla che sia giusto." else null,
            onDismiss = { editLine = null },
            onConfirm = { newText ->
                marks += PdfOps.replaceLineMarks(line, newText.trim(), pageAspect, Palette[0])
                editedLines = editedLines + line
                editLine = null
            },
        )
    }

    textAt?.let { pos ->
        TextInputDialog(
            title = "Aggiungi testo",
            label = "Testo",
            confirm = "Inserisci",
            singleLine = false,
            onDismiss = { textAt = null },
            onConfirm = { text ->
                marks += Mark.Label(pos, text.trimEnd(), color, textSize)
                textAt = null
            },
        )
    }

    if (showPad) {
        SignaturePadDialog(
            onDismiss = { showPad = false },
            onSave = { strokes, w, c ->
                showPad = false
                signatureStore.save(strokes, w, c.toArgb())?.let { f ->
                    signatures = signatureStore.list()
                    signature = f
                }
            },
        )
    }

    deleteSignature?.let { f ->
        ConfirmDialog(
            title = "Eliminare la firma?",
            message = "La firma salvata verrà rimossa da questo dispositivo. I documenti già firmati non cambiano.",
            confirm = "Elimina",
            onDismiss = { deleteSignature = null },
            onConfirm = {
                signatureStore.delete(f)
                signatures = signatureStore.list()
                if (signature == f) signature = signatures.firstOrNull()
                deleteSignature = null
            },
        )
    }

    if (confirmDiscard) {
        ConfirmDialog(
            title = "Scartare le annotazioni?",
            message = "Le annotazioni non applicate andranno perse.",
            confirm = "Scarta",
            onDismiss = { confirmDiscard = false },
            onConfirm = { confirmDiscard = false; onClose() },
        )
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.width(12.dp))
        Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.weight(1f))
    }
}

private fun DrawScope.drawMark(mark: Mark, images: (String) -> ImageBitmap?) {
    val w = size.width
    val h = size.height
    fun px(o: Offset) = Offset(o.x * w, o.y * h)
    when (mark) {
        is Mark.Ink -> {
            val path = Path()
            mark.points.firstOrNull()?.let { path.moveTo(it.x * w, it.y * h) }
            mark.points.drop(1).forEach { path.lineTo(it.x * w, it.y * h) }
            if (mark.points.size == 1) path.lineTo(mark.points[0].x * w + 0.5f, mark.points[0].y * h)
            drawPath(path, mark.color, style = Stroke(width = mark.width * w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        is Mark.Box -> {
            val tl = px(mark.rect.topLeft)
            val sz = Size(mark.rect.width * w, mark.rect.height * h)
            if (mark.kind == BoxKind.HIGHLIGHT) {
                drawRect(mark.color.copy(alpha = HIGHLIGHT_ALPHA), tl, sz)
            } else {
                drawRect(Color.White, tl, sz)
                drawRect(Color.LightGray, tl, sz, style = Stroke(1f))
            }
        }
        is Mark.Picture -> images(mark.path)?.let { img ->
            drawImage(
                img,
                dstOffset = IntOffset((mark.rect.left * w).toInt(), (mark.rect.top * h).toInt()),
                dstSize = IntSize((mark.rect.width * w).toInt().coerceAtLeast(1), (mark.rect.height * h).toInt().coerceAtLeast(1)),
            )
        }
        is Mark.Label -> drawIntoCanvas { canvas ->
            val textPx = mark.size * w
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mark.color.toArgb()
                textSize = textPx
            }
            mark.text.lines().forEachIndexed { i, line ->
                canvas.nativeCanvas.drawText(
                    line,
                    mark.pos.x * w,
                    mark.pos.y * h + textPx * (BASELINE + i * LINE_HEIGHT),
                    paint,
                )
            }
        }
    }
}
