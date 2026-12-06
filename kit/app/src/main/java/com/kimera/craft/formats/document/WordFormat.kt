package com.kimera.craft.formats.document

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimera.craft.core.CreateAnyDocument
import com.kimera.craft.core.CreateRequest
import com.kimera.craft.core.DocumentFormat
import com.kimera.craft.core.EditorHost
import com.kimera.craft.core.FileUtils
import com.kimera.craft.core.ai.AiRequest
import com.kimera.craft.ui.BusyOverlay
import com.kimera.craft.ui.AI_SYSTEM
import com.kimera.craft.ui.AiAction
import com.kimera.craft.ui.AiPanel
import com.kimera.craft.ui.ConfirmDialog
import com.kimera.craft.ui.toast
import com.kimera.craft.ui.userMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Documenti di videoscrittura: Word (.docx) e LibreOffice/OpenOffice (.odt). */
object WordFormat : DocumentFormat {
    const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    const val ODT_MIME = "application/vnd.oasis.opendocument.text"

    override val id = "word"
    override val label = "Word / ODT"
    override val icon: ImageVector get() = Icons.AutoMirrored.Filled.Article
    override val accent get() = com.kimera.craft.ui.theme.Feature.Docs
    override val mimeTypes = listOf(DOCX_MIME, ODT_MIME)
    override val extensions = listOf("docx", "odt")

    fun isOdt(name: String, mime: String? = null) =
        mime == ODT_MIME || name.substringAfterLast('.', "").equals("odt", ignoreCase = true)

    fun read(context: Context, uri: Uri, name: String): DocModel {
        val input = context.contentResolver.openInputStream(uri) ?: error("Impossibile leggere il file")
        return input.use { if (isOdt(name, FileUtils.mimeType(context, uri))) OdtIO.read(it) else DocxIO.read(it) }
    }

    fun write(context: Context, doc: DocModel, uri: Uri, name: String) {
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Impossibile scrivere il file")
        out.use { if (isOdt(name)) OdtIO.write(doc, it) else DocxIO.write(doc, it) }
    }

    @Composable
    override fun Editor(uri: Uri, name: String, host: EditorHost, action: String?) = DocumentScreen(uri, name, host, action)
}

private enum class LineStyle(val prefix: String) { H1("# "), H2("## "), H3("### "), BULLET("- "), NUMBER("1. "), NORMAL("") }

private val linePrefix = Regex("^(#{1,3}\\s+|[-*•]\\s+|\\d+[.)]\\s+)")

/** Applica uno stile alla riga del cursore (o lo toglie se è già quello). */
private fun TextFieldValue.withLineStyle(style: LineStyle): TextFieldValue {
    val t = text
    val start = t.lastIndexOf('\n', (selection.min - 1).coerceAtLeast(-1)).let { if (selection.min == 0) 0 else it + 1 }
    val end = t.indexOf('\n', start).let { if (it < 0) t.length else it }
    val line = t.substring(start, end)
    val existing = linePrefix.find(line)?.value.orEmpty()
    val body = line.removePrefix(existing)
    val already = existing.trim() == style.prefix.trim() && style != LineStyle.NORMAL
    val newLine = (if (already) "" else style.prefix) + body
    val delta = newLine.length - line.length
    return TextFieldValue(t.replaceRange(start, end, newLine), TextRange((selection.end + delta).coerceIn(start, start + newLine.length)))
}

/** Racchiude la selezione tra [marker] (o inserisce la coppia al cursore). */
private fun TextFieldValue.wrap(marker: String): TextFieldValue {
    val s = selection.min
    val e = selection.max
    val sel = text.substring(s, e)
    if (sel.startsWith(marker) && sel.endsWith(marker) && sel.length >= 2 * marker.length) {
        val inner = sel.substring(marker.length, sel.length - marker.length)
        return TextFieldValue(text.replaceRange(s, e, inner), TextRange(s, s + inner.length))
    }
    val newText = text.replaceRange(s, e, marker + sel + marker)
    return TextFieldValue(newText, if (s == e) TextRange(s + marker.length) else TextRange(s, e + 2 * marker.length))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DocumentScreen(uri: Uri, name: String, host: EditorHost, action: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var model by remember { mutableStateOf<DocModel?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var savedMarkup by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var markup by remember { mutableStateOf(TextFieldValue("")) }
    var busy by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    var confirmLossySave by remember { mutableStateOf(false) }
    var showClaude by remember { mutableStateOf(false) }
    var currentUri by remember { mutableStateOf(uri) }
    var currentName by remember { mutableStateOf(name) }

    LaunchedEffect(uri) {
        try {
            val m = withContext(Dispatchers.IO) { WordFormat.read(context, uri, name) }
            model = m
            savedMarkup = Markup.toMarkup(m)
            markup = TextFieldValue(savedMarkup)
            // un documento nuovo e vuoto si apre direttamente in modifica
            if (savedMarkup.isBlank()) editing = true
        } catch (e: Throwable) {
            error = e.userMessage()
        }
    }

    val lost = model?.lost.orEmpty()
    val dirty = model != null && markup.text != savedMarkup

    fun current(): DocModel = Markup.parse(markup.text).copy(lost = lost)

    fun task(label: String, block: suspend () -> Unit) = scope.launch {
        busy = label
        try { block() } catch (e: Throwable) { context.toast("Errore: ${e.userMessage()}") } finally { busy = null }
    }

    fun writeTo(dest: Uri, destName: String) = task("Salvataggio…") {
        val doc = current()
        withContext(Dispatchers.IO) { WordFormat.write(context, doc, dest, destName) }
        savedMarkup = markup.text
        model = doc
        currentUri = dest
        currentName = destName
        context.toast("Salvato $destName")
    }

    val saveAs = rememberLauncherForActivityResult(CreateAnyDocument()) { dest ->
        if (dest == null) return@rememberLauncherForActivityResult
        FileUtils.persistPermission(context, dest)
        writeTo(dest, FileUtils.displayName(context, dest))
    }

    fun saveAsFormat(ext: String) {
        val base = FileUtils.baseName(currentName)
        saveAs.launch(CreateRequest("$base.$ext", if (ext == "odt") WordFormat.ODT_MIME else WordFormat.DOCX_MIME))
    }

    fun save(force: Boolean = false) {
        if (lost.isNotEmpty() && !force) { confirmLossySave = true; return }
        if (FileUtils.canWrite(context, currentUri)) writeTo(currentUri, currentName)
        else saveAsFormat(if (WordFormat.isOdt(currentName)) "odt" else "docx")
    }

    val exportPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { dest ->
        if (dest == null) return@rememberLauncherForActivityResult
        task("Creazione PDF…") {
            val doc = current()
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(dest, "wt")?.use { DocPdf.write(doc, it) } ?: error("Impossibile scrivere")
            }
            host.open(dest, FileUtils.displayName(context, dest), "application/pdf")
        }
    }
    val exportTxt = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { dest ->
        if (dest == null) return@rememberLauncherForActivityResult
        task("Esportazione…") {
            val txt = DocPdf.plainText(current())
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(dest, "wt")?.use { it.write(txt.toByteArray()) } ?: error("Impossibile scrivere")
            }
            context.toast("Esportato")
        }
    }

    // strumento scelto dalla lama Documenti del coltellino
    var actionDone by remember { mutableStateOf(false) }
    LaunchedEffect(model) {
        if (model == null || actionDone || action == null) return@LaunchedEffect
        actionDone = true
        when (action) {
            "edit" -> editing = true
            "pdf" -> exportPdf.launch(FileUtils.baseName(currentName) + ".pdf")
            "txt" -> exportTxt.launch(FileUtils.baseName(currentName) + ".txt")
            "convert" -> saveAsFormat(if (WordFormat.isOdt(currentName)) "docx" else "odt")
            "claude" -> showClaude = true
        }
    }

    BackHandler { if (dirty) confirmExit = true else host.close() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { if (dirty) confirmExit = true else host.close() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro")
                    }
                },
                title = {
                    Text(if (dirty) "$currentName •" else currentName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                actions = {
                    if (model == null) return@TopAppBar
                    IconButton(onClick = {
                        if (editing) model = current()
                        editing = !editing
                    }) {
                        Icon(if (editing) Icons.Filled.Visibility else Icons.Filled.Edit, if (editing) "Anteprima" else "Modifica")
                    }
                    IconButton(enabled = dirty, onClick = { save() }) { Icon(Icons.Filled.Save, "Salva") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Altro") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            @Composable
                            fun item(t: String, a: () -> Unit) = DropdownMenuItem(text = { Text(t) }, onClick = { menu = false; a() })
                            item("Chiedi all'IA…") { showClaude = true }
                            HorizontalDivider()
                            item("Salva come Word (.docx)…") { saveAsFormat("docx") }
                            item("Salva come ODT (.odt)…") { saveAsFormat("odt") }
                            HorizontalDivider()
                            item("Esporta in PDF…") { exportPdf.launch(FileUtils.baseName(currentName) + ".pdf") }
                            item("Esporta come testo…") { exportTxt.launch(FileUtils.baseName(currentName) + ".txt") }
                            item("Condividi") {
                                task("Preparazione…") {
                                    val f = File(context.cacheDir, "share-doc")
                                    withContext(Dispatchers.IO) {
                                        f.outputStream().use { if (WordFormat.isOdt(currentName)) OdtIO.write(current(), it) else DocxIO.write(current(), it) }
                                    }
                                    FileUtils.share(context, f, currentName, if (WordFormat.isOdt(currentName)) WordFormat.ODT_MIME else WordFormat.DOCX_MIME)
                                }
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).imePadding()) {
            val m = model
            when {
                error != null -> Text("Impossibile aprire il documento: $error", Modifier.align(Alignment.Center).padding(24.dp))
                m == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                editing -> Column(Modifier.fillMaxSize()) {
                    FormatBar(
                        onLine = { markup = markup.withLineStyle(it) },
                        onWrap = { markup = markup.wrap(it) },
                        onTable = {
                            val s = markup.selection.min
                            val t = markup.text
                            val lead = if (s > 0 && t[s - 1] != '\n') "\n" else ""
                            val ins = "$lead| Colonna 1 | Colonna 2 |\n|  |  |\n"
                            markup = TextFieldValue(t.replaceRange(s, markup.selection.max, ins), TextRange(s + ins.length))
                        },
                    )
                    if (lost.isNotEmpty()) LostBanner(lost)
                    BasicTextField(
                        value = markup,
                        onValueChange = { markup = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    )
                }
                else -> Preview(m, lost)
            }
            busy?.let { BusyOverlay(it) }
        }
    }

    if (showClaude) {
        AiPanel(
            subject = currentName,
            actions = DOC_ACTIONS,
            buildRequest = { instruction ->
                AiRequest(
                    AI_SYSTEM,
                    "$instruction\n\nDocumento \"$currentName\" (una riga per paragrafo; # titoli, **grassetto**, *corsivo*, " +
                        "__sottolineato__, - elenchi, 1. elenchi numerati, | tabelle |):\n\n${markup.text}",
                )
            },
            onDismiss = { showClaude = false },
            onOpenSettings = host::openSettings,
            applyLabel = "Sostituisci il testo",
            onApply = { result ->
                markup = TextFieldValue(result)
                model = current()
                context.toast("Testo aggiornato: controllalo e salva")
            },
        )
    }

    if (confirmExit) {
        ConfirmDialog(
            title = "Modifiche non salvate",
            message = "Uscire senza salvare?",
            confirm = "Esci",
            onDismiss = { confirmExit = false },
            onConfirm = { confirmExit = false; host.close() },
        )
    }
    if (confirmLossySave) {
        ConfirmDialog(
            title = "Attenzione",
            message = "Questo documento contiene ${lost.joinToString()} che CyberNautiKit non può conservare. " +
                "Se sovrascrivi il file andranno persi. Ti consiglio di salvare una copia.",
            confirm = "Salva una copia",
            dismissLabel = "Sovrascrivi",
            onDismissRequest = { confirmLossySave = false },
            onDismiss = { confirmLossySave = false; save(force = true) },
            onConfirm = { confirmLossySave = false; saveAsFormat(if (WordFormat.isOdt(currentName)) "odt" else "docx") },
        )
    }
}

@Composable
private fun LostBanner(lost: Set<String>) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Text(
            "Contiene ${lost.joinToString()}: sono visibili nell'originale ma non vengono conservati se salvi.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun FormatBar(onLine: (LineStyle) -> Unit, onWrap: (String) -> Unit, onTable: () -> Unit) {
    Surface(tonalElevation = 2.dp) {
        Column {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { onLine(LineStyle.H1) }) { Text("T1", fontWeight = FontWeight.Bold) }
                TextButton(onClick = { onLine(LineStyle.H2) }) { Text("T2", fontWeight = FontWeight.Bold) }
                TextButton(onClick = { onLine(LineStyle.H3) }) { Text("T3", fontWeight = FontWeight.Bold) }
                TextButton(onClick = { onWrap("**") }) { Text("G", fontWeight = FontWeight.Bold) }
                TextButton(onClick = { onWrap("*") }) { Text("C", fontStyle = FontStyle.Italic) }
                TextButton(onClick = { onWrap("__") }) { Text("S", textDecoration = TextDecoration.Underline) }
                TextButton(onClick = { onLine(LineStyle.BULLET) }) { Text("• Elenco") }
                TextButton(onClick = { onLine(LineStyle.NUMBER) }) { Text("1. Elenco") }
                TextButton(onClick = onTable) { Text("Tabella") }
                TextButton(onClick = { onLine(LineStyle.NORMAL) }) { Text("Normale") }
            }
            Text(
                "Una riga = un paragrafo · # titolo · **grassetto** · *corsivo* · __sottolineato__ · - elenco · | tabella |",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
            )
        }
    }
}

private fun annotated(runs: List<Run>): AnnotatedString = buildAnnotatedString {
    for (r in runs) {
        val start = length
        append(r.text)
        addStyle(
            SpanStyle(
                fontWeight = if (r.bold) FontWeight.Bold else null,
                fontStyle = if (r.italic) FontStyle.Italic else null,
                textDecoration = if (r.underline) TextDecoration.Underline else null,
            ),
            start, length,
        )
    }
}

@Composable
private fun Preview(doc: DocModel, lost: Set<String>) {
    val numbers = remember(doc) {
        var n = 0
        doc.blocks.map { b -> if (b is Block.Para && b.list == ListKind.NUMBER) ++n else { n = 0; 0 } }
    }
    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (lost.isNotEmpty()) item { LostBanner(lost) }
        itemsIndexed(doc.blocks) { i, b ->
            when (b) {
                is Block.Para -> {
                    val style = when (b.heading) {
                        1 -> MaterialTheme.typography.headlineMedium
                        2 -> MaterialTheme.typography.titleLarge
                        3 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.bodyLarge
                    }.let { if (b.heading > 0) it.copy(fontWeight = FontWeight.Bold) else it }
                    val prefix = when (b.list) {
                        ListKind.BULLET -> "•  "
                        ListKind.NUMBER -> "${numbers[i]}.  "
                        ListKind.NONE -> ""
                    }
                    Row(Modifier.padding(start = if (prefix.isNotEmpty()) 12.dp else 0.dp)) {
                        if (prefix.isNotEmpty()) Text(prefix, style = style)
                        Text(annotated(b.runs), style = style)
                    }
                }
                is Block.Table -> {
                    val cols = b.rows.maxOf { it.size }.coerceAtLeast(1)
                    Column(Modifier.border(1.dp, MaterialTheme.colorScheme.outline)) {
                        b.rows.forEach { row ->
                            Row(Modifier.height(IntrinsicSize.Min)) {
                                for (c in 0 until cols) {
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                            .padding(6.dp),
                                    ) {
                                        Text(annotated(row.getOrNull(c).orEmpty()), style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val KEEP_FORMAT = "Rispondi solo con il documento completo, nello stesso formato (una riga per paragrafo, stessi marcatori), senza commenti."

private val DOC_ACTIONS = listOf(
    AiAction("Riassumi", "Fai un riassunto chiaro di questo documento."),
    AiAction("Correggi errori", "Correggi ortografia, grammatica e punteggiatura senza cambiare lo stile né il contenuto. $KEEP_FORMAT", transform = true),
    AiAction("Migliora lo stile", "Rendi il testo più chiaro, scorrevole e professionale, mantenendo il significato. $KEEP_FORMAT", transform = true),
    AiAction("Accorcia", "Riduci il testo di circa un terzo mantenendo le informazioni importanti. $KEEP_FORMAT", transform = true),
    AiAction("Traduci in inglese", "Traduci il documento in inglese. $KEEP_FORMAT", transform = true),
)
