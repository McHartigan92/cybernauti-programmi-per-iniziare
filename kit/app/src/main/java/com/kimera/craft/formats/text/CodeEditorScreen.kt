package com.kimera.craft.formats.text

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimera.craft.core.CreateAnyDocument
import com.kimera.craft.core.EditorHost
import com.kimera.craft.core.FileUtils
import com.kimera.craft.formats.pdf.PdfOps
import com.kimera.craft.core.ai.AiRequest
import com.kimera.craft.ui.BusyOverlay
import com.kimera.craft.ui.AI_SYSTEM
import com.kimera.craft.ui.AiAction
import com.kimera.craft.ui.AiPanel
import com.kimera.craft.ui.ConfirmDialog
import com.kimera.craft.ui.TextInputDialog
import com.kimera.craft.ui.toast
import com.kimera.craft.ui.userMessage
import com.kimera.craft.ui.theme.Kimera
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_BYTES = 10L * 1024 * 1024

/** Legge un file di testo in un nuovo buffer. */
suspend fun loadBuffer(context: Context, uri: Uri, name: String): EditorBuffer = withContext(Dispatchers.IO) {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readNBytes((MAX_BYTES + 1).toInt()) }
        ?: error("Impossibile leggere il file")
    require(bytes.size <= MAX_BYTES) { "File troppo grande (massimo 10 MB)" }
    val (text, enc) = TextCodec.decode(bytes)
    EditorBuffer(uri, name, text, enc)
}

private class EditorPrefs(context: Context) {
    private val p = context.getSharedPreferences("code_editor", Context.MODE_PRIVATE)
    var fontSize: Float
        get() = p.getFloat("font", 14f)
        set(v) = p.edit().putFloat("font", v).apply()
    var wrap: Boolean
        get() = p.getBoolean("wrap", false)
        set(v) = p.edit().putBoolean("wrap", v).apply()
    var lineNumbers: Boolean
        get() = p.getBoolean("lines", true)
        set(v) = p.edit().putBoolean("lines", v).apply()
}

private data class CodeColors(
    val bg: Color, val fg: Color, val gutter: Color, val gutterFg: Color, val currentLine: Color,
    val match: Color, val currentMatch: Color, val tok: Map<Tok, SpanStyle>,
)

/** Colori dell'editor: palette neon Cybernauti su fondo scuro. */
@Composable
private fun codeColors(): CodeColors {
    val tok = mapOf(
        Tok.KEYWORD to SpanStyle(color = Kimera.Magenta, fontWeight = FontWeight.Bold),
        Tok.TYPE to SpanStyle(color = Kimera.Violet),
        Tok.STRING to SpanStyle(color = Kimera.Lime),
        Tok.NUMBER to SpanStyle(color = Color(0xFFFFB074)),
        Tok.COMMENT to SpanStyle(color = Kimera.Faint, fontStyle = FontStyle.Italic),
        Tok.FUNCTION to SpanStyle(color = Kimera.Cyan),
        Tok.TAG to SpanStyle(color = Kimera.Magenta),
        Tok.ATTR to SpanStyle(color = Kimera.Cyan),
        Tok.HEADING to SpanStyle(color = Kimera.Cyan, fontWeight = FontWeight.Bold),
    )
    return remember {
        CodeColors(
            bg = Kimera.Bg,
            fg = Kimera.White,
            gutter = Kimera.Bg2,
            gutterFg = Color(0xFF5C6378),
            currentLine = Color(0x1FA65BFF),
            match = Color(0x55C6FF00),
            currentMatch = Color(0xAAFF2BD6),
            tok = tok,
        )
    }
}

private class HighlightTransformation(
    private val lang: Language,
    private val colors: CodeColors,
    private val matches: List<IntRange>,
    private val current: Int,
) : VisualTransformation {
    private var cacheText: String? = null
    private var cache: AnnotatedString? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = if (raw == cacheText && cache != null) cache!! else {
            val b = AnnotatedString.Builder(raw)
            Highlighter.tokenize(raw, lang).forEach { s ->
                colors.tok[s.tok]?.let { b.addStyle(it, s.start, s.end.coerceAtMost(raw.length)) }
            }
            matches.forEachIndexed { i, r ->
                if (r.last < raw.length) {
                    b.addStyle(SpanStyle(background = if (i == current) colors.currentMatch else colors.match), r.first, r.last + 1)
                }
            }
            b.toAnnotatedString().also { cacheText = raw; cache = it }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }

    override fun equals(other: Any?) = other is HighlightTransformation &&
        other.lang == lang && other.matches == matches && other.current == current && other.colors == colors

    override fun hashCode() = lang.hashCode() * 31 + matches.hashCode() * 7 + current
}

private val Symbols = listOf("⇥", "{", "}", "(", ")", "[", "]", "<", ">", "=", ";", ":", "\"", "'", "/", "\\", "|", "&", "!", "#", "_", "-", "+", "*", "$", "%")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodeEditorScreen(firstUri: Uri, firstName: String, host: EditorHost, action: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { EditorPrefs(context) }
    val buffers = remember { mutableStateListOf<EditorBuffer>() }
    var active by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }

    var fontSize by remember { mutableFloatStateOf(prefs.fontSize) }
    var wrap by remember { mutableStateOf(prefs.wrap) }
    var lineNumbers by remember { mutableStateOf(prefs.lineNumbers) }

    var menu by remember { mutableStateOf(false) }
    var tabMenu by remember { mutableStateOf(false) }
    var findOpen by remember { mutableStateOf(false) }
    var replaceOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var matchCase by remember { mutableStateOf(false) }
    var useRegex by remember { mutableStateOf(false) }
    var currentMatch by remember { mutableIntStateOf(-1) }
    var gotoLine by remember { mutableStateOf(false) }
    var closingTab by remember { mutableStateOf<EditorBuffer?>(null) }
    var confirmExit by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var showClaude by remember { mutableStateOf(false) }
    var askMode by remember { mutableStateOf<EditorBuffer?>(null) }

    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    LaunchedEffect(firstUri) {
        try {
            val b = loadBuffer(context, firstUri, firstName)
            when (action) {
                "edit", "find", "claude" -> b.readOnly = false
                "readonly" -> b.readOnly = true
                else -> { b.readOnly = true; askMode = b } // chiede come aprirlo
            }
            buffers += b
            if (action == "find") findOpen = true
            if (action == "claude") showClaude = true
        } catch (e: Throwable) {
            error = e.userMessage()
        }
    }

    val buf = buffers.getOrNull(active)

    fun task(label: String, block: suspend () -> Unit) = scope.launch {
        busy = label
        try { block() } catch (e: Throwable) { context.toast("Errore: ${e.userMessage()}") } finally { busy = null }
    }

    fun writeBuffer(b: EditorBuffer, dest: Uri) = task("Salvataggio…") {
        val text = b.value.text
        withContext(Dispatchers.IO) {
            val out = context.contentResolver.openOutputStream(dest, "wt") ?: error("Impossibile scrivere")
            out.use { it.write(TextCodec.encode(text, b.encoding)) }
        }
        if (b.uri != dest) {
            b.uri = dest
            b.name = FileUtils.displayName(context, dest)
            FileUtils.persistPermission(context, dest)
        }
        b.savedText = text
        context.toast("Salvato ${b.name}")
    }

    var saveAsTarget by remember { mutableStateOf<EditorBuffer?>(null) }
    val saveAs = rememberLauncherForActivityResult(CreateAnyDocument()) { dest ->
        val b = saveAsTarget
        saveAsTarget = null
        if (dest != null && b != null) writeBuffer(b, dest)
    }

    fun save(b: EditorBuffer) {
        val u = b.uri
        if (u != null && FileUtils.canWrite(context, u)) writeBuffer(b, u)
        else { saveAsTarget = b; saveAs.launch(CreateAnyDocument.request(b.name)) }
    }

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        FileUtils.persistPermission(context, uri)
        val existing = buffers.indexOfFirst { it.uri == uri }
        if (existing >= 0) { active = existing; return@rememberLauncherForActivityResult }
        task("Apertura…") {
            buffers += loadBuffer(context, uri, FileUtils.displayName(context, uri)).also { it.readOnly = true; askMode = it }
            active = buffers.lastIndex
        }
    }

    val toPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { dest ->
        val b = buf
        if (dest == null || b == null) return@rememberLauncherForActivityResult
        task("Conversione in PDF…") {
            withContext(Dispatchers.IO) {
                val tmp = File(context.cacheDir, "txt2pdf-${System.nanoTime()}.pdf")
                PdfOps.textToPdf(b.value.text, tmp)
                FileUtils.writeToUri(context, tmp, dest)
                tmp.delete()
            }
            host.open(dest, FileUtils.displayName(context, dest), "application/pdf")
        }
    }

    fun closeTab(b: EditorBuffer) {
        val i = buffers.indexOf(b)
        buffers.remove(b)
        if (buffers.isEmpty()) host.close() else active = (if (i <= active) active - 1 else active).coerceIn(0, buffers.lastIndex)
    }

    // ----- ricerca -----
    val text = buf?.value?.text.orEmpty()
    val search = remember(text, query, matchCase, useRegex) { TextSearch.find(text, query, matchCase, useRegex) }
    val matches = if (findOpen) search.getOrDefault(emptyList()) else emptyList()
    val lineStarts = remember(text) {
        buildList { add(0); text.forEachIndexed { i, c -> if (c == '\n') add(i + 1) } }
    }

    fun scrollTo(offset: Int) {
        val l = layout ?: return
        val line = l.getLineForOffset(offset.coerceIn(0, text.length))
        scope.launch {
            vScroll.animateScrollTo((l.getLineTop(line) - vScroll.viewportSize / 3).toInt().coerceAtLeast(0))
            if (!wrap) hScroll.animateScrollTo((l.getHorizontalPosition(offset, true) - 80f).toInt().coerceAtLeast(0))
        }
    }

    fun goToMatch(i: Int) {
        val b = buf ?: return
        if (matches.isEmpty()) return
        val idx = ((i % matches.size) + matches.size) % matches.size
        currentMatch = idx
        b.select(matches[idx].first, matches[idx].last + 1)
        scrollTo(matches[idx].first)
    }

    fun nextMatch(forward: Boolean) {
        val b = buf ?: return
        if (matches.isEmpty()) return
        val cursor = b.value.selection.min
        val idx = if (forward) matches.indexOfFirst { it.first > cursor }.let { if (it < 0) 0 else it }
        else matches.indexOfLast { it.first < cursor }.let { if (it < 0) matches.lastIndex else it }
        goToMatch(idx)
    }

    LaunchedEffect(matches) { if (currentMatch >= matches.size) currentMatch = -1 }

    BackHandler {
        when {
            findOpen -> findOpen = false
            buffers.any { it.dirty } -> confirmExit = true
            else -> host.close()
        }
    }

    val colors = codeColors()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { if (buffers.any { it.dirty }) confirmExit = true else host.close() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro")
                    }
                },
                title = {
                    Column {
                        Text(buf?.name ?: firstName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        buf?.let {
                            Text("${it.language.name} · ${it.encoding.label}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                actions = {
                    val b = buf ?: return@TopAppBar
                    if (!b.readOnly) {
                        IconButton(enabled = b.canUndo, onClick = b::undo) { Icon(Icons.AutoMirrored.Filled.Undo, "Annulla") }
                        IconButton(enabled = b.canRedo, onClick = b::redo) { Icon(Icons.AutoMirrored.Filled.Redo, "Ripeti") }
                    }
                    IconButton(onClick = { findOpen = !findOpen }) { Icon(Icons.Filled.Search, "Trova") }
                    if (!b.readOnly) IconButton(onClick = { save(b) }) { Icon(Icons.Filled.Save, "Salva") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Altro") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            @Composable
                            fun item(t: String, a: () -> Unit) = DropdownMenuItem(text = { Text(t) }, onClick = { menu = false; a() })
                            item("Chiedi all'IA…") { showClaude = true }
                            HorizontalDivider()
                            item("Salva come…") { saveAsTarget = b; saveAs.launch(CreateAnyDocument.request(b.name)) }
                            item("Trova e sostituisci") { findOpen = true; replaceOpen = true }
                            item("Vai alla riga…") { gotoLine = true }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("A capo automatico") },
                                trailingIcon = { Checkbox(checked = wrap, onCheckedChange = null) },
                                onClick = { wrap = !wrap; prefs.wrap = wrap },
                            )
                            DropdownMenuItem(
                                text = { Text("Numeri di riga") },
                                trailingIcon = { Checkbox(checked = lineNumbers, onCheckedChange = null) },
                                onClick = { lineNumbers = !lineNumbers; prefs.lineNumbers = lineNumbers },
                            )
                            item("Testo più grande") { fontSize = (fontSize + 1).coerceAtMost(28f); prefs.fontSize = fontSize }
                            item("Testo più piccolo") { fontSize = (fontSize - 1).coerceAtLeast(9f); prefs.fontSize = fontSize }
                            HorizontalDivider()
                            item("Converti in PDF…") { toPdf.launch(FileUtils.baseName(b.name) + ".pdf") }
                            item("Condividi") {
                                val f = File(context.cacheDir, "share-src").apply { writeBytes(TextCodec.encode(b.value.text, b.encoding)) }
                                FileUtils.share(context, f, b.name, CreateAnyDocument.mimeFor(b.name).takeIf { it != "application/octet-stream" } ?: "text/plain")
                            }
                            item("Chiudi scheda") { if (b.dirty) closingTab = b else closeTab(b) }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            // ----- schede -----
            Row(
                Modifier.fillMaxWidth().background(colors.gutter).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                buffers.forEachIndexed { i, b ->
                    val selected = i == active
                    Row(
                        Modifier
                            .clickable { active = i }
                            .background(if (selected) colors.bg else Color.Transparent)
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            (if (b.dirty) "● " else "") + b.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.primary else colors.gutterFg,
                            maxLines = 1,
                        )
                        IconButton(onClick = { if (b.dirty) closingTab = b else closeTab(b) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Close, "Chiudi ${b.name}", Modifier.size(16.dp))
                        }
                    }
                }
                Box {
                    IconButton(onClick = { tabMenu = true }) { Icon(Icons.Filled.Add, "Nuova scheda") }
                    DropdownMenu(expanded = tabMenu, onDismissRequest = { tabMenu = false }) {
                        DropdownMenuItem(text = { Text("Apri file…") }, onClick = { tabMenu = false; openFile.launch(arrayOf("*/*")) })
                        DropdownMenuItem(text = { Text("Nuovo file") }, onClick = {
                            tabMenu = false
                            buffers += EditorBuffer(null, "senza titolo ${buffers.size + 1}.txt", "", TextEncoding.DEFAULT)
                            active = buffers.lastIndex
                        })
                    }
                }
            }

            // ----- trova / sostituisci -----
            if (findOpen && buf != null) {
                Surface(tonalElevation = 2.dp) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SmallField(query, { query = it; currentMatch = -1 }, "Trova", Modifier.weight(1f), isError = search.isFailure)
                            Text(
                                when {
                                    search.isFailure -> "regex?"
                                    query.isEmpty() -> ""
                                    matches.isEmpty() -> "0"
                                    currentMatch >= 0 -> "${currentMatch + 1}/${matches.size}"
                                    else -> "${matches.size}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                            IconButton(onClick = { nextMatch(false) }, Modifier.size(36.dp)) { Icon(Icons.Filled.KeyboardArrowUp, "Precedente") }
                            IconButton(onClick = { nextMatch(true) }, Modifier.size(36.dp)) { Icon(Icons.Filled.KeyboardArrowDown, "Successivo") }
                            IconButton(onClick = { findOpen = false }, Modifier.size(36.dp)) { Icon(Icons.Filled.Close, "Chiudi ricerca") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(selected = matchCase, onClick = { matchCase = !matchCase }, label = { Text("Aa") })
                            FilterChip(selected = useRegex, onClick = { useRegex = !useRegex }, label = { Text(".*") })
                            FilterChip(selected = replaceOpen, onClick = { replaceOpen = !replaceOpen }, label = { Text("Sostituisci") })
                        }
                        if (replaceOpen && !buf.readOnly) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SmallField(replacement, { replacement = it }, if (useRegex) "Sostituisci con ($1…)" else "Sostituisci con", Modifier.weight(1f))
                                TextButton(enabled = matches.isNotEmpty(), onClick = {
                                    val b = buf
                                    val idx = currentMatch.takeIf { it in matches.indices }
                                    if (idx == null) {
                                        nextMatch(true)
                                    } else {
                                        val r = matches[idx]
                                        val before = b.value.text
                                        val newText = TextSearch.replaceOne(before, r, query, replacement, matchCase, useRegex)
                                        b.replaceAll(newText)
                                        // passa all'occorrenza successiva, dopo il testo appena inserito
                                        val after = r.last + 1 + (newText.length - before.length)
                                        val next = TextSearch.find(newText, query, matchCase, useRegex).getOrDefault(emptyList())
                                        val ni = next.indexOfFirst { it.first >= after }
                                        if (ni >= 0) {
                                            currentMatch = ni
                                            b.select(next[ni].first, next[ni].last + 1)
                                        } else {
                                            currentMatch = -1
                                            b.select(after)
                                        }
                                    }
                                }) { Text("Uno") }
                                TextButton(enabled = matches.isNotEmpty(), onClick = {
                                    val b = buf
                                    val n = matches.size
                                    b.replaceAll(TextSearch.replaceAll(b.value.text, query, replacement, matchCase, useRegex))
                                    currentMatch = -1
                                    context.toast("$n sostituzioni")
                                }) { Text("Tutti") }
                            }
                        }
                    }
                }
            }

            // ----- sola lettura -----
            if (buf != null && buf.readOnly) {
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Lock, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Sola lettura", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { buf.readOnly = false }) { Text("Abilita modifica") }
                }
            }

            // ----- area di testo -----
            Box(Modifier.weight(1f).fillMaxWidth().background(colors.bg)) {
                when {
                    error != null -> Text("Impossibile aprire il file: $error", Modifier.align(Alignment.Center).padding(24.dp))
                    buf == null -> Unit
                    else -> CodeArea(
                        buf = buf,
                        colors = colors,
                        fontSize = fontSize,
                        wrap = wrap,
                        lineNumbers = lineNumbers,
                        lineStarts = lineStarts,
                        matches = matches,
                        currentMatch = currentMatch,
                        vScroll = vScroll,
                        hScroll = hScroll,
                        layout = layout,
                        onLayout = { layout = it },
                    )
                }
                busy?.let { BusyOverlay(it) }
            }

            // ----- barra simboli -----
            if (buf != null && !buf.readOnly) {
                Row(
                    Modifier.fillMaxWidth().background(colors.gutter).horizontalScroll(rememberScrollState()).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Symbols.forEach { s ->
                        Surface(
                            onClick = { buf.insert(if (s == "⇥") buf.indentUnit else s) },
                            shape = RoundedCornerShape(6.dp),
                            color = colors.bg,
                            border = BorderStroke(1.dp, colors.gutterFg.copy(alpha = 0.3f)),
                        ) {
                            Text(
                                s,
                                fontFamily = Kimera.Mono,
                                color = colors.fg,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClaude && buf != null) {
        val b = buf
        AiPanel(
            subject = b.name,
            actions = CODE_ACTIONS,
            buildRequest = { instruction ->
                val sel = b.value.selection
                val selected = if (sel.collapsed) null else b.value.text.substring(sel.min, sel.max)
                AiRequest(
                    AI_SYSTEM,
                    "$instruction\n\nFile \"${b.name}\" (${b.language.name}):\n```\n${b.value.text}\n```" +
                        (selected?.let { "\n\nParte selezionata dall'utente:\n```\n$it\n```" } ?: ""),
                )
            },
            onDismiss = { showClaude = false },
            onOpenSettings = host::openSettings,
            applyLabel = "Sostituisci il codice",
            onApply = if (b.readOnly) null else { code -> b.replaceAll(code); context.toast("Codice aggiornato: puoi annullare con ↶") },
        )
    }

    askMode?.let { b ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { askMode = null },
            icon = { Icon(Icons.Filled.Lock, null) },
            title = { Text("Come vuoi aprire ${b.name}?") },
            text = {
                Text(
                    "In sola lettura puoi leggere, cercare e copiare senza rischiare modifiche per errore. " +
                        "Puoi abilitare la modifica in qualsiasi momento.",
                )
            },
            confirmButton = { TextButton(onClick = { b.readOnly = false; askMode = null }) { Text("Modifica") } },
            dismissButton = { TextButton(onClick = { b.readOnly = true; askMode = null }) { Text("Sola lettura") } },
        )
    }

    if (gotoLine) {
        TextInputDialog(
            title = "Vai alla riga",
            label = "Riga (1-${lineStarts.size})",
            confirm = "Vai",
            onDismiss = { gotoLine = false },
            onConfirm = { s ->
                gotoLine = false
                val n = s.trim().toIntOrNull()?.coerceIn(1, lineStarts.size) ?: return@TextInputDialog
                buf?.select(lineStarts[n - 1])
                scrollTo(lineStarts[n - 1])
            },
        )
    }

    closingTab?.let { b ->
        ConfirmDialog(
            title = "Chiudere ${b.name}?",
            message = "Ci sono modifiche non salvate che andranno perse.",
            confirm = "Chiudi senza salvare",
            onDismiss = { closingTab = null },
            onConfirm = { closingTab = null; closeTab(b) },
        )
    }

    if (confirmExit) {
        ConfirmDialog(
            title = "Modifiche non salvate",
            message = "Alcune schede hanno modifiche non salvate. Uscire comunque?",
            confirm = "Esci",
            onDismiss = { confirmExit = false },
            onConfirm = { confirmExit = false; host.close() },
        )
    }
}

@Composable
private fun SmallField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier, isError: Boolean = false) {
    val c = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = c.onSurface, fontSize = 15.sp, fontFamily = Kimera.Mono),
        cursorBrush = SolidColor(c.primary),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii),
        modifier = modifier,
        decorationBox = { inner ->
            Box(
                Modifier
                    .background(c.surface, RoundedCornerShape(8.dp))
                    .padding(1.dp)
                    .background(if (isError) c.errorContainer else c.surfaceVariant, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                if (value.isEmpty()) Text(placeholder, color = c.onSurfaceVariant, fontSize = 15.sp)
                inner()
            }
        },
    )
}

@Composable
private fun CodeArea(
    buf: EditorBuffer,
    colors: CodeColors,
    fontSize: Float,
    wrap: Boolean,
    lineNumbers: Boolean,
    lineStarts: List<Int>,
    matches: List<IntRange>,
    currentMatch: Int,
    vScroll: androidx.compose.foundation.ScrollState,
    hScroll: androidx.compose.foundation.ScrollState,
    layout: TextLayoutResult?,
    onLayout: (TextLayoutResult) -> Unit,
) {
    val density = LocalDensity.current
    val lang = buf.language
    val transformation = remember(lang, colors, matches, currentMatch) { HighlightTransformation(lang, colors, matches, currentMatch) }
    val style = TextStyle(fontFamily = Kimera.Mono, fontSize = fontSize.sp, color = colors.fg, lineHeight = (fontSize * 1.45f).sp)
    val gutterDigits = lineStarts.size.toString().length.coerceAtLeast(2)
    val context = LocalContext.current
    val gutterPaint = remember(fontSize, colors) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = androidx.core.content.res.ResourcesCompat.getFont(context, com.kimera.craft.R.font.jetbrains_mono_regular) ?: Typeface.MONOSPACE
            textSize = with(density) { (fontSize * 0.85f).sp.toPx() }
            color = colors.gutterFg.toArgb()
            textAlign = Paint.Align.RIGHT
        }
    }
    val gutterWidth = with(density) { (gutterPaint.measureText("0".repeat(gutterDigits)) + 20.dp.toPx()).toDp() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportWidth = maxWidth - (if (lineNumbers) gutterWidth else 0.dp)
        Row(Modifier.fillMaxSize().verticalScroll(vScroll)) {
            if (lineNumbers) {
                val l = layout
                val heightDp = with(density) { (l?.size?.height ?: 0).toDp() } + 24.dp
                val cursorLine = l?.let { lay ->
                    val off = buf.value.selection.start.coerceIn(0, buf.value.text.length)
                    lineStarts.binarySearch(off).let { if (it >= 0) it else -it - 2 }
                } ?: -1
                Canvas(Modifier.width(gutterWidth).height(heightDp).background(colors.gutter)) {
                    if (l == null || l.layoutInput.text.length != buf.value.text.length) return@Canvas
                    val top = vScroll.value.toFloat() - 200f
                    val bottom = vScroll.value + vScroll.viewportSize + 200f
                    val padTop = 12.dp.toPx()
                    // prima riga visibile con ricerca binaria
                    var lo = 0
                    var hi = lineStarts.lastIndex
                    while (lo < hi) {
                        val mid = (lo + hi) / 2
                        if (l.getLineTop(l.getLineForOffset(lineStarts[mid])) + padTop < top) lo = mid + 1 else hi = mid
                    }
                    drawIntoCanvas { canvas ->
                        var i = (lo - 1).coerceAtLeast(0)
                        while (i < lineStarts.size) {
                            val vl = l.getLineForOffset(lineStarts[i].coerceAtMost(l.layoutInput.text.length))
                            val y = l.getLineBaseline(vl) + padTop
                            if (y > bottom) break
                            gutterPaint.isFakeBoldText = i == cursorLine
                            canvas.nativeCanvas.drawText((i + 1).toString(), size.width - 10.dp.toPx(), y, gutterPaint)
                            i++
                        }
                    }
                }
            }
            Box(
                Modifier
                    .weight(1f)
                    .then(if (wrap) Modifier else Modifier.horizontalScroll(hScroll)),
            ) {
                BasicTextField(
                    value = buf.value,
                    onValueChange = { if (!buf.readOnly) autoIndent(buf, it) },
                    readOnly = buf.readOnly,
                    textStyle = style,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = transformation,
                    onTextLayout = onLayout,
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        capitalization = KeyboardCapitalization.None,
                        keyboardType = KeyboardType.Ascii,
                    ),
                    modifier = Modifier
                        .then(if (wrap) Modifier.fillMaxWidth() else Modifier.widthIn(min = viewportWidth))
                        .drawBehind {
                            // evidenzia la riga del cursore
                            val l = layout ?: return@drawBehind
                            val len = l.layoutInput.text.length
                            if (len != buf.value.text.length) return@drawBehind
                            val line = l.getLineForOffset(buf.value.selection.start.coerceIn(0, len))
                            val t = l.getLineTop(line) + 12.dp.toPx()
                            drawRect(colors.currentLine, Offset(0f, t), Size(size.width, l.getLineBottom(line) - l.getLineTop(line)))
                        }
                        .padding(start = 8.dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
                )
            }
        }
        Spacer(Modifier.height(0.dp))
    }
}

/** Mantiene il rientro della riga precedente quando si va a capo (e lo aumenta dopo "{", "(", "[" o ":"). */
private fun autoIndent(buf: EditorBuffer, new: TextFieldValue) {
    val old = buf.value
    val pos = new.selection.start
    if (new.text.length == old.text.length + 1 && new.selection.collapsed && pos > 0 && new.text[pos - 1] == '\n' &&
        new.text.regionMatches(0, old.text, 0, pos - 1)
    ) {
        val lineStart = new.text.lastIndexOf('\n', pos - 2) + 1
        val prev = new.text.substring(lineStart, pos - 1)
        var indent = prev.takeWhile { it == ' ' || it == '\t' }
        val t = prev.trimEnd()
        if (t.endsWith("{") || t.endsWith("(") || t.endsWith("[") || (buf.language.colonIndent && t.endsWith(":"))) {
            indent += buf.indentUnit
        }
        if (indent.isNotEmpty()) {
            val text = new.text.substring(0, pos) + indent + new.text.substring(pos)
            buf.update(TextFieldValue(text, androidx.compose.ui.text.TextRange(pos + indent.length)))
            return
        }
    }
    buf.update(new)
}

private const val ONLY_CODE = "Rispondi solo con il file completo aggiornato, senza spiegazioni e senza blocchi ```."

private val CODE_ACTIONS = listOf(
    AiAction("Spiega", "Spiega cosa fa questo codice, in modo chiaro, partendo dalla visione d'insieme."),
    AiAction("Trova bug", "Cerca bug, errori e problemi di sicurezza in questo codice. Per ognuno indica la riga, il problema e come correggerlo."),
    AiAction("Correggi i bug", "Correggi i bug di questo codice senza cambiarne il comportamento voluto. $ONLY_CODE", transform = true),
    AiAction("Migliora", "Rendi il codice più leggibile e manutenibile senza cambiarne il comportamento. $ONLY_CODE", transform = true),
    AiAction("Aggiungi commenti", "Aggiungi commenti utili in italiano dove servono, senza cambiare il codice. $ONLY_CODE", transform = true),
)
