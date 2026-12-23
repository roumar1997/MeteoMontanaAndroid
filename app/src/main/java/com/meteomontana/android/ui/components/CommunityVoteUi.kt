package com.meteomontana.android.ui.components


import com.meteomontana.android.util.CatalogLabels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.domain.model.OrientationSummary
import com.meteomontana.android.domain.model.SunHours
import com.meteomontana.android.ui.theme.EyebrowTextStyle
import com.meteomontana.android.ui.theme.Terra
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.domain.util.Aspect
import com.meteomontana.android.ui.components.floating.ChoicePill

/**
 * Barras de votos (compartidas por orientación y grado). El orden lo da shared (`VoteOrdering`, el mismo que iOS): más
 * votado primero y, en empate, por grado o por nombre, para que las barras NO cambien de sitio entre aperturas.
 * [barColor] = el color de cada opción (los grados llevan el suyo, como en la app); null = terracota.
 */
@Composable
internal fun VoteBars(votes: Map<String, Int>, highlight: String?, myVote: String?, barColor: ((String) -> Color)? = null) {
    val max = (votes.values.maxOrNull() ?: 1).coerceAtLeast(1)
    com.meteomontana.android.domain.usecase.community.VoteOrdering.ordered(votes).forEach { (option, count) ->
        val color = barColor?.invoke(option) ?: Terra
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                option,
                style = EyebrowTextStyle.copy(fontSize = 12.sp),
                color = if (option == highlight) Terra else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.widthIn(min = 38.dp)
            )
            Box(Modifier.weight(1f).height(14.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(7.dp))) {
                Box(Modifier.fillMaxWidth(count / max.toFloat()).height(14.dp)
                    .background(if (option == highlight) color else color.copy(alpha = 0.55f),
                        RoundedCornerShape(7.dp)))
            }
            Text(
                "$count" + if (option == myVote) stringResource(R.string.community_vote_ui_v3_tu) else "",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Los votos que hay, hacia dónde mira ahora el móvil y los ocho rumbos para votar. */
@Composable
fun OrientationVoteContent(summary: OrientationSummary?, onVote: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (summary != null && summary.votes.isNotEmpty()) VoteBars(summary.votes, summary.consensus, summary.myVote)
        // La brújula informa, no decide: la del móvil se descalibra con facilidad, así que el rumbo lo elige la persona.
        rememberDeviceHeading(stepDegrees = 2f)?.let { heading ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                CompassDial(heading)
                Text(
                    stringResource(R.string.community_vote_ui_v2_estas_mirando_al, CatalogLabels.aspect(Aspect.fromDegrees(heading)), Aspect.degreesLabel(heading)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Aspect.ALL.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { a -> ChoicePill(CatalogLabels.aspect(a), summary?.myVote == a, { onVote(a) }, Modifier.weight(1f)) }
            }
        }
    }
}

/** Todos los grados en orden (4a, 4a+, ... 8c+): sirve para saber cuáles son contiguos. */
internal val SUFFIXES = listOf("a", "a+", "b", "b+", "c", "c+")
internal val ALL_GRADES = listOf("4", "5", "6", "7", "8").flatMap { n -> SUFFIXES.map { n + it } }

/**
 * Qué voto queda al pulsar [g]: si ya está elegido, se quita de un voto doble (queda el otro); si es el contiguo del
 * grado elegido, el voto pasa a ser el PAR (6b/6b+, de menor a mayor); si no, es el nuevo voto.
 */
internal fun nextGradeVote(g: String, current: String?): String {
    val parts = gradeParts(current)
    val gi = ALL_GRADES.indexOf(g)
    if (gi < 0) return g
    if (g in parts) return if (parts.size == 2) (if (parts[0] == g) parts[1] else parts[0]) else g
    if (parts.size == 1) {
        val pi = ALL_GRADES.indexOf(parts[0])
        if (pi >= 0 && kotlin.math.abs(pi - gi) == 1) return if (pi < gi) parts[0] + "/" + g else g + "/" + parts[0]
    }
    return g
}

/** Tira horaria de sol (amarillo = al sol, azul tinta = sombra). */
@Composable
fun SunStrip(sun: SunHours, modifier: Modifier = Modifier) {
    if (sun.hours.isEmpty()) return
    val sunColor = Color(0xFFE8B84B)
    val shadeColor = Color(0xFF3D4A5C)
    Column(modifier) {
        // Titulo + leyenda EN LA MISMA FILA (feedback N1: aprovechar el espacio).
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.community_vote_ui_sol_en_esta_pared), style = EyebrowTextStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LegendDot(Color(0xFFE8B84B), stringResource(R.string.w_sun)); LegendDot(Color(0xFF3D4A5C), stringResource(R.string.w_shade))
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            sun.hours.forEach { h ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(18.dp)
                        .background(if (h.inSun) sunColor else shadeColor, RoundedCornerShape(4.dp)))
                    val hour = h.time.substringAfter('T').take(2).trimStart('0').ifEmpty { "0" }
                    Text(hour, fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.width(9.dp).height(9.dp).background(color, RoundedCornerShape(2.dp)))
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
