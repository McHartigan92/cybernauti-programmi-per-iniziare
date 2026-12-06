package com.kimera.craft.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subject
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.kimera.craft.core.ai.AiRequest
import com.kimera.craft.core.vault.EntryKind
import com.kimera.craft.core.vault.EntryStore
import com.kimera.craft.core.vault.MemoStore
import com.kimera.craft.core.vault.TranscriptState
import com.kimera.craft.core.vault.VaultEntry
import com.kimera.craft.core.vault.VaultStore
import com.kimera.craft.core.voice.LiveTranscriber
import com.kimera.craft.core.voice.Transcriber
import com.kimera.craft.core.voice.TranscriptionException
import com.kimera.craft.core.voice.VoiceRecorder
import com.kimera.craft.ui.theme.Eyebrow
import com.kimera.craft.ui.theme.Feature
import com.kimera.craft.ui.theme.FeatureTheme
import com.kimera.craft.ui.theme.LocalAccent
import com.kimera.craft.ui.theme.Kimera
import com.kimera.craft.ui.theme.glass
import com.kimera.craft.ui.theme.neonBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val IT = Locale.ITALIAN
private fun hhmm(t: Long) = SimpleDateFormat("HH:mm", IT).format(Date(t))
private fun duration(ms: Long): String = "%d:%02d".format(ms / 60000, (ms / 1000) % 60)
private fun dayKey(t: Long): Long = Calendar.getInstance().apply {
    timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun dayLabel(day: Long): String {
    val today = dayKey(System.currentTimeMillis())
    return when (day) {
        today -> "Oggi"
        today - 86_400_000L -> "Ieri"
        else -> SimpleDateFormat("EEEE d MMMM yyyy", IT).format(Date(day)).replaceFirstChar { it.uppercase() }
    }
}

/** Preferenza: usare il riconoscimento vocale online se quello sul telefono non c'è. null = chiedi. */
private class VoicePrefs(context: Context) {
    private val p = context.getSharedPreferences("voice", Context.MODE_PRIVATE)
    var allowOnline: Boolean?
        get() = if (p.contains("online")) p.getBoolean("online", false) else null
        set(v) { if (v == null) p.edit().remove("online").apply() else p.edit().putBoolean("online", v).apply() }
}

/** Un solo lettore audio per tutta la schermata. */
private class Player(private val context: Context, private val store: EntryStore) {
    var playingId by mutableStateOf<String?>(null)
    var paused by mutableStateOf(false)
    var position by mutableFloatStateOf(0f)
    private var mp: MediaPlayer? = null
    private var file: File? = null

    suspend fun toggle(e: VaultEntry) {
        if (playingId == e.id) {
            mp?.let { if (it.isPlaying) { it.pause(); paused = true } else { it.start(); paused = false } }
            return
        }
        stop()
        val f = store.audioToTemp(e, File(context.cacheDir, "vaultplay"))
        file = f
        mp = MediaPlayer().apply {
            setDataSource(f.path)
            setOnCompletionListener { stop() }
            prepare()
            start()
        }
        playingId = e.id
        paused = false
    }

    fun seek(fraction: Float) {
        mp?.let { it.seekTo((it.duration * fraction).toInt()); position = fraction }
    }

    fun tick() {
        mp?.let { if (it.duration > 0) position = it.currentPosition.toFloat() / it.duration }
    }

    fun stop() {
        runCatching { mp?.stop() }
        mp?.release()
        mp = null
        file?.delete() // il file in chiaro non resta sul telefono
        file = null
        playingId = null
        position = 0f
    }
}

/** Diario (in cassaforte, con password) oppure Memo (senza password, collegabili al calendario). */
@Composable
fun DiaryScreen(startOnMemo: Boolean, onClose: () -> Unit, onOpenSettings: () -> Unit, startAction: String? = null) {
    val context = LocalContext.current
    BackHandler(onBack = onClose)
    if (startOnMemo) {
        val memos = remember { MemoStore.get(context) }
        FeatureTheme(Feature.Memo) {
            Box(Modifier.fillMaxSize().neonBackdrop(LocalAccent.current)) {
                DiaryContent(memos, null, EntryKind.MEMO, onClose, onOpenSettings, startAction)
            }
        }
        return
    }
    val vault = remember { VaultStore.get(context) }
    FeatureTheme(Feature.Diary) {
        Box(Modifier.fillMaxSize().neonBackdrop(LocalAccent.current)) {
            when {
                !vault.isSetUp -> VaultSetup(vault, onClose)
                !vault.unlocked -> VaultUnlock(vault, onClose)
                else -> DiaryContent(vault, vault, EntryKind.DIARY, onClose, onOpenSettings, startAction)
            }
        }
    }
}

// ---------------- creazione e sblocco ----------------

@Composable
private fun VaultFrame(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro") }
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(LocalAccent.current.copy(alpha = 0.12f))
                .border(1.dp, LocalAccent.current.copy(alpha = 0.5f), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Lock, null, tint = LocalAccent.current, modifier = Modifier.size(30.dp)) }
        Spacer(Modifier.height(18.dp))
        Eyebrow("// cassaforte")
        Spacer(Modifier.height(6.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        content()
    }
}

@Composable
private fun PasswordField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun VaultSetup(vault: VaultStore, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    VaultFrame("Crea la tua cassaforte", onClose) {
        Text(
            "Diario e memo (testi, vocali e trascrizioni) vengono cifrati con questa password e restano solo sul telefono.",
            color = Kimera.Muted,
        )
        Spacer(Modifier.height(16.dp))
        PasswordField(p1, "Password") { p1 = it }
        Spacer(Modifier.height(8.dp))
        PasswordField(p2, "Ripeti la password") { p2 = it }
        Spacer(Modifier.height(12.dp))
        Text(
            "Importante: se dimentichi la password i contenuti NON si possono recuperare, nemmeno da noi.",
            style = MaterialTheme.typography.bodySmall,
            color = Feature.Memo,
        )
        Spacer(Modifier.height(16.dp))
        val ok = p1.length >= 4 && p1 == p2
        PillButton(if (busy) "Creazione…" else "Crea cassaforte", Icons.Filled.Lock, enabled = ok && !busy) {
            busy = true
            scope.launch { vault.setup(p1); busy = false }
        }
        if (p2.isNotEmpty() && p1 != p2) Text("Le password non coincidono", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (p1.isNotEmpty() && p1.length < 4) Text("Almeno 4 caratteri", color = Kimera.Faint, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun VaultUnlock(vault: VaultStore, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var p by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    VaultFrame("Diario e memo", onClose) {
        Text("Inserisci la password per aprire la cassaforte.", color = Kimera.Muted)
        Spacer(Modifier.height(16.dp))
        PasswordField(p, "Password") { p = it; wrong = false }
        if (wrong) Text("Password errata", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
        PillButton(if (busy) "Apertura…" else "Apri", Icons.Filled.Lock, enabled = p.isNotEmpty() && !busy) {
            busy = true
            scope.launch { wrong = !vault.unlock(p); busy = false }
        }
    }
}

@Composable
private fun PillButton(text: String, icon: ImageVector, enabled: Boolean = true, color: Color = Kimera.White, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) color else Kimera.Panel2)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (enabled) Kimera.Bg else Kimera.Faint)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, color = if (enabled) Kimera.Bg else Kimera.Faint)
    }
}

// ---------------- contenuto ----------------

private sealed interface Row2 {
    data class Day(val day: Long, val entries: List<VaultEntry>) : Row2
    data class Item(val entry: VaultEntry, val showHour: Boolean) : Row2
}

@Composable
private fun DiaryContent(store: EntryStore, vault: VaultStore?, kind: EntryKind, onClose: () -> Unit, onOpenSettings: () -> Unit, startAction: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { Player(context, store) }
    // le versioni precedenti tenevano i memo nella cassaforte: li sposto nei Memo
    if (vault != null) {
        LaunchedEffect(Unit) {
            val n = runCatching { vault.moveMemosTo(MemoStore.get(context)) }.getOrDefault(0)
            if (n > 0) context.toast("$n memo spostati nella sezione Memo (senza password)")
        }
    }
    val prefs = remember { VoicePrefs(context) }
    DisposableEffect(Unit) { onDispose { player.stop() } }
    LaunchedEffect(player.playingId) { while (player.playingId != null) { player.tick(); delay(200) } }

    val memoTab = kind == EntryKind.MEMO
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<VaultEntry?>(null) }
    var recording by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var changePwd by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<VaultEntry?>(null) }
    var askOnline by remember { mutableStateOf<VaultEntry?>(null) }
    var claudeDay by remember { mutableStateOf<Pair<Long, List<VaultEntry>>?>(null) }
    var partial by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var progress by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var calendarFor by remember { mutableStateOf<VaultEntry?>(null) }

    val tabAccent = if (memoTab) Feature.Memo else Feature.Diary

    // strumento scelto dalla lama del coltellino: parte subito
    LaunchedEffect(Unit) {
        when (startAction) {
            "write" -> editing = VaultEntry(kind = kind)
            "remind" -> editing = VaultEntry(kind = kind, dueAt = (System.currentTimeMillis() / 3_600_000L + 1) * 3_600_000L)
            "record" -> recording = true
            "search" -> searching = true
        }
    }

    /** Trascrive una nota vocale: prima sul telefono, online solo con il permesso dell'utente. */
    fun transcribe(e: VaultEntry, online: Boolean = false) {
        scope.launch {
            var cur = e.copy(transcriptState = TranscriptState.RUNNING)
            store.save(cur)
            val tmp = store.audioToTemp(e, File(context.cacheDir, "vaulttx"))
            try {
                val useDevice = !online && Transcriber.onDeviceAvailable(context)
                if (!useDevice && !online) throw TranscriptionException("Riconoscimento sul telefono non disponibile", onDeviceUnavailable = true)
                val text = Transcriber.transcribe(
                    context, tmp, onDevice = useDevice,
                    onProgress = { f -> progress = progress + (e.id to f) },
                ) { p -> partial = partial + (e.id to p) }
                cur = cur.copy(transcript = text, transcriptState = TranscriptState.DONE)
            } catch (ex: TranscriptionException) {
                cur = cur.copy(transcriptState = TranscriptState.FAILED)
                if (ex.onDeviceUnavailable && Transcriber.onlineAvailable(context)) {
                    when (prefs.allowOnline) {
                        true -> { tmp.delete(); store.save(cur); transcribe(cur, online = true); return@launch }
                        null -> askOnline = cur
                        false -> context.toast(ex.message ?: "Trascrizione non disponibile")
                    }
                } else context.toast(ex.message ?: "Trascrizione non riuscita")
            } catch (ex: Throwable) {
                cur = cur.copy(transcriptState = TranscriptState.FAILED)
                context.toast("Trascrizione non riuscita: ${ex.userMessage()}")
            } finally {
                tmp.delete()
                partial = partial - e.id
                progress = progress - e.id
            }
            store.save(cur)
        }
    }

    val filtered = store.entries.filter { it.kind == kind }.filter { e ->
        query.isBlank() || listOf(e.title, e.text, e.transcript).any { it.contains(query.trim(), ignoreCase = true) }
    }

    FeatureTheme(tabAccent) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // intestazione
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro") }
            Column(Modifier.weight(1f)) {
                Eyebrow(if (vault != null) "// cassaforte aperta" else "// memo")
                Text(if (memoTab) "Memo" else "Diario", style = MaterialTheme.typography.headlineSmall)
            }
            IconButton(onClick = { searching = !searching; if (!searching) query = "" }) { Icon(Icons.Filled.Search, "Cerca") }
            if (vault != null) {
                IconButton(onClick = { player.stop(); vault.lock() }) { Icon(Icons.Filled.Lock, "Chiudi la cassaforte", tint = LocalAccent.current) }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Altro") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (vault != null) DropdownMenuItem(text = { Text("Cambia password") }, onClick = { menu = false; changePwd = true })
                    if (prefs.allowOnline != null) {
                        DropdownMenuItem(
                            text = { Text(if (prefs.allowOnline == true) "Trascrizione: solo sul telefono" else "Trascrizione: chiedi per online") },
                            onClick = { menu = false; prefs.allowOnline = null; context.toast("Ti chiederò di nuovo prima di usare il servizio online") },
                        )
                    }
                }
            }
        }
        if (searching) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Cerca in testi e trascrizioni") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        Box(Modifier.weight(1f)) {
            if (filtered.isEmpty()) {
                Text(
                    if (query.isNotBlank()) "Nessun risultato." else if (memoTab) "Nessun memo. Scrivine uno o registra un vocale."
                    else "Il diario è vuoto. Racconta com'è andata oggi, a voce o per iscritto.",
                    color = Kimera.Faint,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
            } else if (memoTab) {
                val memos = filtered.sortedWith(
                    compareByDescending<VaultEntry> { it.pinned }.thenBy { it.done }
                        .thenBy { it.dueAt ?: Long.MAX_VALUE }.thenByDescending { it.createdAt },
                )
                LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(memos, key = { it.id }) { e ->
                        EntryCard(
                            e, player, partial[e.id], showDate = true, progress = progress[e.id],
                            onEdit = { editing = e }, onDelete = { deleting = e }, onTranscribe = { transcribe(e) },
                            onToggleDone = { scope.launch { store.save(e.copy(done = !e.done)) } },
                            onTogglePin = { scope.launch { store.save(e.copy(pinned = !e.pinned)) } },
                            onCalendar = { calendarFor = e },
                        )
                    }
                }
            } else {
                val rows = buildList {
                    filtered.groupBy { dayKey(it.createdAt) }.toSortedMap(compareByDescending { it }).forEach { (day, list) ->
                        val sorted = list.sortedBy { it.createdAt }
                        add(Row2.Day(day, sorted))
                        var lastHour = -1
                        sorted.forEach { e ->
                            val h = Calendar.getInstance().apply { timeInMillis = e.createdAt }.get(Calendar.HOUR_OF_DAY)
                            add(Row2.Item(e, h != lastHour)); lastHour = h
                        }
                    }
                }
                LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                    items(rows, key = { r -> if (r is Row2.Day) "d${r.day}" else "e${(r as Row2.Item).entry.id}" }) { r ->
                        when (r) {
                            is Row2.Day -> Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(dayLabel(r.day), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Text(
                                    "IA",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Feature.Memo,
                                    modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, Feature.Memo.copy(alpha = 0.5f), RoundedCornerShape(50))
                                        .clickable { claudeDay = r.day to r.entries }.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                            is Row2.Item -> TimelineRow(r.entry, r.showHour) {
                                EntryCard(
                                    r.entry, player, partial[r.entry.id], showDate = false, progress = progress[r.entry.id],
                                    onEdit = { editing = r.entry }, onDelete = { deleting = r.entry }, onTranscribe = { transcribe(r.entry) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // azioni
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Scrivi", Icons.Filled.Edit, modifier = Modifier.weight(1f)) { editing = VaultEntry(kind = kind) }
            PillButton("Registra", Icons.Filled.Mic, color = Feature.Memo, modifier = Modifier.weight(1f)) { player.stop(); recording = true }
        }
    }

    editing?.let { e ->
        TextEntryEditor(
            entry = e,
            isNew = store.entries.none { it.id == e.id },
            onDismiss = { editing = null },
            onSave = { updated -> scope.launch { store.save(updated) }; editing = null },
        )
    }

    if (recording) {
        // dal vivo: sul telefono se possibile, online solo se già autorizzato
        val liveMode: Boolean? = when {
            !Transcriber.supported() -> null
            Transcriber.onDeviceAvailable(context) -> true
            prefs.allowOnline == true && Transcriber.onlineAvailable(context) -> false
            else -> null
        }
        RecorderDialog(
            live = liveMode,
            onDismiss = { recording = false },
            onRecorded = { wav, ms, text ->
                recording = false
                scope.launch {
                    val name = store.importAudio(wav)
                    val e = if (text != null) VaultEntry(kind = kind, audio = name, durationMs = ms, transcript = text, transcriptState = TranscriptState.DONE)
                    else VaultEntry(kind = kind, audio = name, durationMs = ms)
                    store.save(e)
                    // se la trascrizione dal vivo non c'è stata, la fa dal file
                    if (text == null && Transcriber.supported()) transcribe(e)
                }
            },
        )
    }

    deleting?.let { e ->
        ConfirmDialog(
            title = "Eliminare questa voce?",
            message = (if (e.isVoice) "La registrazione e la sua trascrizione verranno cancellate definitivamente." else "Il testo verrà cancellato definitivamente.") +
                (if (e.calendarEvents.isNotEmpty()) " Verrà tolto anche dai calendari." else ""),
            confirm = "Elimina",
            onDismiss = { deleting = null },
            onConfirm = {
                if (player.playingId == e.id) player.stop()
                scope.launch {
                    if (e.calendarEvents.isNotEmpty() &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
                    ) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            e.calendarEvents.forEach { com.kimera.craft.core.calendar.PhoneCalendars.deleteEvent(context, it) }
                        }
                    }
                    store.delete(e)
                }
                deleting = null
            },
        )
    }

    askOnline?.let { e ->
        ConfirmDialog(
            title = "Trascrivere online?",
            message = "Il riconoscimento vocale dell'italiano sul telefono non è disponibile. Posso usare il servizio vocale " +
                "di Google, che invia l'audio online solo per la trascrizione. In alternativa puoi scrivere tu il testo.",
            confirm = "Usa il servizio online",
            dismissLabel = "No, grazie",
            onDismiss = { prefs.allowOnline = false; askOnline = null },
            onConfirm = { prefs.allowOnline = true; askOnline = null; transcribe(e, online = true) },
        )
    }

    calendarFor?.let { e ->
        CalendarDialog(
            entry = e,
            onDismiss = { calendarFor = null },
            onDone = { updated -> calendarFor = null; scope.launch { store.save(updated) } },
        )
    }

    if (changePwd && vault != null) ChangePasswordDialog(vault) { changePwd = false }

    claudeDay?.let { (day, list) ->
        AiPanel(
            subject = "Diario · ${dayLabel(day)}",
            actions = listOf(
                AiAction("Riassumi la giornata", "Riassumi questa giornata del mio diario in pochi paragrafi, con tono caldo."),
                AiAction("Cose da fare", "Estrai dalle note le cose da fare, gli impegni e le scadenze come elenco con '-'."),
                AiAction("Umore", "Descrivi con delicatezza l'umore che emerge da queste note e un piccolo consiglio."),
            ),
            buildRequest = { instruction ->
                val text = list.joinToString("\n\n") { e ->
                    "[${hhmm(e.createdAt)}] " + listOf(e.title, e.text, e.transcript).filter { it.isNotBlank() }.joinToString(" — ")
                }
                AiRequest(AI_SYSTEM, "$instruction\n\nNote del diario di ${dayLabel(day)}:\n$text")
            },
            onDismiss = { claudeDay = null },
            onOpenSettings = onOpenSettings,
        )
    }
    }
}

@Composable
private fun TimelineRow(e: VaultEntry, showHour: Boolean, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Column(Modifier.width(52.dp), horizontalAlignment = Alignment.Start) {
            Text(
                hhmm(e.createdAt),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = Kimera.Mono),
                color = if (showHour) LocalAccent.current else Kimera.Faint,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        // linea del tempo con un punto colorato (ciano testo, magenta vocale)
        Box(
            Modifier.width(14.dp).fillMaxHeightCompat().drawBehind {
                drawLine(Kimera.Line2, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), strokeWidth = 2f)
            },
        ) {
            Box(Modifier.padding(top = 20.dp, start = 3.dp).size(8.dp).clip(CircleShape).background(if (e.isVoice) Feature.Memo else LocalAccent.current))
        }
        Box(Modifier.weight(1f).padding(vertical = 5.dp)) { content() }
    }
}

private fun Modifier.fillMaxHeightCompat() = this.then(Modifier.fillMaxSize())

@Composable
private fun EntryCard(
    e: VaultEntry,
    player: Player,
    partial: String?,
    showDate: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTranscribe: () -> Unit,
    onToggleDone: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onCalendar: (() -> Unit)? = null,
    progress: Float? = null,
) {
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    val accent = if (e.isVoice) Feature.Memo else LocalAccent.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).glass(RoundedCornerShape(18.dp))
            .clickable(enabled = !e.isVoice, onClick = onEdit).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onToggleDone != null) {
                IconButton(onClick = onToggleDone, modifier = Modifier.size(32.dp)) {
                    Icon(if (e.done) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, "Fatto", tint = if (e.done) LocalAccent.current else Kimera.Faint)
                }
                Spacer(Modifier.width(6.dp))
            }
            Icon(if (e.isVoice) Icons.Filled.Mic else Icons.Filled.Subject, null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                e.title.ifBlank { if (e.isVoice) "Nota vocale · ${duration(e.durationMs)}" else e.text.lineSequence().firstOrNull().orEmpty().take(60) },
                style = MaterialTheme.typography.titleSmall,
                color = if (e.done) Kimera.Faint else Kimera.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (showDate) {
                Text(
                    SimpleDateFormat("d MMM HH:mm", IT).format(Date(e.createdAt)),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = Kimera.Mono), color = Kimera.Faint,
                )
            }
            if (onTogglePin != null) {
                IconButton(onClick = onTogglePin, modifier = Modifier.size(32.dp)) {
                    Icon(if (e.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, "Fissa in alto", tint = if (e.pinned) LocalAccent.current else Kimera.Faint, modifier = Modifier.size(18.dp))
                }
            }
        }
        if (onCalendar != null) {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (e.dueAt != null) {
                    val past = e.dueAt < System.currentTimeMillis()
                    Icon(Icons.Filled.Alarm, null, tint = if (past) Kimera.Faint else LocalAccent.current, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        SimpleDateFormat("EEE d MMM · HH:mm", IT).format(Date(e.dueAt)),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = Kimera.Mono),
                        color = if (past) Kimera.Faint else LocalAccent.current,
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    if (e.calendarEvents.isEmpty()) "Al calendario" else "Nel calendario ✓",
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalAccent.current,
                    modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, LocalAccent.current.copy(alpha = 0.5f), RoundedCornerShape(50))
                        .clickable(onClick = onCalendar).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        if (!e.isVoice) {
            val body = if (e.title.isBlank()) e.text.lines().drop(1).joinToString("\n").trim() else e.text
            if (body.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = Kimera.Muted, maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Spacer(Modifier.height(8.dp))
            // mini lettore
            Row(verticalAlignment = Alignment.CenterVertically) {
                val isThis = player.playingId == e.id
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Feature.Memo).clickable { scope.launch { player.toggle(e) } },
                    contentAlignment = Alignment.Center,
                ) { Icon(if (isThis && !player.paused) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Ascolta", tint = Kimera.Bg) }
                Slider(
                    value = if (isThis) player.position else 0f,
                    onValueChange = { if (isThis) player.seek(it) },
                    enabled = isThis,
                    colors = SliderDefaults.colors(thumbColor = Feature.Memo, activeTrackColor = Feature.Memo, inactiveTrackColor = Kimera.Line2),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Text(duration(e.durationMs), style = MaterialTheme.typography.labelMedium.copy(fontFamily = Kimera.Mono), color = Kimera.Muted)
            }
            // trascrizione
            when (e.transcriptState) {
                TranscriptState.RUNNING -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = LocalAccent.current)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        partial?.takeIf { it.isNotBlank() }
                            ?: ("Trascrizione in corso…" + (progress?.let { " ${(it * 100).toInt()}%" } ?: "")),
                        style = MaterialTheme.typography.bodySmall, color = Kimera.Muted,
                    )
                }
                TranscriptState.DONE -> if (e.transcript.isNotBlank()) {
                    SelectionContainer {
                        Text(
                            e.transcript,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Kimera.Muted,
                            maxLines = if (expanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp).clickable { expanded = !expanded },
                        )
                    }
                }
                TranscriptState.FAILED, TranscriptState.NONE -> if (Transcriber.supported()) {
                    TextButton(onClick = onTranscribe) {
                        Text(if (e.transcriptState == TranscriptState.FAILED) "Riprova a trascrivere" else "Trascrivi", color = LocalAccent.current)
                    }
                }
            }
            Row {
                TextButton(onClick = onEdit) { Text("Modifica", color = Kimera.Faint) }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Elimina", tint = Kimera.Faint) }
            }
        }
    }
}

// ---------------- calendario ----------------

/** Apre l'app Calendario con un evento già compilato (nessun permesso necessario: salvi tu dal calendario). */
private fun addToCalendar(context: Context, e: VaultEntry) {
    val start = e.dueAt ?: (System.currentTimeMillis() + 3_600_000L)
    val title = e.title.ifBlank { (e.text.ifBlank { e.transcript }).lineSequence().firstOrNull().orEmpty().take(60) }.ifBlank { "Memo" }
    val intent = android.content.Intent(android.content.Intent.ACTION_INSERT)
        .setData(android.provider.CalendarContract.Events.CONTENT_URI)
        .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
        .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, start + 30 * 60_000L)
        .putExtra(android.provider.CalendarContract.Events.TITLE, title)
        .putExtra(android.provider.CalendarContract.Events.DESCRIPTION, listOf(e.text, e.transcript).filter { it.isNotBlank() }.joinToString("\n\n"))
        .putExtra(android.provider.CalendarContract.Events.HAS_ALARM, 1)
    try {
        context.startActivity(intent)
    } catch (ex: android.content.ActivityNotFoundException) {
        context.toast("Nessuna app Calendario trovata sul telefono")
    }
}

/** Selettore data + ora con i dialoghi di sistema. */
private fun pickDateTime(context: Context, initial: Long, onPicked: (Long) -> Unit) {
    val c = Calendar.getInstance().apply { timeInMillis = initial }
    DatePickerDialog(context, { _, y, m, d ->
        TimePickerDialog(context, { _, h, min ->
            onPicked(Calendar.getInstance().apply { set(y, m, d, h, min, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis)
        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
    }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
}

private fun memoTitle(e: VaultEntry) =
    e.title.ifBlank { (e.text.ifBlank { e.transcript }).lineSequence().firstOrNull().orEmpty().take(60) }.ifBlank { "Memo" }

private fun memoDescription(e: VaultEntry) = listOf(e.text, e.transcript).filter { it.isNotBlank() }.joinToString("\n\n")

private val REMINDERS = listOf<Pair<String, Int?>>("Nessuno" to null, "All'ora" to 0, "10 min" to 10, "30 min" to 30, "1 ora" to 60, "1 giorno" to 1440)

/**
 * Aggiunge (o aggiorna) il memo nei calendari scelti del telefono: Google, Outlook/Exchange, Samsung…
 * Restituisce il memo con gli id degli eventi creati.
 */
@Composable
private fun CalendarDialog(entry: VaultEntry, onDismiss: () -> Unit, onDone: (VaultEntry) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("calendar", Context.MODE_PRIVATE) }
    val perms = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    fun hasPerms() = perms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    var granted by remember { mutableStateOf(hasPerms()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = hasPerms() }
    LaunchedEffect(Unit) { if (!granted) ask.launch(perms) }

    var calendars by remember { mutableStateOf<List<com.kimera.craft.core.calendar.PhoneCalendar>?>(null) }
    LaunchedEffect(granted) {
        if (granted) calendars = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.kimera.craft.core.calendar.PhoneCalendars.list(context) }.getOrDefault(emptyList())
        }
    }
    var selected by remember { mutableStateOf(prefs.getStringSet("selected", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()) }
    var start by remember { mutableStateOf(entry.dueAt ?: (System.currentTimeMillis() / 3_600_000L + 1) * 3_600_000L) }
    var reminder by remember { mutableStateOf<Int?>(prefs.getInt("reminder", 10).takeIf { it >= 0 }) }
    var busy by remember { mutableStateOf(false) }
    val accent = LocalAccent.current
    val update = entry.calendarEvents.isNotEmpty()

    androidx.compose.material3.AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (update) "Aggiorna nei calendari" else "Aggiungi al calendario") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(memoTitle(entry), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Alarm, null, tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(SimpleDateFormat("EEE d MMM yyyy · HH:mm", IT).format(Date(start)), modifier = Modifier.weight(1f))
                    TextButton(onClick = { pickDateTime(context, start) { start = it } }) { Text("Cambia") }
                }
                if (!update) {
                    Text("Avviso", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        REMINDERS.forEach { (label, min) ->
                            val sel = reminder == min
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (sel) Kimera.Bg else Kimera.Muted,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) accent else Color.Transparent)
                                    .border(1.dp, if (sel) accent else Kimera.Line2, RoundedCornerShape(50))
                                    .clickable { reminder = min }.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                when {
                    !granted -> {
                        Text(
                            "Per scrivere nei calendari del telefono serve il permesso del calendario. " +
                                "In alternativa puoi aprire la tua app Calendario.",
                            style = MaterialTheme.typography.bodySmall, color = Kimera.Muted,
                        )
                        TextButton(onClick = { ask.launch(perms) }) { Text("Concedi il permesso") }
                    }
                    calendars == null -> CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), color = accent)
                    update -> Text(
                        "Verranno aggiornati gli eventi già creati per questo memo (${entry.calendarEvents.size}).",
                        style = MaterialTheme.typography.bodySmall, color = Kimera.Muted, modifier = Modifier.padding(top = 6.dp),
                    )
                    calendars!!.isEmpty() -> Text("Nessun calendario modificabile trovato sul telefono.", color = Kimera.Muted)
                    else -> {
                        Text("Calendari", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                        calendars!!.groupBy { it.provider }.forEach { (provider, list) ->
                            Text(provider, style = MaterialTheme.typography.labelMedium, color = accent, modifier = Modifier.padding(top = 8.dp))
                            list.forEach { cal ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { selected = if (cal.id in selected) selected - cal.id else selected + cal.id },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    androidx.compose.material3.Checkbox(checked = cal.id in selected, onCheckedChange = null)
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(cal.color or 0xFF000000.toInt())))
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(cal.name, style = MaterialTheme.typography.bodyMedium)
                                        if (cal.account.isNotBlank() && cal.account != cal.name) {
                                            Text(cal.account, style = MaterialTheme.typography.bodySmall, color = Kimera.Faint)
                                        }
                                    }
                                }
                            }
                        }
                        if (calendars!!.none { it.provider.startsWith("Outlook") }) {
                            Text(
                                "Non vedi Outlook? Nell'app Outlook apri Impostazioni → il tuo account → attiva \"Sincronizza calendari\".",
                                style = MaterialTheme.typography.bodySmall, color = Kimera.Faint, modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && granted && calendars != null && (update || selected.any { id -> calendars!!.any { it.id == id } }),
                onClick = {
                    busy = true
                    scope.launch {
                        val end = start + 30 * 60_000L
                        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching {
                                if (update) {
                                    entry.calendarEvents.filter {
                                        com.kimera.craft.core.calendar.PhoneCalendars.updateEvent(context, it, start, end, memoTitle(entry), memoDescription(entry))
                                    }
                                } else {
                                    selected.filter { id -> calendars!!.any { it.id == id } }.mapNotNull { id ->
                                        com.kimera.craft.core.calendar.PhoneCalendars.addEvent(context, id, start, end, memoTitle(entry), memoDescription(entry), reminder)
                                    }
                                }
                            }
                        }
                        busy = false
                        result.onSuccess { ids ->
                            prefs.edit().putStringSet("selected", selected.map { it.toString() }.toSet()).putInt("reminder", reminder ?: -1).apply()
                            context.toast(if (update) "Calendari aggiornati" else "Aggiunto a ${ids.size} calendari")
                            onDone(entry.copy(dueAt = start, calendarEvents = if (update) ids else entry.calendarEvents + ids))
                        }.onFailure { context.toast("Errore calendario: ${it.userMessage()}") }
                    }
                },
            ) { Text(if (update) "Aggiorna" else "Aggiungi") }
        },
        dismissButton = {
            Row {
                TextButton(enabled = !busy, onClick = { addToCalendar(context, entry.copy(dueAt = start)); onDismiss() }) { Text("Apri app Calendario") }
                TextButton(enabled = !busy, onClick = onDismiss) { Text("Annulla") }
            }
        },
    )
}

// ---------------- editor di testo ----------------

@Composable
private fun TextEntryEditor(entry: VaultEntry, isNew: Boolean, onDismiss: () -> Unit, onSave: (VaultEntry) -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(entry.title) }
    var text by remember { mutableStateOf(if (entry.isVoice) entry.transcript else entry.text) }
    var time by remember { mutableStateOf(entry.createdAt) }
    var due by remember { mutableStateOf(entry.dueAt) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Kimera.Bg).statusBarsPadding().navigationBarsPadding().imePadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Chiudi") }
                Column(Modifier.weight(1f)) {
                    Eyebrow(if (entry.kind == EntryKind.MEMO) "// memo" else "// diario")
                    Text(
                        SimpleDateFormat("EEE d MMM yyyy · HH:mm", IT).format(Date(time)),
                        style = MaterialTheme.typography.titleSmall,
                        color = LocalAccent.current,
                        modifier = Modifier.clickable { pickDateTime(context, time) { time = it } },
                    )
                }
                TextButton(enabled = text.isNotBlank() || title.isNotBlank(), onClick = {
                    onSave(
                        if (entry.isVoice) entry.copy(title = title.trim(), transcript = text.trim(), transcriptState = TranscriptState.DONE, createdAt = time, dueAt = due)
                        else entry.copy(title = title.trim(), text = text.trim(), createdAt = time, dueAt = due),
                    )
                }) { Text(if (isNew) "Salva" else "Aggiorna", color = LocalAccent.current) }
            }
            if (entry.kind == EntryKind.MEMO) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).glass(RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Alarm, null, tint = LocalAccent.current, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        due?.let { SimpleDateFormat("EEE d MMM · HH:mm", IT).format(Date(it)) } ?: "Nessun promemoria",
                        color = if (due != null) Kimera.White else Kimera.Faint,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { pickDateTime(context, due ?: (System.currentTimeMillis() + 3_600_000L)) { due = it } }) {
                        Text(if (due == null) "Imposta" else "Cambia")
                    }
                    if (due != null) IconButton(onClick = { due = null }) { Icon(Icons.Filled.Close, "Togli promemoria", tint = Kimera.Faint) }
                }
            }
            BasicTextField(
                value = title, onValueChange = { title = it }, singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall.copy(color = Kimera.White),
                cursorBrush = SolidColor(LocalAccent.current),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
                decorationBox = { inner ->
                    if (title.isEmpty()) Text("Titolo (facoltativo)", style = MaterialTheme.typography.headlineSmall, color = Kimera.Faint)
                    inner()
                },
            )
            BasicTextField(
                value = text, onValueChange = { text = it },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Kimera.White, lineHeight = 26.sp),
                cursorBrush = SolidColor(LocalAccent.current),
                modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(8.dp),
                decorationBox = { inner ->
                    if (text.isEmpty()) {
                        Text(
                            if (entry.isVoice) "Trascrizione" else if (entry.kind == EntryKind.MEMO) "Cosa devi ricordare?" else "Com'è andata?",
                            style = MaterialTheme.typography.bodyLarge, color = Kimera.Faint,
                        )
                    }
                    inner()
                },
            )
        }
    }
}

// ---------------- registratore ----------------

/**
 * Registratore. Con [live] (true = riconoscimento sul telefono, false = servizio online, null = non disponibile)
 * trascrive mentre registri e restituisce il testo insieme all'audio.
 */
@Composable
private fun RecorderDialog(live: Boolean?, onDismiss: () -> Unit, onRecorded: (File, Long, String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (!ok) { context.toast("Serve il permesso del microfono per registrare"); onDismiss() }
    }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.RECORD_AUDIO) }

    val file = remember { File(context.cacheDir, "rec-${System.currentTimeMillis()}.wav") }
    val recorder = remember { VoiceRecorder(file) }
    var started by remember { mutableStateOf(false) }
    var finishing by remember { mutableStateOf(false) }
    var liveOn by remember { mutableStateOf(live != null) }
    var liveText by remember { mutableStateOf("") }
    val transcriber = remember {
        if (live != null && Transcriber.supported()) LiveTranscriber(context, onDevice = live) { liveText = it } else null
    }
    LaunchedEffect(granted) {
        if (granted && !started) {
            try {
                if (liveOn && transcriber != null) {
                    transcriber.start()
                    recorder.onPcm = { transcriber.feed(it) }
                }
                recorder.start(); started = true
            } catch (e: Throwable) { context.toast(e.userMessage()); onDismiss() }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (recorder.isRunning) { recorder.stop(); file.delete() }
            if (!finishing) transcriber?.cancel()
        }
    }
    val levels = remember { mutableStateOf(List(40) { 0f }) }
    LaunchedEffect(started) { while (started) { levels.value = levels.value.drop(1) + recorder.level; delay(80) } }

    fun cancel() {
        if (recorder.isRunning) recorder.stop()
        transcriber?.cancel()
        file.delete(); onDismiss()
    }

    fun stopAndSave() {
        val ms = recorder.stop()
        started = false
        if (ms < 500) { transcriber?.cancel(); file.delete(); context.toast("Registrazione troppo breve"); onDismiss(); return }
        if (!liveOn || transcriber == null) { onRecorded(file, ms, null); return }
        finishing = true
        transcriber.finishInput()
        scope.launch {
            // completa le ultime frasi (al massimo un minuto, poi salva quello che ha)
            val text = runCatching { kotlinx.coroutines.withTimeout(60_000) { transcriber.await() } }.getOrNull()
            transcriber.cancel()
            onRecorded(file, ms, text?.takeIf { it.isNotBlank() })
        }
    }
    val barAccent = LocalAccent.current
    val textScroll = rememberScrollState()
    LaunchedEffect(liveText) { textScroll.animateScrollTo(textScroll.maxValue) }

    Dialog(onDismissRequest = { if (!finishing) cancel() }, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Column(
            Modifier.fillMaxSize().background(Kimera.Bg).statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = !finishing, onClick = ::cancel) { Icon(Icons.Filled.Close, "Annulla") }
                Spacer(Modifier.weight(1f))
                if (transcriber != null) {
                    Text(
                        if (liveOn) "Trascrizione dal vivo: attiva" else "Trascrizione dal vivo: spenta",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (liveOn) barAccent else Kimera.Faint,
                        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, (if (liveOn) barAccent else Kimera.Line2), RoundedCornerShape(50))
                            .clickable(enabled = liveOn && !finishing) {
                                // si può spegnere (poi si trascrive dal file); riaccenderla a metà perderebbe l'inizio
                                liveOn = false
                                recorder.onPcm = null
                                transcriber.cancel()
                                liveText = ""
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Eyebrow(if (finishing) "// completo la trascrizione" else if (started) "// registrazione" else "// microfono", color = Feature.Memo)
            Spacer(Modifier.height(12.dp))
            Text(duration(recorder.elapsedMs), style = MaterialTheme.typography.displayMedium.copy(fontFamily = Kimera.Mono))
            Spacer(Modifier.height(20.dp))
            Canvas(Modifier.fillMaxWidth().height(70.dp)) {
                val n = levels.value.size
                val w = size.width / n
                levels.value.forEachIndexed { i, l ->
                    val h = (l * 3f).coerceIn(0.04f, 1f) * size.height
                    drawRoundRect(
                        if (i % 2 == 0) Feature.Memo else barAccent,
                        Offset(i * w + w * 0.2f, (size.height - h) / 2), Size(w * 0.6f, h), CornerRadius(w),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            // testo trascritto mentre parli
            Box(
                Modifier.fillMaxWidth().weight(1f).glass(RoundedCornerShape(18.dp), neon = liveOn && liveText.isNotEmpty(), accent = barAccent).padding(14.dp),
            ) {
                Text(
                    when {
                        !liveOn && transcriber == null -> "La trascrizione partirà dopo il salvataggio."
                        !liveOn -> "Trascrizione dal vivo spenta: il testo verrà ricavato dal file dopo il salvataggio."
                        liveText.isEmpty() -> "Parla pure: il testo comparirà qui."
                        else -> liveText
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (liveOn && liveText.isNotEmpty()) Kimera.White else Kimera.Faint,
                    modifier = Modifier.verticalScroll(textScroll),
                )
            }
            Spacer(Modifier.height(20.dp))
            Box(
                Modifier.size(84.dp).clip(CircleShape).background(if (finishing) Kimera.Panel2 else Feature.Memo)
                    .clickable(enabled = started && !finishing, onClick = ::stopAndSave),
                contentAlignment = Alignment.Center,
            ) {
                if (finishing) CircularProgressIndicator(color = Feature.Memo)
                else Icon(Icons.Filled.Stop, "Ferma e salva", tint = Kimera.Bg, modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (finishing) "Salvo vocale e trascrizione…" else "Tocca per fermare e salvare",
                color = Kimera.Faint, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

// ---------------- password ----------------

@Composable
private fun ChangePasswordDialog(vault: VaultStore, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var old by remember { mutableStateOf("") }
    var new1 by remember { mutableStateOf("") }
    var new2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { if (!busy) onDone() },
        title = { Text("Cambia password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PasswordField(old, "Password attuale") { old = it }
                PasswordField(new1, "Nuova password") { new1 = it }
                PasswordField(new2, "Ripeti la nuova password") { new2 = it }
                if (busy) Text("Ricifro tutti i contenuti…", color = Kimera.Muted, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && old.isNotEmpty() && new1.length >= 4 && new1 == new2, onClick = {
                busy = true
                scope.launch {
                    val ok = runCatching { vault.changePassword(old, new1) }.getOrDefault(false)
                    busy = false
                    if (ok) { context.toast("Password cambiata"); onDone() } else context.toast("Password attuale errata")
                }
            }) { Text("Cambia") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDone) { Text("Annulla") } },
    )
}
