package com.kimera.craft.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimera.craft.R

/** Palette CyberNautiKit: fondo scuro, arancione neon come colore del marchio, un neon per ogni funzione. */
object Kimera {
    val Orange = Color(0xFFFF8A1F)
    val Ember = Color(0xFFFF2B6A)
    val Bg = Color(0xFF05060A)
    val Bg2 = Color(0xFF0B0D16)
    val Panel = Color(0xFF10121C)
    val Panel2 = Color(0xFF161928)
    val Line = Color(0x14FFFFFF)
    val Line2 = Color(0x29FFFFFF)
    val White = Color(0xFFF5F7FF)
    val Muted = Color(0xFF9AA3B8)
    val Faint = Color(0xFF7F889D)
    val Cyan = Color(0xFF00F0FF)
    val Magenta = Color(0xFFFF2BD6)
    val Lime = Color(0xFFC6FF00)
    val Violet = Color(0xFFA78BFA)

    val Neon: Brush get() = Brush.linearGradient(listOf(Orange, Ember))
    val NeonSoft: Brush get() = Brush.linearGradient(listOf(Orange.copy(alpha = 0.6f), Ember.copy(alpha = 0.5f)))

    val Display = FontFamily(
        Font(R.font.unbounded_semibold, FontWeight.SemiBold),
        Font(R.font.unbounded_bold, FontWeight.Bold),
    )
    val Body = FontFamily(
        Font(R.font.space_grotesk_regular, FontWeight.Normal),
        Font(R.font.space_grotesk_medium, FontWeight.Medium),
        Font(R.font.space_grotesk_bold, FontWeight.SemiBold),
        Font(R.font.space_grotesk_bold, FontWeight.Bold),
    )
    val Mono = FontFamily(
        Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
        Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
    )
}

/** Ogni funzione ha il suo neon: lo stesso colore della sua lama nel logo. */
object Feature {
    val Pdf = Color(0xFFFF3355)
    val Sign = Color(0xFFFFB020)
    val Scan = Color(0xFFB6FF00)
    val Merge = Color(0xFF00FFA3)
    val Images = Color(0xFFFFE14D)
    val Docs = Color(0xFF3D8BFF)
    val Code = Color(0xFFA65BFF)
    val Diary = Color(0xFF00E5FF)
    val Memo = Color(0xFFFF2BD6)
    val Ai = Color(0xFFFF9E7A)
    val Audio = Color(0xFF7C8CFF)
}

/** Colore d'accento della schermata corrente (arancione CyberNautiKit, o quello della funzione aperta). */
val LocalAccent = staticCompositionLocalOf { Kimera.Orange }

private val Scheme = darkColorScheme(
    primary = Kimera.Orange,
    onPrimary = Kimera.Bg,
    primaryContainer = Color(0xFF4A2205),
    onPrimaryContainer = Color(0xFFFFDCC2),
    secondary = Kimera.Magenta,
    onSecondary = Kimera.Bg,
    secondaryContainer = Color(0xFF3D0A33),
    onSecondaryContainer = Color(0xFFFFD6F5),
    tertiary = Kimera.Lime,
    onTertiary = Kimera.Bg,
    tertiaryContainer = Color(0xFF2B3600),
    onTertiaryContainer = Color(0xFFE9FFB0),
    background = Kimera.Bg,
    onBackground = Kimera.White,
    surface = Kimera.Bg,
    onSurface = Kimera.White,
    surfaceVariant = Kimera.Panel2,
    onSurfaceVariant = Kimera.Muted,
    surfaceTint = Kimera.Orange,
    surfaceContainerLowest = Kimera.Bg,
    surfaceContainerLow = Kimera.Bg2,
    surfaceContainer = Kimera.Panel,
    surfaceContainerHigh = Kimera.Panel2,
    surfaceContainerHighest = Color(0xFF1C2033),
    inverseSurface = Kimera.White,
    inverseOnSurface = Kimera.Bg,
    outline = Kimera.Line2,
    outlineVariant = Kimera.Line,
    error = Color(0xFFFF5C7A),
    onError = Kimera.Bg,
    errorContainer = Color(0xFF4A0F1E),
    onErrorContainer = Color(0xFFFFD9DF),
    scrim = Color(0xCC000000),
)

private fun body(size: Int, weight: FontWeight = FontWeight.Normal, line: Int = (size * 1.45f).toInt()) =
    TextStyle(fontFamily = Kimera.Body, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private fun display(size: Int, line: Int = (size * 1.2f).toInt()) =
    TextStyle(fontFamily = Kimera.Display, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = line.sp, letterSpacing = (-0.3).sp)

private val Type = Typography(
    displayLarge = display(48),
    displayMedium = display(38),
    displaySmall = display(30),
    headlineLarge = display(28),
    headlineMedium = display(24),
    headlineSmall = display(20),
    titleLarge = body(21, FontWeight.Bold),
    titleMedium = body(17, FontWeight.SemiBold),
    titleSmall = body(15, FontWeight.SemiBold),
    bodyLarge = body(16),
    bodyMedium = body(14),
    bodySmall = body(12),
    labelLarge = body(14, FontWeight.Medium),
    labelMedium = body(12, FontWeight.Medium),
    labelSmall = body(11, FontWeight.Medium),
)

private val Shape = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Tema unico, sempre scuro, con l'arancione neon di CyberNautiKit. */
@Composable
fun KimeraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = Type, shapes = Shape) {
        CompositionLocalProvider(
            LocalAccent provides Kimera.Orange,
            // testo chiaro anche dove non c'è una Surface (altrimenti sarebbe nero sul fondo scuro)
            androidx.compose.material3.LocalContentColor provides Scheme.onBackground,
            content = content,
        )
    }
}

/** Ricolora una schermata con il neon della sua funzione (pulsanti, cursori, selezioni, etichette). */
@Composable
fun FeatureTheme(accent: Color, content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val scheme = base.copy(
        primary = accent,
        surfaceTint = accent,
        primaryContainer = lerp(Kimera.Bg, accent, 0.28f),
        onPrimaryContainer = lerp(accent, Color.White, 0.7f),
    )
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(
            LocalAccent provides accent,
            // senza una Surface il testo prenderebbe il nero di default: invisibile sul fondo scuro
            androidx.compose.material3.LocalContentColor provides scheme.onBackground,
            androidx.compose.foundation.text.selection.LocalTextSelectionColors provides
                androidx.compose.foundation.text.selection.TextSelectionColors(accent, accent.copy(alpha = 0.35f)),
            content = content,
        )
    }
}

// ---------- elementi di stile riutilizzabili ----------

/** Pannello "vetro": fondo leggermente più chiaro e bordo sottile; con [neon] il bordo si accende (arancione o [accent]). */
fun Modifier.glass(shape: Shape = RoundedCornerShape(22.dp), neon: Boolean = false, accent: Color? = null): Modifier =
    this
        .background(Kimera.Panel, shape)
        .then(
            when {
                neon && accent != null -> Modifier.border(1.dp, accent.copy(alpha = 0.6f), shape)
                neon -> Modifier.border(1.dp, Kimera.NeonSoft, shape)
                else -> Modifier.border(1.dp, Kimera.Line2, shape)
            },
        )

/** Bagliori neon sfumati sullo sfondo: arancione in alto, [accent] (di default rosso brace) sul lato. */
fun Modifier.neonBackdrop(accent: Color = Kimera.Ember): Modifier = this
    .background(Kimera.Bg)
    .drawBehind {
        drawCircle(
            Brush.radialGradient(listOf(Kimera.Orange.copy(alpha = 0.17f), Color.Transparent), center = Offset(size.width * 0.05f, size.height * 0.02f), radius = size.width * 0.9f),
            radius = size.width * 0.9f, center = Offset(size.width * 0.05f, size.height * 0.02f),
        )
        drawCircle(
            Brush.radialGradient(listOf(accent.copy(alpha = 0.12f), Color.Transparent), center = Offset(size.width, size.height * 0.45f), radius = size.width * 0.85f),
            radius = size.width * 0.85f, center = Offset(size.width, size.height * 0.45f),
        )
    }

/** Piccola etichetta maiuscola e spaziata (l'"eyebrow" del sito), nel colore d'accento. */
@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = LocalAccent.current) {
    Text(
        text.uppercase(),
        modifier = modifier,
        color = color,
        style = TextStyle(fontFamily = Kimera.Mono, fontSize = 11.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold),
    )
}

/** Logo testuale: CYBERNAUTI bianco + KIT arancione. */
@Composable
fun Wordmark(size: TextUnit = 20.sp, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Kimera.White)) { append("CYBERNAUTI") }
                withStyle(SpanStyle(color = Kimera.Orange)) { append("KIT") }
            },
            fontFamily = Kimera.Display,
            fontWeight = FontWeight.Bold,
            fontSize = size,
            letterSpacing = 0.5.sp,
        )
    }
}

/** Contenitore con sfondo neon per le schermate principali. */
@Composable
fun NeonSurface(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.neonBackdrop(), content = content)
}

/** Logo di CyberNautiKit: il coltellino cyberpunk, ogni lama una funzione. */
@Composable
fun KimeraMascot(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(R.drawable.nautikit_logo),
        contentDescription = "CyberNautiKit",
        modifier = modifier.clip(RoundedCornerShape(12.dp)),
    )
}
