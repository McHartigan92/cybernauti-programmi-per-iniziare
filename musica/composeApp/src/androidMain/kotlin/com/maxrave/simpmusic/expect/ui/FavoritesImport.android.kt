// SPDX-License-Identifier: GPL-3.0-only
// Cybernauti Musica: il tasto "Importa" dei preferiti.
package com.maxrave.simpmusic.expect.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maxrave.domain.repository.SearchRepository
import com.maxrave.domain.repository.SongRepository
import com.maxrave.domain.utils.Resource
import com.maxrave.domain.utils.toSongEntity
import com.maxrave.domain.utils.toTrack
import com.maxrave.logger.Logger
import com.maxrave.simpmusic.cybernauti.ShazamFind
import com.maxrave.simpmusic.cybernauti.ShazamHistory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.text.DateFormat
import java.util.Date

private enum class ImportPage { MENU, SHAZAM, SIMPMUSIC }

actual val isFavoritesImportAvailable: Boolean = true

@Composable
actual fun FavoritesImportDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val searchRepository = koinInject<SearchRepository>()
    val songRepository = koinInject<SongRepository>()
    val scope = rememberCoroutineScope()

    var page by remember { mutableStateOf(ImportPage.MENU) }
    var finds by remember { mutableStateOf(ShazamHistory.list(context)) }
    var working by remember { mutableStateOf<String?>(null) } // chiave del brano in corso, o "ALL"
    var message by remember { mutableStateOf<String?>(null) }

    /** Cerca il brano su YouTube Music e lo mette tra i preferiti. Restituisce il videoId o null. */
    suspend fun importFind(find: ShazamFind): String? {
        val query = listOf(find.title, find.artist).filter { it.isNotBlank() }.joinToString(" ")
        val result = runCatching { searchRepository.getSearchDataSong(query).first() }.getOrNull()
        val song = (result as? Resource.Success)?.data?.firstOrNull() ?: return null
        val entity = song.toTrack().toSongEntity()
        songRepository.insertSong(entity).firstOrNull()
        songRepository.updateLikeStatus(entity.videoId, 1)
        ShazamHistory.markImported(context, find.key, entity.videoId)
        return entity.videoId
    }

    fun refresh() {
        finds = ShazamHistory.list(context)
    }

    if (page == ImportPage.SIMPMUSIC) {
        SimpMusicImportDialog(autoPrompt = false, onDismiss = onDismiss)
        return
    }

    AlertDialog(
        onDismissRequest = { if (working == null) onDismiss() },
        title = {
            Text(if (page == ImportPage.MENU) "Importa nei preferiti" else "Trovati con Shazam")
        },
        text = {
            when (page) {
                ImportPage.MENU ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ImportOption(
                            title = "Brani trovati con Shazam (${finds.size})",
                            subtitle = "Riconosciuti qui in Cerca o condivisi dall'app Shazam",
                            onClick = { page = ImportPage.SHAZAM },
                        )
                        HorizontalDivider()
                        ImportOption(
                            title = "Preferiti da SimpMusic",
                            subtitle = "Brani, playlist, album e artisti da un backup di SimpMusic",
                            onClick = { page = ImportPage.SIMPMUSIC },
                        )
                    }

                ImportPage.SHAZAM ->
                    Column {
                        if (finds.isEmpty()) {
                            Text(
                                "Ancora nessun brano. Usa il riconoscimento in Cerca, oppure nell'app Shazam apri un brano, " +
                                    "tocca Condividi e scegli Cybernauti Musica: lo ritrovi qui.",
                            )
                        } else {
                            Text(
                                "Tocca un brano per aggiungerlo ai preferiti: lo cerchiamo su YouTube Music.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(Modifier.size(8.dp))
                            LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
                                items(finds, key = { it.key }) { find ->
                                    ShazamRow(
                                        find = find,
                                        busy = working == find.key || working == "ALL",
                                        onClick = {
                                            if (working != null || find.videoId != null) return@ShazamRow
                                            working = find.key
                                            scope.launch {
                                                val id = runCatching { importFind(find) }.getOrNull()
                                                message = if (id == null) "Non trovato su YouTube Music: ${find.title}" else null
                                                working = null
                                                refresh()
                                            }
                                        },
                                        onRemove = {
                                            if (working == null) {
                                                ShazamHistory.remove(context, find.key)
                                                refresh()
                                            }
                                        },
                                    )
                                }
                            }
                        }
                        message?.let {
                            Spacer(Modifier.size(8.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }

                ImportPage.SIMPMUSIC -> {}
            }
        },
        confirmButton = {
            if (page == ImportPage.SHAZAM && finds.any { it.videoId == null }) {
                TextButton(
                    enabled = working == null,
                    onClick = {
                        working = "ALL"
                        scope.launch {
                            var ok = 0
                            var missing = 0
                            for (find in finds.filter { it.videoId == null }) {
                                val id =
                                    runCatching { importFind(find) }
                                        .onFailure { Logger.e("FavoritesImport", "Shazam import: ${it.message}") }
                                        .getOrNull()
                                if (id != null) ok++ else missing++
                                refresh()
                            }
                            message = "Aggiunti ai preferiti: $ok" + if (missing > 0) " · non trovati: $missing" else ""
                            working = null
                        }
                    },
                ) { Text("Aggiungi tutti") }
            } else {
                TextButton(onClick = onDismiss, enabled = working == null) { Text("Chiudi") }
            }
        },
        dismissButton = {
            if (page == ImportPage.SHAZAM) {
                TextButton(onClick = { page = ImportPage.MENU; message = null }, enabled = working == null) { Text("Indietro") }
            }
        },
    )
}

@Composable
private fun ImportOption(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ShazamRow(
    find: ShazamFind,
    busy: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(find.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(
                listOf(find.artist, DateFormat.getDateInstance(DateFormat.SHORT).format(Date(find.foundAt)), find.source)
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.width(8.dp))
        when {
            busy -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            find.videoId != null -> Text("♥", color = MaterialTheme.colorScheme.primary)
            else -> TextButton(onClick = onRemove) { Text("✕") }
        }
    }
}
