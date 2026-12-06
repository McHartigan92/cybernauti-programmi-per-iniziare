package com.kimera.craft.ui

import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.PhoneAndroid
import com.kimera.craft.R
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Image
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PostAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimera.craft.BuildConfig
import com.kimera.craft.core.CreateAnyDocument
import com.kimera.craft.core.CreateRequest
import com.kimera.craft.core.FileUtils
import com.kimera.craft.core.FormatRegistry
import com.kimera.craft.core.RecentFile
import com.kimera.craft.formats.document.DocModel
import com.kimera.craft.formats.document.Markup
import com.kimera.craft.formats.document.WordFormat
import com.kimera.craft.formats.pdf.PdfOps
import com.kimera.craft.formats.pdf.ScanOcr
import com.kimera.craft.ui.theme.Eyebrow
import com.kimera.craft.ui.theme.Feature
import com.kimera.craft.ui.theme.FeatureTheme
import com.kimera.craft.ui.theme.Kimera
import com.kimera.craft.ui.theme.KimeraMascot
import com.kimera.craft.ui.theme.Wordmark
import com.kimera.craft.ui.theme.glass
import com.kimera.craft.ui.theme.neonBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private enum class PendingTool { MERGE, IMAGES, SCAN_PDF, SCAN_OCR }

/**
 * Una lama del coltellino: una famiglia di strumenti.
 * [left] = esce dal capo sinistro del manico; [angle] = direzione da aperta (gradi, 0 = destra, 90 = giù);
 * [length] = lunghezza in dp su uno schermo largo 360 dp.
 */
private data class Blade(
    val key: String,
    val label: String,
    val color: Color,
    val icon: ImageVector,
    val description: String,
    val left: Boolean,
    val angle: Float,
    val length: Float,
)

/** Uno strumento dentro una lama. */
private data class ToolItem(val section: String, val title: String, val subtitle: String, val icon: ImageVector, val run: () -> Unit)

private val BLADES = listOf(
    Blade("pdf", "PDF", Feature.Pdf, Icons.Filled.PictureAsPdf, "Modifica, firma, organizza e proteggi i tuoi PDF.", true, 262f, 140f),
    Blade("scan", "Scanner", Feature.Scan, Icons.Filled.DocumentScanner, "Dalla fotocamera a PDF, PDF ricercabile o documento modificabile.", true, 228f, 120f),
    Blade("img", "Immagini", Feature.Images, Icons.Filled.Image, "Ritaglia, togli lo sfondo, ridimensiona, cambia formato (JPG, PNG, WebP) o crea PDF.", true, 194f, 100f),
    Blade("docs", "Documenti", Feature.Docs, Icons.AutoMirrored.Filled.Article, "Word (.docx) e LibreOffice (.odt): scrivi, modifica, converti.", true, 158f, 115f),
    Blade("code", "Codice", Feature.Code, Icons.Filled.Code, "File di testo e codice: txt, bat, cmd, ps1, sh, json, xml, yaml, ini, md, py, js, kt, java, c, html, css, sql, log…", false, 282f, 135f),
    Blade("diary", "Diario", Feature.Diary, Icons.Filled.Key, "Il tuo diario in cassaforte, per giorni e ore, con vocali trascritti.", false, 318f, 120f),
    Blade("memo", "Memo", Feature.Memo, Icons.Filled.Mic, "Appunti e vocali veloci, con promemoria nei calendari.", false, 352f, 95f),
    Blade("audio", "Audio", Feature.Audio, Icons.Filled.GraphicEq, "File audio e vocali (mp3, m4a, ogg/opus di WhatsApp, wav…): ascolta e trascrivi tutto.", false, 75f, 115f),
    Blade("ia", "IA", Feature.Ai, Icons.Filled.AutoAwesome, "Facoltativa. Prima scelta: l'IA del telefono, offline. Oppure Claude (consigliata) o qualsiasi altra IA.", false, 30f, 120f),
)

private val DOC_MIMES = arrayOf(WordFormat.DOCX_MIME, WordFormat.ODT_MIME)

@Composable
fun HomeScreen(
    recents: List<RecentFile>,
    onOpen: (Uri, String?) -> Unit,
    onOpenRecent: (RecentFile) -> Unit,
    onRemoveRecent: (RecentFile) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenDiary: (memo: Boolean, action: String?) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var pendingTool by remember { mutableStateOf<PendingTool?>(null) }
    var pendingInputs by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var openBlade by rememberSaveable { mutableStateOf<String?>(null) }

    // apre un file e avvia subito lo strumento scelto
    var pendingAction by remember { mutableStateOf<String?>(null) }
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val action = pendingAction
        pendingAction = null
        if (uri != null) onOpen(uri, action)
    }
    fun openFor(mimes: Array<String>, action: String?) {
        pendingAction = action
        openDoc.launch(mimes)
    }

    val createOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { dest ->
        val tool = pendingTool
        val inputs = pendingInputs
        pendingTool = null
        pendingInputs = emptyList()
        if (dest == null || tool == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = when (tool) {
                PendingTool.MERGE -> "Unione PDF…"
                PendingTool.IMAGES -> "Conversione immagini…"
                PendingTool.SCAN_PDF, PendingTool.SCAN_OCR -> "Salvataggio scansione…"
            }
            try {
                withContext(Dispatchers.IO) {
                    val tmp = File(context.cacheDir, "tool-${System.nanoTime()}.pdf")
                    when (tool) {
                        PendingTool.MERGE -> PdfOps.merge(context, inputs, tmp)
                        PendingTool.IMAGES -> PdfOps.imagesToPdf(context, inputs, tmp)
                        PendingTool.SCAN_PDF, PendingTool.SCAN_OCR ->
                            if (inputs.size == 1 && context.contentResolver.getType(inputs[0]) == "application/pdf") FileUtils.copyToFile(context, inputs[0], tmp)
                            else PdfOps.imagesToPdf(context, inputs, tmp)
                    }
                    FileUtils.writeToUri(context, tmp, dest)
                    tmp.delete()
                }
                onOpen(dest, if (tool == PendingTool.SCAN_OCR) "ocr" else null)
            } catch (e: Throwable) {
                context.toast("Errore: ${e.userMessage()}")
            } finally {
                busy = null
            }
        }
    }

    val pickMerge = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        when {
            uris.isEmpty() -> Unit
            uris.size < 2 -> context.toast("Seleziona almeno due PDF")
            else -> {
                pendingTool = PendingTool.MERGE
                pendingInputs = uris
                createOut.launch("unito.pdf")
            }
        }
    }
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            pendingTool = PendingTool.IMAGES
            pendingInputs = uris
            createOut.launch("immagini.pdf")
        }
    }

    // scansione → documento Word modificabile (OCR sul telefono)
    var pendingMarkup by remember { mutableStateOf<String?>(null) }
    val createDocx = rememberLauncherForActivityResult(CreateAnyDocument()) { dest ->
        val markup = pendingMarkup
        pendingMarkup = null
        if (dest == null || markup == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                withContext(Dispatchers.IO) { WordFormat.write(context, Markup.parse(markup), dest, FileUtils.displayName(context, dest)) }
                onOpen(dest, "edit")
            } catch (e: Throwable) {
                context.toast("Errore: ${e.userMessage()}")
            }
        }
    }

    var scanMode by remember { mutableStateOf(PendingTool.SCAN_PDF) }
    var scanToWord by remember { mutableStateOf(false) }
    val scanner = rememberDocumentScanner { result ->
        val stamp = SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.ITALY).format(Date())
        val inputs = when (result) {
            is ScanResult.Pdf -> listOf(result.uri)
            is ScanResult.Photos -> result.uris
        }
        if (scanToWord) {
            scanToWord = false
            scope.launch {
                busy = "Riconoscimento testo (OCR)…"
                try {
                    val tmp = File(context.cacheDir, "scan-${System.nanoTime()}.pdf")
                    withContext(Dispatchers.IO) {
                        if (result is ScanResult.Pdf) FileUtils.copyToFile(context, result.uri, tmp)
                        else PdfOps.imagesToPdf(context, inputs, tmp)
                    }
                    val markup = ScanOcr.pdfToMarkup(tmp) { page, total -> busy = "OCR pagina $page di $total…" }
                    tmp.delete()
                    if (markup.isBlank()) {
                        context.toast("Nessun testo riconosciuto nella scansione")
                    } else {
                        pendingMarkup = markup
                        createDocx.launch(CreateRequest("Scansione $stamp.docx", WordFormat.DOCX_MIME))
                    }
                } catch (e: Throwable) {
                    context.toast("OCR non riuscito: ${e.userMessage()}")
                } finally {
                    busy = null
                }
            }
            return@rememberDocumentScanner
        }
        pendingTool = scanMode
        pendingInputs = inputs
        createOut.launch("Scansione $stamp.pdf")
    }

    /** Crea un file nuovo (vuoto) e lo apre già in modifica. */
    var newKind by remember { mutableStateOf<String?>(null) }
    val createNew = rememberLauncherForActivityResult(CreateAnyDocument()) { dest ->
        val kind = newKind
        newKind = null
        if (dest == null || kind == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (kind == "doc") WordFormat.write(context, DocModel.EMPTY, dest, FileUtils.displayName(context, dest))
                    else context.contentResolver.openOutputStream(dest, "wt")?.close()
                }
                onOpen(dest, "edit")
            } catch (e: Throwable) {
                context.toast("Errore: ${e.userMessage()}")
            }
        }
    }

    // ---------- strumenti di ogni lama ----------
    fun toolsFor(key: String): List<ToolItem> {
        val pdf = arrayOf("application/pdf")
        val any = arrayOf("*/*")
        return when (key) {
            "pdf" -> listOf(
                ToolItem("Modifica", "Modifica testo", "Tocca una riga e correggila; il vecchio testo sparisce davvero", Icons.Filled.EditNote) { openFor(pdf, "edit_text") },
                ToolItem("Modifica", "Annota e disegna", "Penna, evidenziatore, testo, bianchetto", Icons.Filled.Draw) { openFor(pdf, "annotate") },
                ToolItem("Modifica", "Firma", "Disegna o riusa la tua firma", Icons.Filled.Gesture) { openFor(pdf, "sign") },
                ToolItem("Modifica", "Compila modulo", "Campi testo, caselle, scelte", Icons.Filled.TextFields) { openFor(pdf, "form") },
                ToolItem("Pagine", "Organizza pagine", "Ruota, sposta, duplica, elimina", Icons.Filled.ViewModule) { openFor(pdf, "organize") },
                ToolItem("Pagine", "Unisci PDF", "Più file in uno", Icons.Filled.MergeType) { pickMerge.launch(pdf) },
                ToolItem("Pagine", "Dividi in più file", "Una pagina per file, ogni N pagine o per intervalli", Icons.AutoMirrored.Filled.CallSplit) { openFor(pdf, "split") },
                ToolItem("Pagine", "Estrai pagine", "Crea un nuovo PDF con le pagine scelte", Icons.Filled.CopyAll) { openFor(pdf, "extract_pages") },
                ToolItem("Pagine", "Aggiungi un altro PDF", "In coda al documento", Icons.Filled.PostAdd) { openFor(pdf, "append") },
                ToolItem("Pagine", "Aggiungi pagine dallo scanner", "Scegli il PDF, poi fotografa", Icons.Filled.DocumentScanner) { openFor(pdf, "append_scan") },
                ToolItem("Pagine", "Immagini → PDF", "Foto e screenshot in un PDF", Icons.Filled.PhotoLibrary) { pickImages.launch(arrayOf("image/*")) },
                ToolItem("Testo e OCR", "Rendi ricercabile (OCR)", "Per cercare e copiare il testo delle scansioni", Icons.Filled.DocumentScanner) { openFor(pdf, "ocr") },
                ToolItem("Testo e OCR", "Estrai testo", "Copia o condividi tutto il testo", Icons.AutoMirrored.Filled.Notes) { openFor(pdf, "extract_text") },
                ToolItem("Testo e OCR", "Cerca nel testo", "Trova parole e frasi", Icons.Filled.Search) { openFor(pdf, "search") },
                ToolItem("Finiture e sicurezza", "Proteggi con password", "Salva una copia cifrata", Icons.Filled.Lock) { openFor(pdf, "protect") },
                ToolItem("Finiture e sicurezza", "Filigrana", "Testo in trasparenza su tutte le pagine", Icons.Filled.WaterDrop) { openFor(pdf, "watermark") },
                ToolItem("Finiture e sicurezza", "Numeri di pagina", "1 / N in fondo a ogni pagina", Icons.Filled.FormatListNumbered) { openFor(pdf, "numbers") },
                ToolItem("Con l'IA", "Riassumi o spiega un PDF", "Con l'IA scelta, anche offline col telefono", Icons.Filled.AutoAwesome) { openFor(pdf, "claude") },
            )
            "scan" -> listOf(
                ToolItem("Scansiona", "Scansiona in PDF", "Bordi e raddrizzamento automatici", Icons.Filled.DocumentScanner) { scanMode = PendingTool.SCAN_PDF; scanner.launch() },
                ToolItem("Scansiona", "Scansiona e rendi ricercabile", "PDF con il testo riconosciuto (OCR)", Icons.Filled.Search) { scanMode = PendingTool.SCAN_OCR; scanner.launch() },
                ToolItem("Scansiona", "Scansiona in Word", "Testo modificabile con l'OCR, sul telefono", Icons.AutoMirrored.Filled.Article) { scanToWord = true; scanner.launch() },
                ToolItem("Scansiona", "Aggiungi pagine a un PDF", "Scegli il PDF, poi fotografa", Icons.Filled.PostAdd) { openFor(pdf, "append_scan") },
            )
            "img" -> listOf(
                ToolItem("Modifica", "Ritaglia", "Libero o 1:1, 4:3, 16:9…", Icons.Filled.Crop) { openFor(arrayOf("image/*"), "crop") },
                ToolItem("Modifica", "Togli lo sfondo", "Offline: tiene persone, animali e oggetti", Icons.Filled.AutoFixHigh) { openFor(arrayOf("image/*"), "bg") },
                ToolItem("Modifica", "Ridimensiona", "In percentuale o in pixel", Icons.Filled.PhotoSizeSelectLarge) { openFor(arrayOf("image/*"), "resize") },
                ToolItem("Modifica", "Apri e modifica", "Ruota, specchia, ritaglia, zoom", Icons.Filled.Image) { openFor(arrayOf("image/*"), null) },
                ToolItem("Converti", "Cambia formato", "JPG ⇄ PNG ⇄ WebP, con qualità", Icons.Filled.SaveAs) { openFor(arrayOf("image/*"), "convert") },
                ToolItem("Converti", "Un'immagine in PDF", "Una foto, un PDF", Icons.Filled.PictureAsPdf) { openFor(arrayOf("image/*"), "pdf") },
                ToolItem("Converti", "Più immagini in un PDF", "Le foto in un unico PDF", Icons.Filled.PhotoLibrary) { pickImages.launch(arrayOf("image/*")) },
            )
            "docs" -> listOf(
                ToolItem("Crea", "Nuovo documento Word", ".docx", Icons.Filled.NoteAdd) { newKind = "doc"; createNew.launch(CreateRequest("Documento.docx", WordFormat.DOCX_MIME)) },
                ToolItem("Crea", "Nuovo documento ODT", ".odt (LibreOffice)", Icons.Filled.NoteAdd) { newKind = "doc"; createNew.launch(CreateRequest("Documento.odt", WordFormat.ODT_MIME)) },
                ToolItem("Apri", "Leggi un documento", "Anteprima formattata", Icons.Filled.Description) { openFor(DOC_MIMES, null) },
                ToolItem("Apri", "Modifica un documento", "Si apre già in modifica", Icons.Filled.Edit) { openFor(DOC_MIMES, "edit") },
                ToolItem("Converti", "Esporta in PDF", "Impaginato A4", Icons.Filled.PictureAsPdf) { openFor(DOC_MIMES, "pdf") },
                ToolItem("Converti", "Esporta come testo", ".txt", Icons.AutoMirrored.Filled.TextSnippet) { openFor(DOC_MIMES, "txt") },
                ToolItem("Converti", "Converti DOCX ↔ ODT", "Da Word a LibreOffice e viceversa", Icons.Filled.SwapHoriz) { openFor(DOC_MIMES, "convert") },
                ToolItem("Con l'IA", "Correggi o migliora un testo", "Con l'IA scelta, anche offline col telefono", Icons.Filled.AutoAwesome) { openFor(DOC_MIMES, "claude") },
            )
            "code" -> listOf(
                ToolItem("Apri", "Apri in sola lettura", "Leggi, cerca e copia senza modificare per errore", Icons.Filled.Lock) { openFor(any, "readonly") },
                ToolItem("Apri", "Apri per modificare", "Con evidenziazione, schede, annulla/ripeti", Icons.Filled.LockOpen) { openFor(any, "edit") },
                ToolItem("Crea", "Nuovo file", "txt, bat, py, json… scegli tu l'estensione", Icons.Filled.NoteAdd) { newKind = "text"; createNew.launch(CreateRequest("nuovo.txt", "text/plain")) },
                ToolItem("Strumenti", "Cerca e sostituisci", "Anche con espressioni regolari", Icons.Filled.FindReplace) { openFor(any, "find") },
                ToolItem("Con l'IA", "Spiega o correggi del codice", "Con l'IA scelta, anche offline col telefono", Icons.Filled.AutoAwesome) { openFor(any, "claude") },
            )
            "diary" -> listOf(
                ToolItem("Diario", "Apri il diario", "In cassaforte, con password", Icons.Filled.Lock) { onOpenDiary(false, null) },
                ToolItem("Diario", "Scrivi una pagina", "Testo con data e ora", Icons.Filled.Edit) { onOpenDiary(false, "write") },
                ToolItem("Diario", "Registra un vocale", "Con trascrizione dal vivo", Icons.Filled.Mic) { onOpenDiary(false, "record") },
                ToolItem("Diario", "Cerca nel diario", "Anche nelle trascrizioni", Icons.Filled.Search) { onOpenDiary(false, "search") },
            )
            "memo" -> listOf(
                ToolItem("Memo", "Apri i memo", "Senza password", Icons.Filled.Description) { onOpenDiary(true, null) },
                ToolItem("Memo", "Nuovo memo", "Un appunto veloce", Icons.Filled.Edit) { onOpenDiary(true, "write") },
                ToolItem("Memo", "Memo con promemoria", "Poi aggiungilo ai calendari", Icons.Filled.Alarm) { onOpenDiary(true, "remind") },
                ToolItem("Memo", "Memo vocale", "Con trascrizione dal vivo", Icons.Filled.Mic) { onOpenDiary(true, "record") },
                ToolItem("Memo", "Cerca nei memo", "Anche nelle trascrizioni", Icons.Filled.Search) { onOpenDiary(true, "search") },
            )
            "audio" -> listOf(
                ToolItem("Audio", "Apri e ascolta", "mp3, m4a, ogg/opus, wav, flac, amr…", Icons.Filled.GraphicEq) { openFor(arrayOf("audio/*", "application/ogg"), null) },
                ToolItem("Audio", "Trascrivi un audio", "Tutto il file, anche lungo", Icons.AutoMirrored.Filled.Notes) { openFor(arrayOf("audio/*", "application/ogg"), "transcribe") },
                ToolItem("Audio", "Trascrivi e salva nei Memo", "Il testo finisce tra i tuoi memo", Icons.Filled.Description) { openFor(arrayOf("audio/*", "application/ogg"), "memo") },
                ToolItem("Audio", "Registra un vocale", "Con trascrizione dal vivo", Icons.Filled.Mic) { onOpenDiary(true, "record") },
            )
            "ia" -> listOf(
                ToolItem("Scegli l'IA", "IA del telefono · offline", "Niente internet né chiavi, se il telefono la supporta", Icons.Filled.PhoneAndroid) { onOpenSettings() },
                ToolItem("Scegli l'IA", "Claude, ChatGPT, Gemini e altre", "Online, con la tua chiave. Claude è la consigliata", Icons.Filled.Settings) { onOpenSettings() },
                ToolItem("Usalo su…", "Un PDF", "Riassumi, spiega, traduci, rendi modificabile", Icons.Filled.PictureAsPdf) { openFor(pdf, "claude") },
                ToolItem("Usalo su…", "Un documento", "Correggi, migliora, accorcia, traduci", Icons.AutoMirrored.Filled.Article) { openFor(DOC_MIMES, "claude") },
                ToolItem("Usalo su…", "Del codice", "Spiega, trova bug, migliora", Icons.Filled.Code) { openFor(any, "claude") },
            )
            else -> emptyList()
        }
    }

    Box(Modifier.fillMaxSize().neonBackdrop()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    KimeraMascot(Modifier.size(40.dp))
                    Spacer(Modifier.width(10.dp))
                    Wordmark(17.sp)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, "Impostazioni e IA", tint = Kimera.Muted)
                    }
                }
            }
            item {
                Column(Modifier.padding(top = 4.dp, bottom = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Eyebrow("// CN KIT")
                        if (BuildConfig.VERSION_NAME.contains("demo")) {
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "DEMO",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = Kimera.Mono),
                                color = Kimera.Bg,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Feature.Sign).padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Apri, firma,", style = MaterialTheme.typography.displaySmall, color = Kimera.White)
                    Text("scansiona.", style = MaterialTheme.typography.displaySmall.copy(brush = Kimera.Neon))
                    Spacer(Modifier.height(10.dp))
                    Text("Tutto sul telefono, anche offline.", style = MaterialTheme.typography.bodyLarge, color = Kimera.Muted)
                }
            }
            item { OpenAnyButton { openFor(arrayOf("*/*"), null) } }
            item {
                GhostButton("Scansiona", Icons.Filled.DocumentScanner, Modifier.fillMaxWidth()) {
                    scanMode = PendingTool.SCAN_PDF; scanner.launch()
                }
            }
            item { Eyebrow("CN KIT · attrezzi", Modifier.padding(top = 12.dp)) }
            item {
                CyberKnife(blades = BLADES, onBlade = { openBlade = it.key })
            }
            item { Eyebrow("Recenti", Modifier.padding(top = 8.dp)) }
            if (recents.isEmpty()) {
                item {
                    Text(
                        "I file che apri compariranno qui. Puoi anche usare \"Apri con\" o \"Condividi\" dalle altre app.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Kimera.Faint,
                    )
                }
            }
            items(recents, key = { it.uri.toString() }) { r ->
                val format = FormatRegistry.find(r.mime, r.name)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .glass(RoundedCornerShape(18.dp))
                        .clickable { onOpenRecent(r) }
                        .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Kimera.Panel2),
                        contentAlignment = Alignment.Center,
                    ) { Icon(format?.icon ?: Icons.Filled.InsertDriveFile, null, Modifier.size(20.dp), tint = format?.accent ?: Kimera.Orange) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, color = Kimera.White)
                        Text(
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(r.time)),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = Kimera.Mono),
                            color = Kimera.Faint,
                        )
                    }
                    IconButton(onClick = { onRemoveRecent(r) }) { Icon(Icons.Filled.Close, "Rimuovi dai recenti", tint = Kimera.Faint) }
                }
            }
        }
        BLADES.firstOrNull { it.key == openBlade }?.let { blade ->
            BladeScreen(blade, toolsFor(blade.key), onBack = { openBlade = null })
        }
        busy?.let { BusyOverlay(it) }
    }
}

@Composable
private fun OpenAnyButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(18.dp, shape, ambientColor = Kimera.Orange, spotColor = Kimera.Orange)
            .clip(shape)
            .background(Kimera.Orange)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.FolderOpen, null, Modifier.size(26.dp), tint = Kimera.Bg)
        Spacer(Modifier.width(14.dp))
        Column {
            Text("Apri qualsiasi file", style = MaterialTheme.typography.titleMedium, color = Kimera.Bg)
            Text(
                "PDF · documenti · immagini · audio e vocali · testo e codice",
                style = MaterialTheme.typography.bodySmall,
                color = Kimera.Bg.copy(alpha = 0.75f),
            )
        }
    }
}

@Composable
private fun GhostButton(text: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .height(54.dp)
            .clip(shape)
            .border(1.5.dp, Feature.Scan, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = Feature.Scan)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, color = Kimera.White)
    }
}

/**
 * Zone toccabili degli attrezzi sull'illustrazione del coltellino (cn_knife):
 * poligoni in coordinate normalizzate (0..1) sull'immagine, x e y alternati.
 */
private val KNIFE_HOTSPOTS: Map<String, FloatArray> = mapOf(
    "scan" to floatArrayOf(0.285f, 0.077f, 0.434f, 0.077f, 0.434f, 0.177f, 0.518f, 0.344f, 0.458f, 0.364f, 0.358f, 0.185f, 0.285f, 0.182f),
    "diary" to floatArrayOf(0.574f, 0.044f, 0.722f, 0.044f, 0.719f, 0.146f, 0.680f, 0.146f, 0.673f, 0.218f, 0.586f, 0.356f, 0.515f, 0.346f, 0.577f, 0.192f, 0.574f, 0.146f),
    "code" to floatArrayOf(0.886f, 0.172f, 0.941f, 0.190f, 0.882f, 0.251f, 0.618f, 0.385f, 0.568f, 0.344f, 0.849f, 0.203f),
    "pdf" to floatArrayOf(0.138f, 0.221f, 0.487f, 0.336f, 0.487f, 0.421f, 0.175f, 0.323f),
    "memo" to floatArrayOf(0.603f, 0.369f, 0.827f, 0.369f, 0.827f, 0.346f, 0.978f, 0.346f, 0.978f, 0.454f, 0.827f, 0.454f, 0.827f, 0.433f, 0.603f, 0.436f),
    "docs" to floatArrayOf(0.033f, 0.664f, 0.138f, 0.626f, 0.382f, 0.578f, 0.408f, 0.637f, 0.142f, 0.695f, 0.055f, 0.695f),
    "img" to floatArrayOf(0.381f, 0.618f, 0.467f, 0.646f, 0.292f, 0.823f, 0.219f, 0.900f, 0.110f, 0.849f, 0.206f, 0.779f),
    "audio" to floatArrayOf(0.445f, 0.644f, 0.522f, 0.644f, 0.550f, 0.754f, 0.588f, 0.818f, 0.588f, 0.951f, 0.515f, 0.951f, 0.474f, 0.782f, 0.445f, 0.705f),
    "ia" to floatArrayOf(0.533f, 0.613f, 0.603f, 0.613f, 0.724f, 0.705f, 0.816f, 0.705f, 0.820f, 0.829f, 0.662f, 0.829f, 0.662f, 0.763f, 0.524f, 0.669f),
)

private const val KNIFE_ASPECT = 1088f / 1560f

private fun FloatArray.contains(x: Float, y: Float): Boolean {
    var inside = false
    var j = size - 2
    var i = 0
    while (i < size) {
        val xi = this[i]; val yi = this[i + 1]; val xj = this[j]; val yj = this[j + 1]
        if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
        j = i
        i += 2
    }
    return inside
}

private fun FloatArray.distanceTo(x: Float, y: Float): Float {
    var best = Float.MAX_VALUE
    var i = 0
    while (i < size) {
        val ax = this[i]; val ay = this[i + 1]
        val bx = this[(i + 2) % size]; val by = this[(i + 3) % size]
        val dx = bx - ax; val dy = by - ay
        val t = (((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
        best = minOf(best, kotlin.math.hypot(x - (ax + t * dx), y - (ay + t * dy)))
        i += 2
    }
    return best
}

/**
 * Il coltellino CN KIT, sempre aperto: l'illustrazione 3D con un attrezzo per funzione.
 * Toccando un attrezzo si accende il suo contorno e si apre la sua pagina di strumenti.
 */
@Composable
private fun CyberKnife(blades: List<Blade>, onBlade: (Blade) -> Unit) {
    val byKey = remember(blades) { blades.associateBy { it.key } }
    var lit by remember { mutableStateOf<String?>(null) }
    val glow by animateFloatAsState(if (lit != null) 1f else 0f, label = "attrezzo")
    LaunchedEffect(lit) {
        val k = lit ?: return@LaunchedEffect
        kotlinx.coroutines.delay(160)
        byKey[k]?.let(onBlade)
        lit = null
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(KNIFE_ASPECT)
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, Kimera.Line, RoundedCornerShape(24.dp))
                .pointerInput(blades) {
                    detectTapGestures { pos ->
                        val x = pos.x / size.width
                        val y = pos.y / size.height
                        val hit = KNIFE_HOTSPOTS.entries.firstOrNull { it.value.contains(x, y) }?.key
                            ?: KNIFE_HOTSPOTS.entries.minByOrNull { it.value.distanceTo(x, y) }
                                ?.takeIf { it.value.distanceTo(x, y) < 0.035f }?.key
                        if (hit != null && hit in byKey) lit = hit
                    }
                },
        ) {
            Image(
                painterResource(R.drawable.cn_knife),
                contentDescription = "CN KIT: " + blades.joinToString { it.label },
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
            val k = lit
            if (k != null) {
                val color = byKey[k]?.color ?: Kimera.Orange
                val pts = KNIFE_HOTSPOTS.getValue(k)
                Canvas(Modifier.fillMaxSize()) {
                    val path = Path().apply {
                        moveTo(pts[0] * size.width, pts[1] * size.height)
                        var i = 2
                        while (i < pts.size) { lineTo(pts[i] * size.width, pts[i + 1] * size.height); i += 2 }
                        close()
                    }
                    drawPath(path, color.copy(alpha = 0.25f * glow))
                    drawPath(path, color.copy(alpha = 0.45f * glow), style = Stroke(8.dp.toPx(), join = StrokeJoin.Round))
                    drawPath(path, color.copy(alpha = glow), style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
                }
            }
        }
        Text(
            "Tocca un attrezzo per aprire i suoi strumenti",
            style = MaterialTheme.typography.bodySmall,
            color = Kimera.Faint,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Pagina di una lama: tutti i suoi strumenti, raggruppati. */
@Composable
private fun BladeScreen(blade: Blade, tools: List<ToolItem>, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    FeatureTheme(blade.color) {
        Box(Modifier.fillMaxSize().neonBackdrop(blade.color)) {
            LazyColumn(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro", tint = Kimera.White) }
                        Eyebrow("// attrezzo")
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                        Box(
                            Modifier.size(58.dp)
                                .shadow(14.dp, CircleShape, ambientColor = blade.color, spotColor = blade.color)
                                .clip(CircleShape).background(Kimera.Bg).border(2.dp, blade.color, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(blade.icon, null, tint = blade.color, modifier = Modifier.size(28.dp)) }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                blade.label,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    shadow = androidx.compose.ui.graphics.Shadow(blade.color.copy(alpha = 0.8f), blurRadius = 18f),
                                ),
                                color = blade.color,
                            )
                            Text(blade.description, style = MaterialTheme.typography.bodyMedium, color = Kimera.Muted)
                        }
                    }
                }
                var lastSection: String? = null
                tools.forEach { t ->
                    if (t.section != lastSection) {
                        lastSection = t.section
                        item(key = "s-${t.section}") { Eyebrow(t.section, Modifier.padding(top = 10.dp)) }
                    }
                    item(key = "t-${t.section}-${t.title}") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .glass(RoundedCornerShape(18.dp))
                                .clickable(onClick = t.run)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                                    .background(blade.color.copy(alpha = 0.12f))
                                    .border(1.dp, blade.color.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(t.icon, null, tint = blade.color, modifier = Modifier.size(22.dp)) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.title, style = MaterialTheme.typography.titleSmall, color = Kimera.White)
                                Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = Kimera.Faint)
                            }
                            Icon(Icons.Filled.ChevronRight, null, tint = Kimera.Faint)
                        }
                    }
                }
            }
        }
    }
}
