package com.meteomontana.android.ui.components.floating

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

/** Hasta dónde encoge, como en iOS: un título largo se quedaba en 8 puntos, ilegible. */
private const val SMALLEST = 0.6f

/** Rótulo de una línea que se encoge antes de cortarse: para pestañas y segmentos, que reparten un ancho fijo. */
@Composable
fun FitText(text: String, color: Color, style: TextStyle, modifier: Modifier = Modifier) = BasicText(
    text, modifier, style = style.copy(color = color), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
    autoSize = TextAutoSize.StepBased(minFontSize = maxOf(8f, style.fontSize.value * SMALLEST).sp, maxFontSize = style.fontSize, stepSize = 0.5.sp)
)

/** Rótulo centrado bajo un icono: una palabra por línea y cada una se encoge antes que partirse («Copiar / enlace»). */
@Composable
fun FitWords(text: String, color: Color, style: TextStyle, modifier: Modifier = Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    text.split(' ', limit = 2).forEach { FitText(it, color, style) }
}
