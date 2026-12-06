package com.kimera.craft.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kimera.craft.core.ai.Ai
import com.kimera.craft.core.ai.AiKind
import com.kimera.craft.core.ai.AiProvider
import com.kimera.craft.core.ai.AiSettings
import com.kimera.craft.core.ai.AiRequest
import com.kimera.craft.ui.theme.Eyebrow
import com.kimera.craft.ui.theme.Feature
import com.kimera.craft.ui.theme.FeatureTheme
import com.kimera.craft.ui.theme.LocalAccent
import com.kimera.craft.ui.theme.Kimera
import com.kimera.craft.ui.theme.glass
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Un'azione proposta all'IA.
 * Se [transform] è vero, la risposta è un nuovo contenuto che si può applicare al documento.
 */
data class AiAction(val label: String, val instruction: String, val transform: Boolean = false)

const val AI_SYSTEM = "Sei l'assistente integrato in CyberNautiKit, un'app Android per PDF, documenti e codice. " +
    "Rispondi in italiano, in modo chiaro e conciso, con testo semplice: niente Markdown elaborato " +
    "(al massimo elenchi con '-'), a meno che l'istruzione non chieda un formato preciso."

/** Toglie l'eventuale blocco ``` attorno a una risposta che deve essere solo codice o testo. */
fun stripFences(s: String): String {
    val t = s.trim()
    if (!t.startsWith("```")) return t
    return t.substringAfter('\n').substringBeforeLast("```").trimEnd()
}

/**
 * Pannello dell'IA scelta nelle impostazioni (del telefono, Claude o un'altra).
 * Se l'IA non è pronta spiega perché; "Invia a un'app IA" funziona sempre.
 */
@Composable
fun AiPanel(
    subject: String,
    actions: List<AiAction>,
    buildRequest: suspend (instruction: String) -> AiRequest,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    applyLabel: String = "Applica",
    onApply: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = remember { AiSettings(context) }
    val provider = remember { settings.provider }
    val blocker = remember { if (!settings.enabled) "spenta" else Ai.blocker(context, settings, provider) }
    var question by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf<Job?>(null) }
    var lastAction by remember { mutableStateOf<AiAction?>(null) }
    var sharing by remember { mutableStateOf(false) }

    fun run(action: AiAction) {
        running?.cancel()
        lastAction = action
        output = ""
        error = null
        running = scope.launch {
            try {
                Ai.stream(context, settings, provider, buildRequest(action.instruction)) { text -> output = text }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                error = e.userMessage()
            } finally {
                running = null
            }
        }
    }

    /** Passa istruzione e contenuto a un'app IA installata (ChatGPT, Gemini, Claude…). */
    fun sendToApp() {
        val instruction = question.trim().ifEmpty { lastAction?.instruction ?: actions.firstOrNull()?.instruction ?: "" }
        sharing = true
        scope.launch {
            try {
                val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Ai.flatten(buildRequest(instruction), 60_000) }
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, "Invia a un'app IA").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Throwable) {
                error = e.userMessage()
            } finally {
                sharing = false
            }
        }
    }

    Dialog(onDismissRequest = { running?.cancel(); onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
      FeatureTheme(Feature.Ai) {
        val accent = LocalAccent.current
        Column(
            Modifier
                .fillMaxSize()
                .background(Kimera.Bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (provider.offline) Icons.Filled.PhoneAndroid else Icons.Filled.AutoAwesome, null, tint = accent)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).clickable { onDismiss(); onOpenSettings() }) {
                    Eyebrow("// ia · " + provider.label + if (provider.offline) " · offline" else "")
                    Text(subject, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(enabled = !sharing, onClick = { sendToApp() }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, "Invia a un'app IA", tint = Kimera.Muted)
                }
                IconButton(onClick = { running?.cancel(); onDismiss() }) { Icon(Icons.Filled.Close, "Chiudi") }
            }
            Spacer(Modifier.height(14.dp))

            when (blocker) {
                "spenta", "non configurata" -> Notice(
                    if (blocker == "spenta") "L'IA è spenta" else "${provider.label} non è configurata",
                    "L'IA è facoltativa: CyberNautiKit funziona sempre, anche offline. Puoi usare l'IA del telefono " +
                        "(offline, sui telefoni che la supportano), Claude o qualsiasi altra IA. " +
                        "Oppure passa il contenuto a un'app IA già installata.",
                    "Scegli un'IA",
                    { onDismiss(); onOpenSettings() },
                    "Invia a un'app IA",
                ) { sendToApp() }
                "offline", "nessuna rete" -> Notice(
                    "Sei offline",
                    "${provider.label} serve una connessione. Senza rete puoi usare l'IA del telefono (se il tuo telefono la supporta): " +
                        "sceglila nelle impostazioni.",
                    "Impostazioni IA",
                    { onDismiss(); onOpenSettings() },
                ) {}
                else -> {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        actions.forEach { a ->
                            val selected = lastAction == a
                            Text(
                                a.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Kimera.Bg else Kimera.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) accent else Kimera.Panel)
                                    .border(1.dp, if (selected) accent else Kimera.Line2, RoundedCornerShape(50))
                                    .clickable(enabled = running == null) { run(a) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                            if (question.isEmpty()) Text("Chiedi qualcosa su questo contenuto…", color = Kimera.Faint)
                            BasicTextField(
                                value = question,
                                onValueChange = { question = it },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Kimera.White),
                                cursorBrush = SolidColor(accent),
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        IconButton(enabled = question.isNotBlank() && running == null, onClick = {
                            run(AiAction("Domanda", question.trim()))
                        }) { Icon(Icons.AutoMirrored.Filled.Send, "Invia", tint = accent) }
                    }
                    Text(
                        when (provider.kind) {
                            AiKind.DEVICE -> "Tutto resta sul telefono: l'IA del telefono lavora offline."
                            AiKind.LOCAL -> "Il contenuto va solo al tuo PC, nella rete di casa."
                            else -> "Il contenuto viene inviato a ${provider.label} solo quando scegli un'azione."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Kimera.Faint,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                    )
                    Spacer(Modifier.height(12.dp))

                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .glass(RoundedCornerShape(18.dp), neon = running != null)
                            .padding(16.dp),
                    ) {
                        when {
                            error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
                            output.isEmpty() && running != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = accent)
                                Spacer(Modifier.width(12.dp))
                                Text("${provider.label} sta leggendo…", color = Kimera.Muted)
                            }
                            output.isEmpty() -> Text(
                                "Scegli un'azione qui sopra o fai una domanda.\n\nCon ↗ in alto passi il contenuto a un'app IA installata.",
                                color = Kimera.Faint,
                            )
                            else -> SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                                Text(output, style = MaterialTheme.typography.bodyLarge, color = Kimera.White)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (running != null) {
                            TextButton(onClick = { running?.cancel(); running = null }) {
                                Icon(Icons.Filled.Stop, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Ferma")
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (output.isNotEmpty() && running == null) {
                            IconButton(onClick = { copy(context, output) }) { Icon(Icons.Filled.ContentCopy, "Copia") }
                            IconButton(onClick = { shareText(context, output) }) { Icon(Icons.Filled.Share, "Condividi") }
                            if (onApply != null && lastAction?.transform == true) {
                                TextButton(onClick = { onApply(stripFences(output)); onDismiss() }) { Text(applyLabel, color = accent) }
                            }
                        }
                    }
                }
            }
        }
      }
    }
}

@Composable
private fun Notice(
    title: String,
    text: String,
    button: String?,
    onClick: () -> Unit,
    button2: String? = null,
    onClick2: () -> Unit,
) {
    val accent = LocalAccent.current
    Column(Modifier.fillMaxWidth().glass(neon = true).padding(20.dp)) {
        Icon(if (title.contains("offline")) Icons.Filled.CloudOff else Icons.Filled.AutoAwesome, null, tint = accent)
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Kimera.Muted)
        Row {
            if (button != null) {
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onClick) { Text(button, color = accent) }
            }
            if (button2 != null) TextButton(onClick = onClick2) { Text(button2, color = accent) }
        }
    }
}

private fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("IA", text))
    context.toast("Copiato")
}

private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "Condividi").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
