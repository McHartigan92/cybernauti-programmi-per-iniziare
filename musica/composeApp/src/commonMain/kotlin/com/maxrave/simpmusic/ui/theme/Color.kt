package com.maxrave.simpmusic.ui.theme

import androidx.compose.ui.graphics.Color

// ===== Brand =====

/**
 * Brand seed color. The whole Material 3 ColorScheme is generated from this
 * color at runtime — see [AppTheme].
 */
val seed = Color(0xFFFF8A1F) // Cybernauti: arancione neon del marchio

// ===== Cybernauti =====
// Stessa palette di CyberNautiKit e del sito: fondo quasi nero, neon per gli accenti.
val cnBg = Color(0xFF05060A)
val cnBg2 = Color(0xFF0B0D16)
val cnPanel = Color(0xFF10121C)
val cnPanel2 = Color(0xFF161928)
val cnPanel3 = Color(0xFF1C2033)
val cnOrange = Color(0xFFFF8A1F)
val cnEmber = Color(0xFFFF2B6A)
val cnCyan = Color(0xFF00F0FF)
val cnMagenta = Color(0xFFFF2BD6)
val cnLime = Color(0xFFC6FF00)
val cnViolet = Color(0xFFA78BFA)
val cnWhite = Color(0xFFF5F7FF)
val cnMuted = Color(0xFF9AA3B8)

// ===== Semantic colors (not derivable from the color scheme) =====

/** Liked/favorite state (heart buttons, favorite tiles). */
val favoriteColor = Color(0xFFFF2B6A) // Cybernauti ember

/** Currently playing lyric line. */
val lyricActiveColor = Color(0xFF00F0FF) // Cybernauti ciano

val shimmerBackground = Color(0x7E383737)
val shimmerLine = Color(0xFF4D4848)

// Light-theme counterparts of the shimmer tokens.
val shimmerBackgroundLight = Color(0x7EDCD8D8)
val shimmerLineLight = Color(0xFFCFC8C8)

val overlay = Color(0x32242424)
val blackMoreOverlay = Color(0x8f242424)

// ===== Desktop shell =====
// Spotify-style layering for the desktop window: the window itself takes the extreme, panels
// step one shade back towards the middle so they read as raised. The light panel is not here —
// it comes from colorScheme.surfaceContainer, which already sits at the right distance.

val desktopWindowDark = Color(0xFF05060A)
val desktopWindowLight = Color(0xFFFFFFFF)
val desktopPanelDark = Color(0xFF10121C)

// ===== Legacy — do not add new usages =====

/**
 * Old M3 primary (lavender). Kept only for the SettingScreen storage bar,
 * which stays untouched by owner's decision.
 */
@Deprecated("Legacy storage bar color only — use MaterialTheme.colorScheme.primary in new code")
val md_theme_dark_primary = Color(0xFFB2C5FF)
