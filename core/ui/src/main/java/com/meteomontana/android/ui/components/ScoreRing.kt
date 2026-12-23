package com.meteomontana.android.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.meteomontana.android.util.CatalogLabels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.core.ui.R

/** La nota en un anillo que se llena con su color (sin nota: anillo vacío y «—»). */
@Composable
fun ScoreRing(score: Int?, wet: Boolean = false, diameter: Dp = 58.dp) {
    // Mojada: anillo azul entero con una gota en el centro (no número); la lista dice «Mojada» al lado.
    val color = if (wet) rainBlue() else score?.let { scoreColor(it) } ?: MaterialTheme.colorScheme.onSurfaceVariant
    val track = cumbrePillBg()
    val label = score?.let { "$it, ${CatalogLabels.scoreLabel(it)}" } ?: stringResource(R.string.schools_card_no_score)
    Box(
        Modifier.size(diameter).semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(diameter * 0.9f)) {
            val stroke = diameter.toPx() * 0.103f
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            if (score != null || wet) {
                val sweep = if (wet) 360f else 360f * score!!.coerceIn(2, 100) / 100f
                drawArc(color, -90f, sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        if (wet) Icon(Icons.Filled.WaterDrop, null, tint = color, modifier = Modifier.size(diameter * 0.42f))
        else Text(
            score?.toString() ?: "—",
            style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = (diameter.value * 0.362f).sp),
            color = color
        )
    }
}

/** Azul de lluvia (claro u oscuro según el tema). */
@Composable
fun rainBlue(): Color =
    if (MaterialTheme.colorScheme.background.luminance() > 0.5f) com.meteomontana.android.ui.theme.RainBlue else com.meteomontana.android.ui.theme.RainBlueDark

@Composable
fun cumbrePillBg(): Color =
    if (MaterialTheme.colorScheme.background.luminance() > 0.5f) com.meteomontana.android.ui.theme.Paper else Color(0xFF2E2C25)

/** Verde de «bien»: roca seca, material cubierto. */
@Composable
fun okColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() > 0.5f) com.meteomontana.android.ui.theme.Ok else Color(0xFF7DA068)
