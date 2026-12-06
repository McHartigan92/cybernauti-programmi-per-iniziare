package com.kimera.craft.formats.pdf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color

/**
 * Elementi disegnati sopra una pagina, in coordinate normalizzate 0..1
 * rispetto alla pagina così come viene visualizzata (rotazione inclusa).
 */
sealed interface Mark {
    /** Tratto a mano libera. [width] è una frazione della larghezza pagina. */
    data class Ink(val points: List<Offset>, val color: Color, val width: Float) : Mark

    /** Rettangolo: evidenziatore semitrasparente, bianchetto o riquadro pieno. */
    data class Box(val rect: Rect, val color: Color, val kind: BoxKind) : Mark

    /** Testo. [pos] è l'angolo in alto a sinistra, [size] una frazione della larghezza pagina. */
    data class Label(val pos: Offset, val text: String, val color: Color, val size: Float) : Mark

    /** Immagine (es. firma) da un file PNG, posizionata nel rettangolo [rect]. */
    data class Picture(val rect: Rect, val path: String) : Mark
}

enum class BoxKind { HIGHLIGHT, WHITEOUT }

/** Posizione della linea di base rispetto alla cima del testo, in multipli della dimensione font. */
const val BASELINE = 0.8f
const val LINE_HEIGHT = 1.25f
const val HIGHLIGHT_ALPHA = 0.35f
