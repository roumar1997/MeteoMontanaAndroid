package com.meteomontana.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

/** Racha en km/h; las muy fuertes, en blanco sobre el color principal. */
@Composable
internal fun GustText(kmh: Int, text: String, fontSize: TextUnit) {
    val strong = WindGuide.isStrongGust(kmh)
    val primary = MaterialTheme.colorScheme.primary
    Box(
        if (strong) Modifier.clip(RoundedCornerShape(3.dp)).background(primary).padding(horizontal = 1.dp) else Modifier,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontFamily = Mono, fontSize = fontSize, maxLines = 1, softWrap = false,
            color = if (strong) MaterialTheme.colorScheme.onPrimary else primary,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal
        )
    }
}

/** El punto cardinal en el idioma de la app (en inglés, oeste es «W»). */
@Composable
internal fun compassLabel(fromDegrees: Int): String {
    val point = WindGuide.compassFrom(fromDegrees)
    val english = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "en"
    return if (english) point.replace('O', 'W') else point
}
