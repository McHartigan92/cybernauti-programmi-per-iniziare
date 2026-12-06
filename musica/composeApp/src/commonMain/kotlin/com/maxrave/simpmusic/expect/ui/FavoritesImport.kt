// SPDX-License-Identifier: GPL-3.0-only
// Cybernauti Musica: il tasto "Importa" dei preferiti.
package com.maxrave.simpmusic.expect.ui

import androidx.compose.runtime.Composable

/**
 * Dialogo "Importa nei preferiti": brani trovati con Shazam (riconosciuti in Cerca o condivisi
 * dall'app Shazam) e preferiti da SimpMusic. Solo Android.
 */
@Composable
expect fun FavoritesImportDialog(onDismiss: () -> Unit)

expect val isFavoritesImportAvailable: Boolean
