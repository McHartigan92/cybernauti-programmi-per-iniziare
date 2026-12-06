package com.kimera.craft.formats.pdf

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimera.craft.core.EditorHost
import com.kimera.craft.core.FileUtils
import com.kimera.craft.core.ai.Claude
import com.kimera.craft.core.ai.AiRequest
import com.kimera.craft.ui.BusyOverlay
import com.kimera.craft.ui.AI_SYSTEM
import com.kimera.craft.ui.AiAction
import com.kimera.craft.ui.AiPanel
import com.kimera.craft.ui.ScanResult
import com.kimera.craft.ui.rememberDocumentScanner
import com.kimera.craft.ui.ConfirmDialog
import com.kimera.craft.ui.TextInputDialog
import com.kimera.craft.ui.toast
import com.kimera.craft.ui.userMessage
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private sealed interface LoadState {
    data object Loading : LoadState
    data class NeedPassword(val wrong: Boolean) : LoadState
    data object Ready : LoadState
    data class Failed(val message: String) : LoadState
}

private enum class Dialog { NONE, WATERMARK, PROTECT, DISCARD, DELETE, SEARCH }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PdfEditorScreen(uri: Uri, name: String, host: EditorHost, action: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val workDir = remember { FileUtils.newWorkDir(context, "pdf") }
    val ws = remember { PdfWorkspace(workDir) }
    DisposableEffect(Unit) { onDispose { ws.close() } }

    var state by remember { mutableStateOf<LoadState>(LoadState.Loading) }
    val source = remember { File(workDir, "source.pdf") }

    suspend fun tryOpen(password: String?) {
        state = LoadState.Loading
        state = try {
            if (!source.exists()) withContext(Dispatchers.IO) { FileUtils.copyToFile(context, uri, source) }
            ws.open(source, password)
            LoadState.Ready
        } catch (e: InvalidPasswordException) {
            LoadState.NeedPassword(wrong = password != null)
        } catch (e: Throwable) {
            LoadState.Failed(e.userMessage())
        }
    }
    LaunchedEffect(uri) { tryOpen(null) }

    var annotating by remember { mutableStateOf<Int?>(null) }
    var annotateTool by remember { mutableStateOf<String?>(null) }
    var actionDone by remember { mutableStateOf(false) }
    var fillingForm by remember { mutableStateOf(false) }
    var showSplit by remember { mutableStateOf(false) }
    var showClaude by remember { mutableStateOf(false) }
    var pendingDocx by remember { mutableStateOf<String?>(null) }
    var splitGroups by remember { mutableStateOf<List<List<Int>>>(emptyList()) }
    var selection by remember { mutableStateOf(setOf<Int>()) }
    var columns by remember { mutableIntStateOf(2) }
    var menuOpen by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(Dialog.NONE) }
    var extractedText by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var searchHits by remember { mutableStateOf<List<PdfOps.SearchHit>?>(null) }
    val gridState = rememberLazyGridState()
    var working by remember { mutableStateOf<String?>(null) }

    /** File da scrivere nella destinazione scelta con "Salva come" (null = documento corrente). */
    var pendingExport by remember { mutableStateOf<File?>(null) }
    var protectPassword by remember { mutableStateOf<String?>(null) }

    fun run(label: String, block: suspend () -> Unit) {
        scope.launch {
            working = label
            try {
                block()
            } catch (e: Throwable) {
                context.toast("Errore: ${e.userMessage()}")
            } finally {
                working = null
            }
        }
    }

    fun edit(label: String = "Modifica in corso…", block: PdfWorkspace.EditScope.() -> Unit) =
        run(label) { ws.edit(block) }

    val saveAs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { dest ->
        val export = pendingExport
        val password = protectPassword
        pendingExport = null
        protectPassword = null
        if (dest == null) return@rememberLauncherForActivityResult
        run("Salvataggio…") {
            withContext(Dispatchers.IO) {
                when {
                    password != null -> {
                        val tmp = File(workDir, "protected.pdf")
                        PdfOps.saveProtected(ws.current, password, tmp)
                        FileUtils.writeToUri(context, tmp, dest)
                        tmp.delete()
                    }
                    export != null -> {
                        FileUtils.writeToUri(context, export, dest)
                        export.delete()
                    }
                    else -> FileUtils.writeToUri(context, ws.current, dest)
                }
            }
            if (password == null && export == null) ws.markSaved()
            context.toast("Salvato")
        }
    }

    fun save() {
        if (FileUtils.canWrite(context, uri)) {
            run("Salvataggio…") {
                withContext(Dispatchers.IO) { FileUtils.writeToUri(context, ws.current, uri) }
                ws.markSaved()
                context.toast("Salvato")
            }
        } else {
            saveAs.launch(name)
        }
    }

    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked == null) return@rememberLauncherForActivityResult
        run("Inserimento PDF…") {
            val f = File(workDir, "insert-${System.nanoTime()}.pdf")
            withContext(Dispatchers.IO) { FileUtils.copyToFile(context, picked, f) }
            ws.edit { PdfOps.append(this, f) }
            f.delete()
        }
    }

    /** OCR di tutte le pagine scansionate: aggiunge il testo invisibile per cercare e copiare. */
    fun ocrAll() {
        run("Riconoscimento testo (OCR)…") {
            val found = mutableMapOf<Int, List<TextLine>>()
            for (i in 0 until ws.pageCount) {
                working = "OCR pagina ${i + 1} di ${ws.pageCount}…"
                if (ws.read { PdfTextLines.fromTextLayer(it, i) }.isNotEmpty()) continue
                val page = ws.render(i, 2000) ?: continue
                PdfTextLines.fromImage(page).takeIf { it.isNotEmpty() }?.let { found[i] = it }
            }
            if (found.isEmpty()) {
                context.toast("Nessuna pagina da riconoscere: il testo è già presente o non è stato trovato")
            } else {
                ws.edit { found.forEach { (i, l) -> PdfOps.addInvisibleText(doc, i, l) } }
                context.toast("Testo riconosciuto in ${found.size} pagine: ora puoi cercarlo e copiarlo")
            }
        }
    }

    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked ->
        if (picked.isEmpty()) return@rememberLauncherForActivityResult
        run("Inserimento immagini…") {
            val f = File(workDir, "images-${System.nanoTime()}.pdf")
            withContext(Dispatchers.IO) { PdfOps.imagesToPdf(context, picked, f) }
            ws.edit { PdfOps.append(this, f) }
            f.delete()
        }
    }

    val scanner = rememberDocumentScanner { result ->
        run("Aggiunta pagine scansionate…") {
            val f = File(workDir, "scan-${System.nanoTime()}.pdf")
            withContext(Dispatchers.IO) {
                when (result) {
                    is ScanResult.Pdf -> FileUtils.copyToFile(context, result.uri, f)
                    is ScanResult.Photos -> PdfOps.imagesToPdf(context, result.uris, f)
                }
            }
            ws.edit { PdfOps.append(this, f) }
            f.delete()
            context.toast("Pagine aggiunte in fondo al documento")
        }
    }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        val groups = splitGroups
        splitGroups = emptyList()
        if (tree == null || groups.isEmpty()) return@rememberLauncherForActivityResult
        run("Divisione in ${groups.size} file…") {
            val base = FileUtils.baseName(name)
            val digits = groups.size.toString().length
            withContext(Dispatchers.IO) {
                ws.read { doc ->
                    groups.forEachIndexed { i, pages ->
                        val tmp = File(workDir, "split-$i.pdf")
                        PdfOps.extract(doc, pages, tmp)
                        val label = if (pages.size == 1) "p${pages[0] + 1}" else "p${pages.first() + 1}-${pages.last() + 1}"
                        val out = FileUtils.createInTree(
                            context, tree, "$base-${(i + 1).toString().padStart(digits, '0')}-$label.pdf", "application/pdf",
                        )
                        FileUtils.writeToUri(context, tmp, out)
                        tmp.delete()
                    }
                }
            }
            context.toast("Creati ${groups.size} file")
        }
    }

    // strumento scelto dalla lama PDF del coltellino: parte appena il documento è pronto
    LaunchedEffect(state) {
        if (state != LoadState.Ready || actionDone || action == null) return@LaunchedEffect
        actionDone = true
        when (action) {
            "edit_text", "annotate", "sign" -> { annotateTool = action; annotating = 0 }
            "form" -> fillingForm = true
            "split" -> showSplit = true
            "extract_pages", "organize" -> {
                selection = setOf(0)
                context.toast("Tocca le pagine da selezionare, poi usa i pulsanti in basso")
            }
            "protect" -> dialog = Dialog.PROTECT
            "watermark" -> dialog = Dialog.WATERMARK
            "numbers" -> { edit { PdfOps.pageNumbers(doc) }; context.toast("Numeri di pagina aggiunti: puoi annullare con ↶") }
            "ocr" -> ocrAll()
            "extract_text" -> run("Estrazione testo…") { extractedText = ws.read(PdfOps::extractText) }
            "search" -> dialog = Dialog.SEARCH
            "append" -> pickPdf.launch(arrayOf("application/pdf"))
            "append_images" -> pickImages.launch(arrayOf("image/*"))
            "claude" -> showClaude = true
            "append_scan" -> scanner.launch()
        }
    }

    BackHandler(enabled = annotating == null && !fillingForm) {
        when {
            selection.isNotEmpty() -> selection = emptySet()
            ws.dirty -> dialog = Dialog.DISCARD
            else -> host.close()
        }
    }

    // Schermata di annotazione di una singola pagina
    if (fillingForm) {
        FormFillScreen(ws, onClose = { fillingForm = false })
        return
    }

    annotating?.let { index ->
        PageAnnotateScreen(ws, index, initialTool = annotateTool, onClose = { annotating = null; annotateTool = null })
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (selection.isNotEmpty()) {
                        IconButton(onClick = { selection = emptySet() }) { Icon(Icons.Filled.Close, "Annulla selezione") }
                    } else {
                        IconButton(onClick = { if (ws.dirty) dialog = Dialog.DISCARD else host.close() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro")
                        }
                    }
                },
                title = {
                    if (selection.isNotEmpty()) {
                        Text("${selection.size} selezionate")
                    } else {
                        Column {
                            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            if (state == LoadState.Ready) {
                                Text(
                                    "${ws.pageCount} pagine" + if (ws.dirty) " · modificato" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (state != LoadState.Ready) return@TopAppBar
                    if (selection.isNotEmpty()) {
                        IconButton(onClick = { selection = (0 until ws.pageCount).toSet() }) {
                            Icon(Icons.Filled.SelectAll, "Seleziona tutto")
                        }
                        return@TopAppBar
                    }
                    IconButton(onClick = { dialog = Dialog.SEARCH }) { Icon(Icons.Filled.Search, "Cerca") }
                    IconButton(enabled = ws.canUndo, onClick = { run("Annullo…") { ws.undo() } }) {
                        Icon(Icons.AutoMirrored.Filled.Undo, "Annulla")
                    }
                    IconButton(onClick = { columns = if (columns == 1) 2 else if (columns == 2) 3 else 1 }) {
                        Icon(if (columns == 1) Icons.Filled.GridView else Icons.Filled.ViewAgenda, "Cambia vista")
                    }
                    IconButton(onClick = ::save) { Icon(Icons.Filled.Save, "Salva") }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, "Altro") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            @Composable
                            fun item(text: String, action: () -> Unit) =
                                DropdownMenuItem(text = { Text(text) }, onClick = { menuOpen = false; action() })
                            item("Salva come…") { saveAs.launch(name) }
                            item("Salva con password…") { dialog = Dialog.PROTECT }
                            item("Condividi") { FileUtils.share(context, ws.current, name, "application/pdf") }
                            HorizontalDivider()
                            item("Aggiungi PDF in coda…") { pickPdf.launch(arrayOf("application/pdf")) }
                            item("Aggiungi immagini come pagine…") { pickImages.launch(arrayOf("image/*")) }
                            item("Aggiungi pagine dallo scanner…") { scanner.launch() }
                            item("Aggiungi pagina vuota") { edit { PdfOps.insertBlank(doc, doc.numberOfPages - 1) } }
                            item("Chiedi all'IA…") { showClaude = true }
                            HorizontalDivider()
                            item("Compila modulo…") { fillingForm = true }
                            item("Dividi in più file…") { showSplit = true }
                            item("Filigrana…") { dialog = Dialog.WATERMARK }
                            item("Numera pagine") { edit { PdfOps.pageNumbers(doc) } }
                            HorizontalDivider()
                            item("Rendi ricercabile (OCR)") { ocrAll() }
                            item("Estrai testo") {
                                run("Estrazione testo…") { extractedText = ws.read(PdfOps::extractText) }
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (selection.isNotEmpty() && state == LoadState.Ready) {
                BottomAppBar {
                    val sel = selection
                    IconButton(onClick = { edit { PdfOps.rotate(doc, sel, -90) } }) {
                        Icon(Icons.AutoMirrored.Filled.RotateLeft, "Ruota a sinistra")
                    }
                    IconButton(onClick = { edit { PdfOps.rotate(doc, sel, 90) } }) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, "Ruota a destra")
                    }
                    IconButton(onClick = {
                        val order = PdfOps.moveOrder(ws.pageCount, sel, -1)
                        edit { PdfOps.reorder(doc, order) }
                        selection = order.indices.filter { order[it] in sel }.toSet()
                    }) { Icon(Icons.Filled.ChevronLeft, "Sposta indietro") }
                    IconButton(onClick = {
                        val order = PdfOps.moveOrder(ws.pageCount, sel, 1)
                        edit { PdfOps.reorder(doc, order) }
                        selection = order.indices.filter { order[it] in sel }.toSet()
                    }) { Icon(Icons.Filled.ChevronRight, "Sposta avanti") }
                    IconButton(onClick = {
                        edit { PdfOps.duplicate(doc, sel) }
                        selection = emptySet()
                    }) { Icon(Icons.Filled.ContentCopy, "Duplica") }
                    IconButton(onClick = {
                        run("Estrazione pagine…") {
                            val out = File(workDir, "extract-${System.nanoTime()}.pdf")
                            ws.read { PdfOps.extract(it, sel.toList(), out) }
                            pendingExport = out
                            saveAs.launch(FileUtils.baseName(name) + "-pagine.pdf")
                        }
                    }) { Icon(Icons.Filled.Splitscreen, "Estrai in nuovo PDF") }
                    IconButton(onClick = { dialog = Dialog.DELETE }) { Icon(Icons.Filled.Delete, "Elimina") }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (val s = state) {
                LoadState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                is LoadState.Failed -> Column(Modifier.align(Alignment.Center).padding(24.dp)) {
                    Text("Impossibile aprire il PDF", style = MaterialTheme.typography.titleMedium)
                    Text(s.message, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = host::close) { Text("Chiudi") }
                }
                is LoadState.NeedPassword -> TextInputDialog(
                    title = "PDF protetto",
                    label = "Password",
                    password = true,
                    message = if (s.wrong) "Password errata, riprova." else "Questo documento richiede una password.",
                    confirm = "Apri",
                    onDismiss = host::close,
                    onConfirm = { pw -> scope.launch { tryOpen(pw) } },
                )
                LoadState.Ready -> PageGrid(
                    ws = ws,
                    state = gridState,
                    columns = columns,
                    selection = selection,
                    onTap = { i ->
                        if (selection.isNotEmpty()) {
                            selection = if (i in selection) selection - i else selection + i
                        } else {
                            annotating = i
                        }
                    },
                    onLongPress = { i -> selection = if (i in selection) selection - i else selection + i },
                )
            }
            working?.let { BusyOverlay(it) }
        }
    }

    when (dialog) {
        Dialog.WATERMARK -> TextInputDialog(
            title = "Filigrana",
            label = "Testo",
            initial = "RISERVATO",
            confirm = "Applica",
            onDismiss = { dialog = Dialog.NONE },
            onConfirm = { text ->
                dialog = Dialog.NONE
                edit { PdfOps.watermark(doc, text) }
            },
        )
        Dialog.PROTECT -> TextInputDialog(
            title = "Salva con password",
            label = "Password",
            password = true,
            message = "Verrà salvata una copia protetta: servirà la password per aprirla.",
            confirm = "Continua",
            onDismiss = { dialog = Dialog.NONE },
            onConfirm = { pw ->
                dialog = Dialog.NONE
                protectPassword = pw
                saveAs.launch(FileUtils.baseName(name) + "-protetto.pdf")
            },
        )
        Dialog.DISCARD -> ConfirmDialog(
            title = "Modifiche non salvate",
            message = "Uscire senza salvare? Le modifiche andranno perse.",
            confirm = "Esci",
            onDismiss = { dialog = Dialog.NONE },
            onConfirm = { dialog = Dialog.NONE; host.close() },
        )
        Dialog.DELETE -> ConfirmDialog(
            title = "Eliminare ${selection.size} pagine?",
            message = "Potrai recuperarle con Annulla finché non chiudi il documento.",
            confirm = "Elimina",
            onDismiss = { dialog = Dialog.NONE },
            onConfirm = {
                dialog = Dialog.NONE
                val sel = selection
                if (sel.size >= ws.pageCount) {
                    context.toast("Il documento deve avere almeno una pagina")
                } else {
                    edit { PdfOps.delete(doc, sel) }
                    selection = emptySet()
                }
            },
        )
        Dialog.SEARCH -> TextInputDialog(
            title = "Cerca nel testo",
            label = "Parola o frase",
            initial = searchQuery,
            confirm = "Cerca",
            onDismiss = { dialog = Dialog.NONE },
            onConfirm = { q ->
                dialog = Dialog.NONE
                searchQuery = q
                run("Ricerca…") { searchHits = ws.read { PdfOps.search(it, q) } }
            },
        )
        Dialog.NONE -> Unit
    }

    searchHits?.let { hits ->
        AlertDialog(
            onDismissRequest = { searchHits = null },
            title = { Text(if (hits.isEmpty()) "Nessun risultato" else "${hits.size} risultati per \"$searchQuery\"") },
            text = {
                if (hits.isEmpty()) {
                    Text("Il testo non è stato trovato. Se il PDF è una scansione, non contiene testo ricercabile.")
                } else {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(hits) { hit ->
                            ListItem(
                                headlineContent = { Text("Pagina ${hit.page + 1}") },
                                supportingContent = { Text(hit.snippet, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.clickable {
                                    searchHits = null
                                    scope.launch { gridState.animateScrollToItem(hit.page) }
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { searchHits = null }) { Text("Chiudi") } },
            dismissButton = {
                TextButton(onClick = { searchHits = null; dialog = Dialog.SEARCH }) { Text("Nuova ricerca") }
            },
        )
    }

    val saveDocx = rememberLauncherForActivityResult(com.kimera.craft.core.CreateAnyDocument()) { dest ->
        val markup = pendingDocx
        pendingDocx = null
        if (dest == null || markup == null) return@rememberLauncherForActivityResult
        run("Creazione documento…") {
            withContext(Dispatchers.IO) {
                com.kimera.craft.formats.document.WordFormat.write(
                    context, com.kimera.craft.formats.document.Markup.parse(markup), dest, FileUtils.displayName(context, dest),
                )
            }
            host.open(dest, FileUtils.displayName(context, dest), com.kimera.craft.formats.document.WordFormat.DOCX_MIME)
        }
    }

    if (showClaude) {
        AiPanel(
            subject = name,
            actions = PDF_ACTIONS,
            buildRequest = { instruction ->
                val file = ws.current
                if (file.length() <= Claude.MAX_PDF_BYTES) {
                    AiRequest(AI_SYSTEM, instruction, withContext(Dispatchers.IO) { file.readBytes() }, name)
                } else {
                    // PDF troppo grande da allegare: si invia il testo estratto
                    val text = ws.read(PdfOps::extractText)
                    AiRequest(AI_SYSTEM, "$instruction\n\nTesto del documento \"$name\":\n$text")
                }
            },
            onDismiss = { showClaude = false },
            onOpenSettings = host::openSettings,
            applyLabel = "Crea documento Word",
            onApply = { markup ->
                pendingDocx = markup
                saveDocx.launch(com.kimera.craft.core.CreateRequest(FileUtils.baseName(name) + ".docx", com.kimera.craft.formats.document.WordFormat.DOCX_MIME))
            },
        )
    }

    if (showSplit) {
        SplitDialog(
            pageCount = ws.pageCount,
            onDismiss = { showSplit = false },
            onConfirm = { groups ->
                showSplit = false
                splitGroups = groups
                context.toast("Scegli la cartella dove salvare i ${groups.size} file")
                pickFolder.launch(null)
            },
        )
    }

    extractedText?.let { text ->
        AlertDialog(
            onDismissRequest = { extractedText = null },
            title = { Text("Testo del documento") },
            text = {
                SelectionContainer(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(text.ifBlank { "Nessun testo trovato: probabilmente è una scansione. Usa \"Rendi ricercabile (OCR)\" dal menu." })
                }
            },
            confirmButton = { TextButton(onClick = { extractedText = null }) { Text("Chiudi") } },
            dismissButton = {
                TextButton(enabled = text.isNotBlank(), onClick = {
                    val f = File(workDir, "testo.txt").apply { writeText(text) }
                    FileUtils.share(context, f, FileUtils.baseName(name) + ".txt", "text/plain")
                }) { Text("Condividi") }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PageGrid(
    ws: PdfWorkspace,
    state: LazyGridState,
    columns: Int,
    selection: Set<Int>,
    onTap: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
) {
    val density = LocalDensity.current
    val screenPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val thumbPx = (screenPx / columns).coerceIn(200, 1600)

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = state,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(ws.pageCount, key = { "${ws.version}-$it" }) { index ->
            val selected = index in selection
            Column(
                Modifier
                    .padding(6.dp)
                    .combinedClickable(onClick = { onTap(index) }, onLongClick = { onLongPress(index) }),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val bmp by produceState<Bitmap?>(null, ws.version, index, thumbPx) {
                    value = ws.render(index, thumbPx)
                }
                val shape = RoundedCornerShape(6.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(bmp?.let { it.width.toFloat() / it.height } ?: 0.707f)
                        .background(Color.White, shape)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = shape,
                        ),
                ) {
                    bmp?.let {
                        Image(it.asImageBitmap(), "Pagina ${index + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    }
                    if (selected) {
                        Icon(
                            Icons.Filled.CheckCircle, null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                        )
                    }
                }
                Text("${index + 1}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun SplitDialog(pageCount: Int, onDismiss: () -> Unit, onConfirm: (List<List<Int>>) -> Unit) {
    var mode by remember { mutableIntStateOf(0) }
    var n by remember { mutableStateOf("2") }
    var ranges by remember { mutableStateOf("1-${(pageCount / 2).coerceAtLeast(1)}, ${(pageCount / 2 + 1).coerceAtMost(pageCount)}-$pageCount") }
    val result = runCatching {
        when (mode) {
            0 -> PdfOps.everyN(pageCount, 1)
            1 -> PdfOps.everyN(pageCount, n.trim().toIntOrNull() ?: 0)
            else -> PdfOps.parseRanges(ranges, pageCount)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dividi in più file") },
        text = {
            Column {
                listOf("Una pagina per file", "Ogni N pagine", "Per intervalli").forEachIndexed { i, label ->
                    Row(
                        Modifier.fillMaxWidth().clickable { mode = i },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = mode == i, onClick = { mode = i })
                        Text(label)
                    }
                }
                when (mode) {
                    1 -> OutlinedTextField(
                        value = n, onValueChange = { n = it.filter(Char::isDigit).take(4) },
                        label = { Text("Pagine per file") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    2 -> OutlinedTextField(
                        value = ranges, onValueChange = { ranges = it },
                        label = { Text("Intervalli, es. 1-3, 4, 5-9") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    result.fold(
                        onSuccess = { "Verranno creati ${it.size} file." },
                        onFailure = { it.message ?: "Valori non validi" },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (result.isSuccess) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = result.isSuccess, onClick = { result.getOrNull()?.let(onConfirm) }) { Text("Scegli cartella") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

private val PDF_ACTIONS = listOf(
    AiAction("Riassumi", "Fai un riassunto chiaro del documento: di cosa parla, punti chiave, date, importi e scadenze."),
    AiAction("Spiegamelo semplice", "Spiega questo documento in parole semplici, come a una persona non esperta. Dimmi se devo fare qualcosa e entro quando."),
    AiAction("Estrai i dati", "Estrai i dati importanti (nomi, indirizzi, date, importi, codici, scadenze) come elenco con '-'."),
    AiAction("Traduci in italiano", "Traduci in italiano tutto il contenuto del documento, mantenendo la struttura."),
    AiAction(
        "Rendi modificabile",
        "Trascrivi fedelmente tutto il testo del documento (anche se è una scansione) in questo formato: " +
            "una riga per paragrafo; '# ', '## ', '### ' per i titoli; '- ' per gli elenchi puntati; '1. ' per quelli numerati; " +
            "righe '| cella | cella |' per le tabelle; **grassetto** e *corsivo* dove serve. " +
            "Rispondi solo con il testo trascritto, senza commenti.",
        transform = true,
    ),
)
