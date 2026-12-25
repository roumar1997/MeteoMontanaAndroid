package com.meteomontana.android.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.domain.model.SchoolScore
import com.meteomontana.android.domain.util.WindGuide
import com.meteomontana.android.domain.util.oneDecimal
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.util.AppText

// Las próximas horas de la tarjeta de una escuela: barras, hora, lluvia, flecha, viento y rachas. Gemelo de `HourStrip.swift`.
// Todo en UN dibujo: con una vista por dato eran unas cincuenta por tarjeta, y la lista iba a tirones.

private val BAR_ROOM = 30.dp
private val GAP = 3.dp
private val ARROW = 11.dp

private class Cell(val text: TextLayoutResult, val fill: Color? = null)

@Composable
internal fun HourStrip(scores: List<Int>, hours: List<Int>, best: Int?, wind: SchoolScore?) {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val ink = MaterialTheme.colorScheme.onBackground
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val rain = rainBlue()

    val rows = remember(scores, hours, wind, ink, soft, primary, onPrimary, rain, density) {
        fun cell(text: String, color: Color, bold: Boolean, small: Boolean, fill: Color? = null) = Cell(
            measurer.measure(
                text, TextStyle(
                    color = color, fontFamily = Mono, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                    fontSize = if (small) with(density) { 8.dp.toSp() } else 9.5.sp
                ), maxLines = 1, softWrap = false
            ), fill
        )
        val n = scores.size
        val shown = wind?.takeIf { it.hourlyWind.isNotEmpty() }
        val anyRain = shown?.hourlyRain?.take(n)?.any { it > 0 } == true
        StripRows(
            hours = List(n) { i -> cell("%02d".format(hours[i]), if (i == 0) ink else soft, bold = i == 0, small = false) },
            rain = if (!anyRain) emptyList() else List(n) { i ->
                shown?.hourlyRain?.getOrNull(i)?.takeIf { it > 0 }?.let { cell("${oneDecimal(it, AppText.lang())}mm", rain, bold = false, small = true) }
            },
            arrows = if (shown == null) emptyList() else List(n) { i -> shown.hourlyWindDirection.getOrNull(i)?.let { WindGuide.headingDegrees(it) - 90f } },
            wind = if (shown == null) emptyList() else List(n) { i -> shown.hourlyWind.getOrNull(i)?.let { cell("$it km/h", ink, bold = true, small = true) } },
            gusts = if (shown == null) emptyList() else List(n) { i ->
                shown.hourlyGusts.getOrNull(i)?.let {
                    val strong = WindGuide.isStrongGust(it)
                    cell("$it km/h", if (strong) onPrimary else primary, bold = strong, small = true, fill = primary.takeIf { strong })
                }
            }
        )
    }
    val height = with(density) { rows.textHeight.toDp() } + BAR_ROOM + 4.dp + if (rows.arrows.isEmpty()) 0.dp else ARROW
    Spacer(
        Modifier.fillMaxWidth().height(height).drawWithCache {
            val gap = GAP.toPx()
            val column = (size.width - gap * (scores.size - 1)) / scores.size
            val bars = scores.mapIndexed { i, v -> barPath(i * (column + gap), column, v, inset = if (i == best) 2.dp.toPx() else 0f, BAR_ROOM.toPx(), 3.dp.toPx(), 2.dp.toPx()) }
            val ring = best?.let { barPath(it * (column + gap), column, scores[it], 0.75.dp.toPx(), BAR_ROOM.toPx(), 3.dp.toPx(), 2.dp.toPx()) }
            onDrawBehind {
                bars.forEachIndexed { i, path -> drawPath(path, scoreColor(scores[i])) }
                ring?.let { drawPath(it, ink, style = Stroke(1.5.dp.toPx())) }
                var y = (BAR_ROOM + 4.dp).toPx()
                fun row(cells: List<Cell?>) {
                    cells.forEachIndexed { i, c -> c?.let { drawCell(it, i * (column + gap), column, y) } }
                    y += cells.maxOfOrNull { it?.text?.size?.height ?: 0 } ?: 0
                }
                row(rows.hours)
                row(rows.rain)
                rows.arrows.forEachIndexed { i, turn -> turn?.let { drawArrow(Offset(i * (column + gap) + column / 2, y + ARROW.toPx() / 2), it, soft) } }
                if (rows.arrows.isNotEmpty()) y += ARROW.toPx()
                row(rows.wind)
                row(rows.gusts)
            }
        }
    )
}

private class StripRows(val hours: List<Cell>, val rain: List<Cell?>, val arrows: List<Float?>, val wind: List<Cell?>, val gusts: List<Cell?>) {
    val textHeight: Int = listOf(hours, rain, wind, gusts).sumOf { row -> row.maxOfOrNull { it?.text?.size?.height ?: 0 } ?: 0 }
}

private fun barPath(x: Float, width: Float, score: Int, inset: Float, room: Float, top: Float, bottom: Float): Path {
    val tall = (room * score.coerceAtLeast(12) / 100f)
    val up = CornerRadius(top)
    val down = CornerRadius(bottom)
    return Path().apply { addRoundRect(RoundRect(x + inset, room - tall + inset, x + width - inset, room - inset, up, up, down, down)) }
}

/** Centrado en su columna; si no cabe (móvil estrecho), más pequeño. */
private fun DrawScope.drawCell(cell: Cell, x: Float, column: Float, y: Float) {
    val w = cell.text.size.width.toFloat()
    val h = cell.text.size.height.toFloat()
    val fit = (column / w).coerceAtMost(1f)
    withTransform({
        translate(x + (column - w * fit) / 2, y + h * (1 - fit) / 2)
        scale(fit, fit, Offset.Zero)
    }) {
        cell.fill?.let { drawRoundRect(it, Offset(-1.dp.toPx(), 0f), Size(w + 2.dp.toPx(), h), CornerRadius(3.dp.toPx())) }
        drawText(cell.text)
    }
}

/** La misma flecha que `WindArrow`, mirando al este antes de girar. */
private fun DrawScope.drawArrow(center: Offset, turn: Float, color: Color) = rotate(turn, center) {
    val w = ARROW.toPx()
    val tip = Offset(center.x + w * 0.42f, center.y)
    val stroke = w * 0.13f
    drawLine(color, Offset(center.x - w * 0.42f, center.y), tip, stroke, StrokeCap.Round)
    drawLine(color, Offset(center.x + w * 0.08f, center.y - w * 0.3f), tip, stroke, StrokeCap.Round)
    drawLine(color, Offset(center.x + w * 0.08f, center.y + w * 0.3f), tip, stroke, StrokeCap.Round)
}
