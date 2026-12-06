// SPDX-License-Identifier: GPL-3.0-only
package com.maxrave.simpmusic.expect.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@Composable
actual fun SimpMusicImportDialog(
    autoPrompt: Boolean,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(Unit) { onDismiss() }
}

actual val isSimpMusicImportAvailable: Boolean = false
