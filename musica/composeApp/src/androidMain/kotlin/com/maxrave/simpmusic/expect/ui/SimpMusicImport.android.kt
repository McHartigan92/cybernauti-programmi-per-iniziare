// SPDX-License-Identifier: GPL-3.0-only
// Cybernauti Musica: porta qui i preferiti da SimpMusic.
package com.maxrave.simpmusic.expect.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.maxrave.common.DB_NAME
import com.maxrave.data.cybernauti.FavoritesImporter
import com.maxrave.logger.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.File
import java.util.zip.ZipInputStream

/** I pacchetti di SimpMusic che cerchiamo sul telefono (versione normale e di sviluppo). */
private val SIMPMUSIC_PACKAGES = listOf("com.maxrave.simpmusic", "com.maxrave.simpmusic.dev")
private const val PREFS = "cybernauti"
private const val KEY_PROMPTED = "simpmusic_import_prompted"

private sealed interface ImportState {
    data object Intro : ImportState

    data object Working : ImportState

    data class Done(
        val result: FavoritesImporter.Result,
    ) : ImportState

    data class Failed(
        val message: String,
    ) : ImportState
}

private fun Context.installedSimpMusic(): String? = SIMPMUSIC_PACKAGES.firstOrNull { packageManager.getLaunchIntentForPackage(it) != null }

actual val isSimpMusicImportAvailable: Boolean = true

@Composable
actual fun SimpMusicImportDialog(
    autoPrompt: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val simpMusicPackage = remember { context.installedSimpMusic() }

    // Proposta automatica: una volta sola e solo se SimpMusic c'è.
    if (autoPrompt && (simpMusicPackage == null || prefs.getBoolean(KEY_PROMPTED, false))) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    LaunchedEffect(Unit) { if (autoPrompt) prefs.edit().putBoolean(KEY_PROMPTED, true).apply() }

    val importer = koinInject<FavoritesImporter>()
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<ImportState>(ImportState.Intro) }

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            state = ImportState.Working
            scope.launch {
                state =
                    try {
                        val dbFile = withContext(Dispatchers.IO) { extractDatabase(context, uri) }
                        try {
                            val result = importer.importFrom(dbFile.absolutePath)
                            if (result.isEmpty) {
                                ImportState.Failed("Nel backup non ci sono preferiti, playlist o artisti seguiti.")
                            } else {
                                ImportState.Done(result)
                            }
                        } finally {
                            dbFile.delete()
                        }
                    } catch (e: FavoritesImporter.NotABackupException) {
                        ImportState.Failed("Questo file non è un backup di SimpMusic. Scegli il file .zip creato da SimpMusic.")
                    } catch (e: Exception) {
                        Logger.e("SimpMusicImport", "Import failed: ${e.message}")
                        ImportState.Failed("Importazione non riuscita: ${e.message ?: "errore sconosciuto"}")
                    }
            }
        }

    AlertDialog(
        onDismissRequest = { if (state != ImportState.Working) onDismiss() },
        title = { Text("Porta qui i tuoi preferiti") },
        text = {
            when (val s = state) {
                ImportState.Intro ->
                    Column {
                        Text(
                            if (simpMusicPackage != null) {
                                "Abbiamo trovato SimpMusic su questo telefono. Android non permette a un'app di leggere " +
                                    "i dati di un'altra, ma bastano due passi:"
                            } else {
                                "Puoi copiare qui la libreria da un backup di SimpMusic:"
                            },
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("1. In SimpMusic apri Impostazioni → Backup e crea un backup (file .zip).")
                        Spacer(Modifier.height(6.dp))
                        Text("2. Torna qui, tocca \"Scegli il backup\" e selezionalo.")
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Copiamo brani preferiti, playlist, album e playlist salvati e artisti seguiti. " +
                                "Quello che hai già qui resta com'è.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                ImportState.Working ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(16.dp))
                        Text("Importazione in corso…")
                    }

                is ImportState.Done ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Fatto! Dal backup abbiamo portato qui:")
                        Spacer(Modifier.height(4.dp))
                        Text("• ${s.result.likedSongs} brani preferiti")
                        Text("• ${s.result.localPlaylists} playlist")
                        Text("• ${s.result.albums} album e ${s.result.savedPlaylists} playlist salvate")
                        Text("• ${s.result.artists} artisti seguiti")
                    }

                is ImportState.Failed -> Text(s.message)
            }
        },
        confirmButton = {
            when (state) {
                ImportState.Intro, is ImportState.Failed ->
                    TextButton(onClick = { picker.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }) {
                        Text("Scegli il backup")
                    }

                is ImportState.Done -> TextButton(onClick = onDismiss) { Text("Chiudi") }
                ImportState.Working -> {}
            }
        },
        dismissButton = {
            if (state == ImportState.Intro || state is ImportState.Failed) {
                Row {
                    if (simpMusicPackage != null) {
                        TextButton(onClick = {
                            context.packageManager.getLaunchIntentForPackage(simpMusicPackage)?.let(context::startActivity)
                        }) { Text("Apri SimpMusic") }
                    }
                    TextButton(onClick = onDismiss) { Text("Non ora") }
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Estrae il database "Music Database" dallo zip di backup in un file temporaneo. Se il file scelto non è
 * uno zip, lo tratta come il database stesso.
 */
private fun extractDatabase(
    context: Context,
    uri: Uri,
): File {
    val out = File(context.cacheDir, "simpmusic_import.db")
    out.delete()
    var found = false
    context.contentResolver.openInputStream(uri)?.use { input ->
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.substringAfterLast('/') == DB_NAME) {
                    out.outputStream().use { zip.copyTo(it) }
                    found = true
                    break
                }
                entry = zip.nextEntry
            }
        }
    } ?: throw IllegalStateException("Impossibile aprire il file")
    if (!found) {
        // Non è uno zip di backup: proviamo a usarlo direttamente come database.
        context.contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } }
        val header = out.inputStream().use { s -> ByteArray(16).also { s.read(it) } }
        if (!String(header, Charsets.US_ASCII).startsWith("SQLite format 3")) {
            out.delete()
            throw FavoritesImporter.NotABackupException()
        }
    }
    return out
}
