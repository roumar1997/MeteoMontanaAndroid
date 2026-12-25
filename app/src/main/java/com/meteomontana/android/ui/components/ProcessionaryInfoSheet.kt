package com.meteomontana.android.ui.components


import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.theme.onSoftTerraColor

/**
 * Silueta de oruga peluda en diagonal (cabeza oscura abajo, cola arriba, con
 * pelillos de punta en abanico) — dibujo elegido por Álvaro de una lámina de
 * referencia de 16 poses (2026-09-05, "usa la 1"). Sin emoji, para que
 * combine con el resto de iconografía Cumbre.
 */
@Composable
fun ProcessionaryIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val s = size.width / 64f
        // Segmentos del cuerpo (de la cabeza hacia la cola), en un espacio de 64x64.
        val segs = listOf(
            Offset(15.7f, 39.2f) to 7.4f,
            Offset(21.5f, 33.2f) to 6.9f,
            Offset(27.9f, 27.7f) to 6.4f,
            Offset(34.1f, 23.5f) to 5.9f,
            Offset(40.4f, 20.2f) to 5.4f,
            Offset(47.4f, 17.6f) to 4.9f,
            Offset(54.0f, 16.0f) to 4.4f
        )
        val headCenter = Offset(10f, 46f)
        val headRadius = 8.4f

        // Cuerpo: cápsulas superpuestas, más gruesas cerca de la cabeza.
        segs.forEach { (pt, r) ->
            drawCircle(color = tint, radius = r * s, center = Offset(pt.x * s, pt.y * s))
        }

        // Pelillos de punta: 3 por segmento, en abanico hacia arriba (el rasgo
        // urticante que hace peligrosa a la procesionaria de verdad).
        segs.forEach { (pt, r) ->
            val cx = pt.x * s
            val cy = (pt.y - r * 0.6f) * s
            val len = r * 1.7f * s
            listOf(-35.0, -8.0, 20.0).forEach { degFromUp ->
                val angle = Math.toRadians(degFromUp - 90.0)
                val dx = (len * kotlin.math.cos(angle)).toFloat()
                val dy = (len * kotlin.math.sin(angle)).toFloat()
                drawLine(tint, Offset(cx, cy), Offset(cx + dx, cy + dy), strokeWidth = 1.2f * s, cap = StrokeCap.Round)
            }
        }

        // Cabeza oscura + un par de patitas.
        val hc = Offset(headCenter.x * s, headCenter.y * s)
        drawCircle(color = tint, radius = headRadius * s, center = hc)
        drawLine(tint, hc + Offset(-1f * s, 7f * s), hc + Offset(-4f * s, 12f * s), strokeWidth = 1.3f * s, cap = StrokeCap.Round)
        drawLine(tint, hc + Offset(3f * s, 7f * s), hc + Offset(2f * s, 13f * s), strokeWidth = 1.3f * s, cap = StrokeCap.Round)
    }
}

/** Relleno y con su ✓ cuando está marcado: que se note sin leer. */
@Composable
private fun MarkButton(label: String, on: Boolean, onClick: () -> Unit) = WideButton(
    label, onClick, Modifier.fillMaxWidth(), if (on) WideButtonLook.Primary else WideButtonLook.Soft, icon = if (on) CumbreIcons.Check else null
)

/** Orugas del pino en esta escuela: marcar que se han visto (o quitarlo) y por qué hay que tener cuidado. */
@Composable
fun ProcessionaryInfoSheet(
    hasKnownProcessionary: Boolean,
    alertActive: Boolean,
    activeNowSet: Boolean,
    onConfirm: () -> Unit,
    onRetract: () -> Unit,
    onActiveNow: () -> Unit,
    onClearActiveNow: () -> Unit,
    onDismiss: () -> Unit
) = FloatingSheet(
    stringResource(R.string.processionary_info_sheet_v2_procesionaria_del_pino), onDismiss, stringResource(R.string.processionary_info_sheet_v2_epoca_habitual_de_diciembre_a)
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Lo primero que hay que poder pulsar, sin desplazarse.
        MarkButton(stringResource(R.string.processionary_info_sheet_si_que_hay_en), hasKnownProcessionary, if (hasKnownProcessionary) onRetract else onConfirm)
        MarkButton(stringResource(R.string.processionary_info_sheet_v2_las_he_visto_antes_de_2), activeNowSet, if (activeNowSet) onClearActiveNow else onActiveNow)
        if (hasKnownProcessionary) Text(
            stringResource(R.string.processionary_info_sheet_v2_confirmado_gracias_por_avisar), color = onSoftTerraColor(), fontWeight = FontWeight.SemiBold, fontSize = 15.sp
        )
        if (alertActive) Text(
            stringResource(R.string.processionary_info_sheet_v2_en_esta_escuela_ya_se),
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f)).padding(12.dp),
            color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold, fontSize = 14.sp
        ) else if (hasKnownProcessionary) SheetNote(stringResource(R.string.processionary_info_sheet_v2_aqui_se_han_visto_otros))
        SheetNote(stringResource(R.string.processionary_info_sheet_v2_si_que_hay_en_este))
        Text(stringResource(R.string.processionary_info_sheet_v2_son_las_orugas_del_pino), color = MaterialTheme.colorScheme.onBackground, fontSize = 15.sp, lineHeight = 21.sp)
        SheetNote(stringResource(R.string.processionary_info_sheet_v2_no_hay_ningun_mapa_fiable))
        if (!alertActive) SheetNote(stringResource(R.string.processionary_info_sheet_v2_las_he_visto_antes_de))
    }
}
