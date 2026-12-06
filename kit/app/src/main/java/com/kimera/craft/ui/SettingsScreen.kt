package com.kimera.craft.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.mlkit.genai.common.FeatureStatus
import com.kimera.craft.BuildConfig
import com.kimera.craft.core.ai.Ai
import com.kimera.craft.core.ai.AiProvider
import com.kimera.craft.core.ai.AiSettings
import com.kimera.craft.core.ai.DeviceAi
import com.kimera.craft.ui.theme.Eyebrow
import com.kimera.craft.ui.theme.Feature
import com.kimera.craft.ui.theme.Kimera
import com.kimera.craft.ui.theme.glass
import com.kimera.craft.ui.theme.neonBackdrop
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ai = remember { AiSettings(context) }
    var selected by remember { mutableStateOf(ai.provider) }
    var enabled by remember { mutableStateOf(ai.enabled) }
    // un messaggio di verifica per IA: (ok, testo)
    var status by remember { mutableStateOf<Map<AiProvider, Pair<Boolean, String>>>(emptyMap()) }
    var checking by remember { mutableStateOf<AiProvider?>(null) }

    BackHandler(onBack = onClose)

    fun use(p: AiProvider) {
        ai.provider = p
        selected = p
    }

    fun test(p: AiProvider) {
        checking = p
        scope.launch {
            val r = try {
                if (p != AiProvider.DEVICE && p != AiProvider.LOCAL && !Ai.isOnline(context)) false to "Sei offline: collegati a internet per verificare."
                else true to Ai.check(ai, p)
            } catch (e: Throwable) {
                false to e.userMessage()
            }
            status = status + (p to r)
            checking = null
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .neonBackdrop()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro", tint = Kimera.White) }
            Text("Impostazioni", style = MaterialTheme.typography.headlineSmall)
        }

        Eyebrow("Intelligenza artificiale")
        Column(Modifier.fillMaxWidth().glass().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, null, tint = Feature.Ai)
                Spacer(Modifier.width(10.dp))
                Text("Usa l'IA", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = enabled,
                    onCheckedChange = { enabled = it; ai.enabled = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = Kimera.Orange, checkedThumbColor = Kimera.Bg),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Facoltativa: CyberNautiKit funziona sempre senza. Quando la richiami tu, l'IA riassume e traduce, " +
                    "rende modificabili le scansioni, corregge testi e aiuta col codice. Scegli quale usare qui sotto: " +
                    "la prima lavora offline, dentro il telefono.",
                style = MaterialTheme.typography.bodyMedium,
                color = Kimera.Muted,
            )
        }

        // 1 · IA del telefono, offline
        DeviceCard(selected == AiProvider.DEVICE, onUse = { use(AiProvider.DEVICE) })

        // 2 · Claude, consigliata tra le online
        ClaudeCard(ai, selected == AiProvider.CLAUDE, status[AiProvider.CLAUDE], checking == AiProvider.CLAUDE, onUse = { use(AiProvider.CLAUDE) }, onTest = { test(AiProvider.CLAUDE) })

        // 3 · qualsiasi altra IA online
        OnlineCard(ai, selected, status, checking, onUse = ::use, onTest = ::test)

        // 4 · IA sul tuo PC
        LocalCard(ai, selected == AiProvider.LOCAL, status[AiProvider.LOCAL], checking == AiProvider.LOCAL, onUse = { use(AiProvider.LOCAL) }, onTest = { test(AiProvider.LOCAL) })

        // 5 · app IA installate
        Row(Modifier.fillMaxWidth().glass().padding(18.dp)) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = Feature.Ai, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Invia a un'app IA", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Sempre disponibile, senza configurare niente: in ogni pannello IA il tasto ↗ passa il contenuto " +
                        "a ChatGPT, Gemini, Claude o un'altra app IA installata sul telefono.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Kimera.Muted,
                )
            }
        }

        Eyebrow("Privacy")
        Row(Modifier.fillMaxWidth().glass().padding(18.dp)) {
            Icon(Icons.Filled.Lock, null, tint = Kimera.Orange, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                "I tuoi file restano sul telefono. Niente account, niente statistiche, niente backup su Google. " +
                    "Le chiavi delle IA sono cifrate nel telefono. Con l'IA del telefono nulla esce dal telefono; " +
                    "con le IA online un contenuto viene inviato solo quando scegli un'azione.",
                style = MaterialTheme.typography.bodyMedium,
                color = Kimera.Muted,
            )
        }

        Text(
            "CyberNautiKit ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = Kimera.Mono),
            color = Kimera.Faint,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )
    }
}

/** Scheda di un'IA: titolo, etichette, e "Usa questa" / "In uso". */
@Composable
private fun AiCard(
    icon: ImageVector,
    title: String,
    badges: List<Pair<String, Color>>,
    selected: Boolean,
    canUse: Boolean,
    onUse: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth().glass(neon = selected, accent = Feature.Ai).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Feature.Ai)
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (selected) StatusPill("In uso" to Kimera.Lime)
            else TextButton(enabled = canUse, onClick = onUse) { Text("Usa questa", color = if (canUse) Kimera.Orange else Kimera.Faint) }
        }
        if (badges.isNotEmpty()) {
            Row(Modifier.padding(top = 2.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                badges.forEach { StatusPill(it) }
            }
        }
        content()
    }
}

@Composable
private fun DeviceCard(selected: Boolean, onUse: () -> Unit) {
    val scope = rememberCoroutineScope()
    var st by remember { mutableStateOf<Int?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { st = DeviceAi.status() }
    val available = st == FeatureStatus.AVAILABLE
    AiCard(
        Icons.Filled.PhoneAndroid, "IA del telefono",
        listOf("OFFLINE" to Kimera.Lime, "PRIMA SCELTA" to Feature.Ai) + when (st) {
            null -> listOf("verifico…" to Kimera.Faint)
            FeatureStatus.AVAILABLE -> listOf("pronta" to Kimera.Lime)
            FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> listOf("da scaricare" to Kimera.Orange)
            else -> listOf("non supportata" to Kimera.Faint)
        },
        selected, canUse = st != FeatureStatus.UNAVAILABLE && st != null, onUse = onUse,
    ) {
        Text(
            "Gemini Nano gira dentro il telefono: funziona senza internet, senza chiavi e senza costi, " +
                "e i tuoi contenuti non escono mai dal telefono. È più piccola delle IA online: ottima per riassunti, " +
                "correzioni e domande veloci. C'è solo sui telefoni che la supportano (per esempio Pixel 9 e successivi, " +
                "Galaxy S25 e altri modelli recenti).",
            style = MaterialTheme.typography.bodyMedium,
            color = Kimera.Muted,
        )
        st?.let {
            Spacer(Modifier.height(8.dp))
            Text(DeviceAi.statusText(it), style = MaterialTheme.typography.bodySmall, color = if (available) Kimera.Lime else Kimera.Faint)
        }
        if (st == FeatureStatus.DOWNLOADABLE || st == FeatureStatus.DOWNLOADING) {
            Spacer(Modifier.height(8.dp))
            val p = progress
            if (p != null) {
                if (p >= 0f) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = Feature.Ai)
                else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Feature.Ai)
            } else {
                TextButton(onClick = {
                    err = null
                    progress = -1f
                    scope.launch {
                        try {
                            DeviceAi.download { progress = it }
                            st = DeviceAi.status()
                            if (st == FeatureStatus.AVAILABLE && !selected) onUse()
                        } catch (e: Throwable) {
                            err = e.userMessage()
                        } finally {
                            progress = null
                        }
                    }
                }) { Text("Scarica il modello (una volta, serve il Wi-Fi)", color = Kimera.Orange) }
            }
        }
        if (selected && st == FeatureStatus.UNAVAILABLE) {
            Spacer(Modifier.height(6.dp))
            Text(
                "È ancora la scelta attiva, ma qui non funziona: scegli Claude o un'altra IA qui sotto, oppure usa \"Invia a un'app IA\".",
                style = MaterialTheme.typography.bodySmall,
                color = Kimera.Orange,
            )
        }
        err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun ClaudeCard(
    ai: AiSettings,
    selected: Boolean,
    status: Pair<Boolean, String>?,
    checking: Boolean,
    onUse: () -> Unit,
    onTest: () -> Unit,
) {
    val context = LocalContext.current
    val p = AiProvider.CLAUDE
    var hasKey by remember { mutableStateOf(ai.hasKey(p)) }
    var keyInput by remember { mutableStateOf("") }
    val claudeAppInstalled = remember {
        runCatching { context.packageManager.getPackageInfo("com.anthropic.claude", 0); true }.getOrDefault(false)
    }
    fun saved(key: String) {
        ai.saveKey(p, key)
        hasKey = true
        onUse()
        onTest()
    }
    AiCard(
        Icons.Filled.AutoAwesome, "Claude",
        listOf("CONSIGLIATA" to Kimera.Orange, "ONLINE" to Kimera.Muted) + if (hasKey) listOf("collegata" to Kimera.Lime) else emptyList(),
        selected, canUse = hasKey, onUse = onUse,
    ) {
        Text(
            "La più brava con documenti lunghi, PDF e codice: legge i PDF interi, immagini comprese. " +
                "Serve internet e una chiave API (a consumo sul tuo account Anthropic).",
            style = MaterialTheme.typography.bodyMedium,
            color = Kimera.Muted,
        )
        if (!hasKey) {
            Spacer(Modifier.height(12.dp))
            if (claudeAppInstalled) {
                Row(
                    Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp), neon = true, accent = Feature.Ai).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.CheckCircle, null, tint = Feature.Ai, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "App Claude trovata. L'abbonamento dell'app non si può collegare ad altre app: " +
                            "serve una chiave API, la crei in 2 minuti seguendo i passi qui sotto.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Kimera.Muted,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            Step(1, "Apri la pagina delle chiavi", "Accedi con il tuo account Anthropic (lo stesso di Claude va bene).") {
                TextButton(onClick = { openUrl(context, p.keyUrl!!) }) { Text("Apri", color = Kimera.Orange) }
            }
            Step(2, "Crea una chiave e copiala", "Tocca \"Create Key\", dai un nome (es. CyberNautiKit) e copia la chiave sk-ant-…") {}
            Step(3, "Torna qui e incolla", "La chiave viene verificata e salvata cifrata sul telefono.") {
                TextButton(enabled = !checking, onClick = {
                    val key = Regex("sk-ant-[A-Za-z0-9_\\-]{20,}").find(clipboard(context))?.value
                    if (key == null) context.toast("Negli appunti non c'è una chiave sk-ant-…: copiala dalla pagina delle chiavi")
                    else saved(key)
                }) { Text("Incolla e collega", color = Kimera.Orange) }
            }
            Spacer(Modifier.height(6.dp))
            Text("Oppure scrivi la chiave a mano:", style = MaterialTheme.typography.bodySmall, color = Kimera.Faint)
            Spacer(Modifier.height(6.dp))
            KeyField(keyInput, "Chiave API (sk-ant-…)") { keyInput = it }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(enabled = keyInput.length > 20 && !checking, onClick = { saved(keyInput); keyInput = "" }) {
                    Text("Salva e collega", color = Kimera.Orange)
                }
            }
        } else {
            Row {
                TextButton(enabled = !checking, onClick = onTest) { Text("Prova collegamento") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { ai.clearKey(p); hasKey = false }) { Text("Rimuovi chiave", color = MaterialTheme.colorScheme.error) }
            }
        }
        CheckLine(checking, status)
    }
}

@Composable
private fun OnlineCard(
    ai: AiSettings,
    selected: AiProvider,
    status: Map<AiProvider, Pair<Boolean, String>>,
    checking: AiProvider?,
    onUse: (AiProvider) -> Unit,
    onTest: (AiProvider) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var p by remember { mutableStateOf(if (selected in AiProvider.ONLINE) selected else AiProvider.OPENAI) }
    var keyInput by remember(p) { mutableStateOf("") }
    var model by remember(p) { mutableStateOf(ai.model(p)) }
    var url by remember(p) { mutableStateOf(ai.baseUrl(p)) }
    var hasKey by remember(p) { mutableStateOf(ai.hasKey(p)) }
    var models by remember(p) { mutableStateOf<List<String>>(emptyList()) }
    var modelsErr by remember(p) { mutableStateOf<String?>(null) }
    fun save() {
        if (keyInput.isNotBlank()) { ai.saveKey(p, keyInput); hasKey = true; keyInput = "" }
        ai.setModel(p, model)
        if (p == AiProvider.CUSTOM) ai.setBaseUrl(p, url)
    }
    AiCard(
        Icons.Filled.Public, "Altre IA online",
        listOf("ONLINE" to Kimera.Muted) + if (selected in AiProvider.ONLINE) listOf(selected.label to Kimera.Lime) else emptyList(),
        selected == p, canUse = ai.configured(p), onUse = { onUse(p) },
    ) {
        Text(
            "Qualsiasi IA compatibile con lo standard OpenAI, con la tua chiave: scegli quale.",
            style = MaterialTheme.typography.bodyMedium,
            color = Kimera.Muted,
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AiProvider.ONLINE.forEach { o -> Chip(o.label, o == p) { p = o } }
        }
        Spacer(Modifier.height(10.dp))
        if (p == AiProvider.CUSTOM) {
            OutlinedTextField(
                value = url, onValueChange = { url = it.trim() }, singleLine = true,
                label = { Text("Indirizzo API (…/v1)") }, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
        }
        KeyField(keyInput, if (hasKey) "Chiave salvata · scrivine una nuova per cambiarla" else "Chiave API di ${p.label}") { keyInput = it }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = model, onValueChange = { model = it.trim() }, singleLine = true,
            label = { Text("Modello") }, modifier = Modifier.fillMaxWidth(),
        )
        if (models.isNotEmpty()) {
            Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                models.take(60).forEach { m -> Chip(m, m == model) { model = m } }
            }
        }
        modelsErr?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            p.keyUrl?.let { u -> TextButton(onClick = { openUrl(context, u) }) { Text("Crea chiave") } }
            TextButton(enabled = hasKey || keyInput.isNotBlank(), onClick = {
                save()
                modelsErr = null
                scope.launch {
                    models = try { Ai.let { com.kimera.craft.core.ai.OpenAiCompat.models(ai.baseUrl(p), ai.key(p)) } } catch (e: Throwable) { modelsErr = e.userMessage(); emptyList() }
                }
            }) { Text("Modelli") }
            TextButton(enabled = (hasKey || keyInput.isNotBlank()) && model.isNotBlank() && checking == null, onClick = {
                save()
                onUse(p)
                onTest(p)
            }) { Text("Salva e prova", color = Kimera.Orange) }
            if (hasKey) TextButton(onClick = { ai.clearKey(p); hasKey = false }) { Text("Rimuovi chiave", color = MaterialTheme.colorScheme.error) }
        }
        CheckLine(checking == p, status[p])
    }
}

@Composable
private fun LocalCard(
    ai: AiSettings,
    selected: Boolean,
    status: Pair<Boolean, String>?,
    checking: Boolean,
    onUse: () -> Unit,
    onTest: () -> Unit,
) {
    val p = AiProvider.LOCAL
    var url by remember { mutableStateOf(ai.baseUrl(p)) }
    var model by remember { mutableStateOf(ai.model(p)) }
    AiCard(Icons.Filled.Computer, "IA sul tuo PC", listOf("RETE DI CASA" to Kimera.Cyan), selected, canUse = true, onUse = {
        ai.setBaseUrl(p, url); ai.setModel(p, model); onUse()
    }) {
        Text(
            "Ollama o LM Studio sul tuo computer: niente chiavi né costi, i dati restano in casa. " +
                "Scrivi l'indirizzo del PC (Ollama: http://IP-DEL-PC:11434/v1, LM Studio: http://IP-DEL-PC:1234/v1).",
            style = MaterialTheme.typography.bodyMedium,
            color = Kimera.Muted,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = url, onValueChange = { url = it.trim() }, singleLine = true, label = { Text("Indirizzo") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(value = model, onValueChange = { model = it.trim() }, singleLine = true, label = { Text("Modello (es. llama3.2)") }, modifier = Modifier.fillMaxWidth())
        TextButton(enabled = !checking, onClick = { ai.setBaseUrl(p, url); ai.setModel(p, model); onTest() }) { Text("Salva e prova", color = Kimera.Orange) }
        CheckLine(checking, status)
    }
}

@Composable
private fun CheckLine(checking: Boolean, status: Pair<Boolean, String>?) {
    if (checking) Text("Verifica in corso…", style = MaterialTheme.typography.bodySmall, color = Kimera.Muted)
    else status?.let { (ok, msg) ->
        Text(msg, style = MaterialTheme.typography.bodySmall, color = if (ok) Kimera.Lime else MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun KeyField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.trim()) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) Kimera.Bg else Kimera.White,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Feature.Ai else Kimera.Panel)
            .border(1.dp, if (selected) Feature.Ai else Kimera.Line2, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

private fun openUrl(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { context.toast("Nessun browser trovato") }
}

private fun clipboard(context: android.content.Context): String =
    context.getSystemService(android.content.ClipboardManager::class.java)
        ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()

@Composable
private fun StatusPill(label: Pair<String, Color>) {
    Text(
        label.first,
        style = MaterialTheme.typography.labelMedium,
        color = label.second,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(label.second.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun Step(n: Int, title: String, text: String, action: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$n",
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = Kimera.Mono),
            color = Kimera.Bg,
            modifier = Modifier.size(26.dp).clip(RoundedCornerShape(50)).background(Kimera.Orange).padding(top = 3.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Kimera.Faint)
        }
        action()
    }
}
