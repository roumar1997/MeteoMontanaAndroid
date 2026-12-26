package com.meteomontana.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.meteomontana.android.domain.util.WindGuide
import com.meteomontana.android.ui.theme.Mono

/** Flecha que apunta HACIA donde va el viento; [fromDegrees] es de dónde sopla. Sin dato, hueco del mismo tamaño. */
@Composable
internal fun WindArrow(fromDegrees: Int?, size: Dp, color: Color) {
    if (fromDegrees == null) {
        Box(Modifier.size(size))
        return
    }
    // Dibujada mirando al este (90°), por eso se le restan.
    Canvas(Modifier.size(size).rotate(WindGuide.headingDegrees(fromDegrees) - 90f)) {
        val w = this.size.width
        val mid = this.size.height / 2
        val stroke = w * 0.13f
        val tip = Offset(w * 0.92f, mid)
        drawLine(color, Offset(w * 0.08f, mid), tip, stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.58f, mid - w * 0.3f), tip, stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.58f, mid + w * 0.3f), tip, stroke, StrokeCap.Round)
    }
}

/** Racha en km/h: en gris, y solo las muy fuertes en el color principal (Álvaro, 2026-12-26). */
@Composable
internal fun GustText(kmh: Int, text: String, fontSize: TextUnit) {
    val strong = WindGuide.isStrongGust(kmh)
    Text(
        text, fontFamily = Mono, fontSize = fontSize, maxLines = 1, softWrap = false,
        color = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal
    )
}
