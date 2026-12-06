// SPDX-License-Identifier: GPL-3.0-only
// Cybernauti Musica: porta qui i preferiti da SimpMusic.
package com.maxrave.simpmusic.expect.ui

import androidx.compose.runtime.Composable

/**
 * Dialogo "Porta qui i tuoi preferiti da SimpMusic". Con [autoPrompt] compare da solo una volta sola,
 * e solo se SimpMusic è installato sul telefono; senza, si apre sempre (voce nelle Impostazioni).
 * Solo Android: su Desktop non mostra nulla e chiama subito [onDismiss].
 */
@Composable
expect fun SimpMusicImportDialog(
    autoPrompt: Boolean,
    onDismiss: () -> Unit,
)

/** true se su questa piattaforma l'importazione da SimpMusic è disponibile (Android). */
expect val isSimpMusicImportAvailable: Boolean
