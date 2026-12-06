package com.kimera.craft.formats.pdf

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kimera.craft.ui.BusyOverlay
import com.kimera.craft.ui.ConfirmDialog
import com.kimera.craft.ui.toast
import com.kimera.craft.ui.userMessage
import kotlinx.coroutines.launch

/** Elenco dei campi del modulo PDF, compilabili uno per uno. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormFillScreen(ws: PdfWorkspace, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fields by remember { mutableStateOf<List<FormField>?>(null) }
    val values = remember { mutableStateMapOf<String, String>() }
    var busy by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }

    LaunchedEffect(ws.version) {
        val read = try {
            ws.read(PdfForms::read)
        } catch (e: Throwable) {
            context.toast("Errore: ${e.userMessage()}")
            emptyList()
        }
        fields = read
        values.clear()
        read.forEach { values[it.name] = it.value }
    }

    val changed = fields.orEmpty().filter { values[it.name] != it.value }

    fun apply(flatten: Boolean) {
        val toWrite = changed.associate { it.name to values[it.name].orEmpty() }
        busy = true
        scope.launch {
            try {
                var failed = emptyList<String>()
                ws.edit { failed = PdfForms.fill(doc, toWrite, flatten) }
                if (failed.isNotEmpty()) context.toast("Alcuni campi non sono stati scritti: ${failed.joinToString()}")
                else context.toast(if (flatten) "Modulo compilato e reso definitivo" else "Modulo compilato")
                onClose()
            } catch (e: Throwable) {
                context.toast("Errore: ${e.userMessage()}")
            } finally {
                busy = false
            }
        }
    }

    fun close() = if (changed.isEmpty()) onClose() else confirmExit = true
    BackHandler { close() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = ::close) { Icon(Icons.Filled.Close, "Chiudi") } },
                title = { Text("Compila modulo") },
                actions = {
                    IconButton(enabled = changed.isNotEmpty() && !busy, onClick = { apply(false) }) {
                        Icon(Icons.Filled.Check, "Applica")
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Altro") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Applica e rendi definitivo") },
                                enabled = !fields.isNullOrEmpty(),
                                onClick = { menu = false; apply(true) },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).imePadding()) {
            val list = fields
            when {
                list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                list.isEmpty() -> Text(
                    "Questo PDF non contiene campi compilabili.\n\nPuoi comunque scriverci sopra: tocca una pagina e usa lo strumento \"Testo\".",
                    Modifier.align(Alignment.Center).padding(32.dp),
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        Text(
                            "\"Rendi definitivo\" trasforma i campi in testo fisso: utile prima di inviare il documento.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(list, key = { it.name }) { f ->
                        FieldEditor(f, values[f.name].orEmpty()) { values[f.name] = it }
                    }
                }
            }
            if (busy) BusyOverlay("Compilazione…")
        }
    }

    if (confirmExit) {
        ConfirmDialog(
            title = "Scartare i dati inseriti?",
            message = "I valori non applicati andranno persi.",
            confirm = "Scarta",
            onDismiss = { confirmExit = false },
            onConfirm = { confirmExit = false; onClose() },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FieldEditor(f: FormField, value: String, onChange: (String) -> Unit) {
    val enabled = !f.readOnly
    when (f.kind) {
        FormField.Kind.TEXT, FormField.Kind.MULTILINE -> OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(f.label) },
            enabled = enabled,
            singleLine = f.kind == FormField.Kind.TEXT,
            minLines = if (f.kind == FormField.Kind.MULTILINE) 3 else 1,
            modifier = Modifier.fillMaxWidth(),
        )
        FormField.Kind.CHECKBOX -> Row(
            Modifier.fillMaxWidth().clickable(enabled) { onChange((value != "true").toString()) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = value == "true", onCheckedChange = { onChange(it.toString()) }, enabled = enabled)
            Text(f.label)
        }
        FormField.Kind.RADIO -> Column {
            Text(f.label, style = MaterialTheme.typography.labelLarge)
            f.options.forEach { opt ->
                Row(
                    Modifier.fillMaxWidth().clickable(enabled) { onChange(opt) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = value == opt, onClick = { onChange(opt) }, enabled = enabled)
                    Text(opt)
                }
            }
        }
        FormField.Kind.CHOICE -> {
            var open by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded = open, onExpandedChange = { if (enabled) open = it }) {
                OutlinedTextField(
                    value = value,
                    onValueChange = {},
                    readOnly = true,
                    enabled = enabled,
                    label = { Text(f.label) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    f.options.forEach { opt ->
                        DropdownMenuItem(text = { Text(opt) }, onClick = { onChange(opt); open = false })
                    }
                }
            }
        }
    }
}
