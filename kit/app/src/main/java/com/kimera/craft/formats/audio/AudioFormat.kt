package com.kimera.craft.formats.audio

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimera.craft.core.DocumentFormat
import com.kimera.craft.core.EditorHost
import com.kimera.craft.core.vault.EntryKind
import com.kimera.craft.core.vault.MemoStore
import com.kimera.craft.core.vault.TranscriptState
import com.kimera.craft.core.vault.VaultEntry
import com.kimera.craft.core.voice.AudioDecoder
import com.kimera.craft.core.voice.Transcriber
import com.kimera.craft.core.voice.TranscriptionException
import com.kimera.craft.ui.ConfirmDialog
import com.kimera.craft.ui.theme.Eyebrow
import com.kimera.craft.ui.theme.Feature
import com.kimera.craft.ui.theme.Kimera
import com.kimera.craft.ui.theme.glass
import com.kimera.craft.ui.toast
import com.kimera.craft.ui.userMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** File audio: ascolto e trascrizione completa (mp3, m4a, ogg/opus, wav, aac, flac, amr…). */
object AudioFormat : DocumentFormat {
    override val id = "audio"
    override val label = "Audio"
    override val icon: ImageVector get() = Icons.Filled.AudioFile
    override val accent get() = Feature.Audio
    override val mimeTypes = listOf("audio/*", "application/ogg")
    override val extensions = listOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac", "amr", "3gp", "weba", "wma")

    @Composable
    override fun Editor(uri: Uri, name: String, host: EditorHost, action: String?) = AudioScreen(uri, name, host, action)
}

private fun mmss(ms: Long) = "%d:%02d".format(ms / 60000, (ms / 1000) % 60)

private fun allowOnline(context: Context): Boolean? {
    val p = context.getSharedPreferences("voice", Context.MODE_PRIVATE)
    return if (p.contains("online")) p.getBoolean("online", false) else null
}

private fun setAllowOnline(context: Context, v: Boolean) =
    context.getSharedPreferences("voice", Context.MODE_PRIVATE).edit().putBoolean("online", v).apply()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioScreen(uri: Uri, name: String, host: EditorHost, action: String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableStateOf(0L) }
    var transcript by remember { mutableStateOf("") }
    var transcribing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var askOnline by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val accent = Feature.Audio

    LaunchedEffect(uri) {
        durationMs = withContext(Dispatchers.IO) { AudioDecoder.durationMs(context, uri) }
        player = runCatching {
            MediaPlayer().apply {
                setDataSource(context, uri)
                setOnCompletionListener { playing = false; position = 0f }
                prepare()
            }
        }.onFailure { context.toast("Questo audio non si può riprodurre: ${it.userMessage()}") }.getOrNull()
        if (durationMs == 0L) durationMs = player?.duration?.toLong() ?: 0L
    }
    DisposableEffect(Unit) { onDispose { player?.release() } }
    LaunchedEffect(playing) {
        while (playing) {
            player?.let { if (it.duration > 0) position = it.currentPosition.toFloat() / it.duration }
            delay(200)
        }
    }

    fun saveToMemo(text: String) {
        scope.launch {
            MemoStore.get(context).save(
                VaultEntry(kind = EntryKind.MEMO, title = name.substringBeforeLast('.'), text = text, transcriptState = TranscriptState.NONE),
            )
            saved = true
            context.toast("Salvato nei Memo")
        }
    }

    fun transcribe(online: Boolean = false) {
        val device = !online && Transcriber.onDeviceAvailable(context)
        if (!device && !online) {
            when (allowOnline(context)) {
                true -> return transcribe(online = true)
                null -> { askOnline = true; return }
                false -> { context.toast("Riconoscimento vocale sul telefono non disponibile"); return }
            }
        }
        transcribing = true
        transcript = ""
        progress = 0f
        scope.launch {
            try {
                transcript = Transcriber.transcribeAudio(context, uri, onDevice = device, onProgress = { progress = it }) { transcript = it }
                if (action == "memo" && transcript.isNotBlank()) saveToMemo(transcript)
            } catch (e: TranscriptionException) {
                if (e.onDeviceUnavailable && allowOnline(context) == null && Transcriber.onlineAvailable(context)) askOnline = true
                else context.toast(e.message ?: "Trascrizione non riuscita")
            } catch (e: Throwable) {
                context.toast("Trascrizione non riuscita: ${e.userMessage()}")
            } finally {
                transcribing = false
            }
        }
    }

    LaunchedEffect(Unit) { if (action == "transcribe" || action == "memo") transcribe() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = host::close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro") } },
                title = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // lettore
            Column(Modifier.fillMaxWidth().glass(neon = true, accent = accent).padding(18.dp)) {
                Eyebrow("// audio", color = accent)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(accent).clickable(enabled = player != null) {
                            val p = player ?: return@clickable
                            if (p.isPlaying) { p.pause(); playing = false } else { p.start(); playing = true }
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Ascolta", tint = Kimera.Bg, modifier = Modifier.size(30.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Slider(value = position, onValueChange = { f ->
                            position = f
                            player?.let { it.seekTo((it.duration * f).toInt()) }
                        })
                        Row {
                            Text(mmss((durationMs * position).toLong()), style = MaterialTheme.typography.labelMedium.copy(fontFamily = Kimera.Mono), color = Kimera.Muted)
                            Spacer(Modifier.weight(1f))
                            Text(mmss(durationMs), style = MaterialTheme.typography.labelMedium.copy(fontFamily = Kimera.Mono), color = Kimera.Muted)
                        }
                    }
                }
            }

            // trascrizione
            Row(verticalAlignment = Alignment.CenterVertically) {
                Eyebrow("Trascrizione", color = accent, modifier = Modifier.weight(1f))
                if (transcript.isNotBlank() && !transcribing) {
                    IconButton(onClick = {
                        context.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(android.content.ClipData.newPlainText("Trascrizione", transcript))
                        context.toast("Copiata")
                    }) { Icon(Icons.Filled.ContentCopy, "Copia") }
                    IconButton(onClick = {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, transcript)
                        context.startActivity(android.content.Intent.createChooser(send, "Condividi"))
                    }) { Icon(Icons.Filled.Share, "Condividi") }
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f).glass(RoundedCornerShape(18.dp)).padding(16.dp)) {
                when {
                    transcript.isNotBlank() -> SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                        Text(transcript, style = MaterialTheme.typography.bodyLarge, color = Kimera.White)
                    }
                    transcribing -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = accent)
                        Spacer(Modifier.width(12.dp))
                        Text("Trascrivo… ${(progress * 100).toInt()}%", color = Kimera.Muted)
                    }
                    !Transcriber.supported() -> Text("La trascrizione automatica richiede Android 13 o più recente.", color = Kimera.Faint)
                    else -> Text("Tocca \"Trascrivi\": viene trascritto tutto l'audio, anche lungo.", color = Kimera.Faint)
                }
            }
            if (transcribing) {
                Text("Trascrizione in corso: ${(progress * 100).toInt()}% dell'audio", style = MaterialTheme.typography.bodySmall, color = Kimera.Faint)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (transcript.isBlank()) "Trascrivi" else "Trascrivi di nuovo",
                    style = MaterialTheme.typography.titleSmall,
                    color = Kimera.Bg,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (transcribing || !Transcriber.supported()) Kimera.Panel2 else accent)
                        .clickable(enabled = !transcribing && Transcriber.supported()) { transcribe() }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                )
                if (transcript.isNotBlank() && !transcribing) {
                    Text(
                        if (saved) "Salvato nei Memo ✓" else "Salva nei Memo",
                        style = MaterialTheme.typography.titleSmall,
                        color = Feature.Memo,
                        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.5.dp, Feature.Memo, RoundedCornerShape(50))
                            .clickable(enabled = !saved) { saveToMemo(transcript) }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }

    if (askOnline) {
        ConfirmDialog(
            title = "Trascrivere online?",
            message = "Il riconoscimento vocale dell'italiano sul telefono non è disponibile. Posso usare il servizio vocale " +
                "di Google, che invia l'audio online solo per la trascrizione.",
            confirm = "Usa il servizio online",
            dismissLabel = "No, grazie",
            onDismiss = { setAllowOnline(context, false); askOnline = false },
            onConfirm = { setAllowOnline(context, true); askOnline = false; transcribe(online = true) },
        )
    }
}
