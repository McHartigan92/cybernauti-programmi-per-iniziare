// SPDX-License-Identifier: GPL-3.0-only
package com.maxrave.simpmusic.expect.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@Composable
actual fun FavoritesImportDialog(onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { onDismiss() }
}

actual val isFavoritesImportAvailable: Boolean = false
