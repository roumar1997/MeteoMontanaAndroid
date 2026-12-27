package com.meteomontana.android.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.SchoolScore
import com.meteomontana.android.domain.util.WindGuide
import com.meteomontana.android.domain.util.oneDecimal
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.util.AppText

// Las próximas horas de la tarjeta de una escuela: hora, nota, lluvia, flecha, viento y rachas; se desliza. Gemelo de
// `HourStripCanvas.swift`. Todo en UN dibujo: con una vista por dato eran unas cincuenta por tarjeta, y la lista iba a tirones.

private val COLUMN = 50.dp
private val GAP = 4.dp
private val SCORE = 28.dp
private val ROW_GAP = 3.dp
private val ARROW = 13.dp

private class Cell(val text: TextLayoutResult)

@Composable
internal fun HourStrip(scores: List<Int>, hours: List<Int>, wind: SchoolScore?) {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val ink = MaterialTheme.colorScheme.onBackground
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val rain = rainBlue()
    val hourLabel = stringResource(R.string.rt_hour_label)

    val rows = remember(scores, hours, wind, ink, soft, primary, rain, density, hourLabel) {
        fun cell(text: String, color: Color, bold: Boolean = false, size: TextUnit = 11.sp) = Cell(
            measurer.measure(
                text, TextStyle(color = color, fontFamily = Mono, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontSize = size),
                maxLines = 1, softWrap = false
            )
        )
        val n = scores.size
        val shown = wind?.takeIf { it.hourlyWind.isNotEmpty() }
        val anyRain = shown?.hourlyRain?.take(n)?.any { it > 0 } == true
        StripRows(
            hours = List(n) { i -> cell(hourLabel.format("%02d".format(hours[i])), if (i == 0) ink else soft, bold = i == 0) },
            scores = scores.map { cell("$it", Color.White, bold = true, size = 13.sp) },
            rain = if (!anyRain) emptyList() else List(n) { i ->
                shown?.hourlyRain?.getOrNull(i)?.takeIf { it > 0 }?.let { cell("${oneDecimal(it, AppText.lang())} mm", rain, bold = true, size = 10.sp) }
            },
            arrows = if (shown == null) emptyList() else List(n) { i -> shown.hourlyWindDirection.getOrNull(i)?.let { WindGuide.headingDegrees(it) - 90f } },
            wind = if (shown == null) emptyList() else List(n) { i -> shown.hourlyWind.getOrNull(i)?.let { cell("$it km/h", ink) } },
            gusts = if (shown == null) emptyList() else List(n) { i ->
                shown.hourlyGusts.getOrNull(i)?.let { val strong = WindGuide.isStrongGust(it); cell("$it km/h", if (strong) primary else soft, bold = strong) }
            }
        )
    }
    // Con la letra del móvil grande la columna crece con ella; nada se encoge ni se corta.
    val (columnWidth, scoreHeight) = with(density) { maxOf(COLUMN, rows.widest.toDp() + 2.dp) to maxOf(SCORE, rows.scoreHeight.toDp() + 8.dp) }
    val rowGaps = ROW_GAP * rows.gaps
    val height = with(density) { rows.textHeight.toDp() } + scoreHeight + rowGaps + if (rows.arrows.isEmpty()) 0.dp else ARROW
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Spacer(
            Modifier.width(columnWidth * scores.size + GAP * (scores.size - 1)).height(height).drawBehind {
                val gap = GAP.toPx()
                val column = columnWidth.toPx()
                val rowGap = ROW_GAP.toPx()
                var y = 0f
                fun row(cells: List<Cell?>) {
                    if (cells.isEmpty()) return
                    cells.forEachIndexed { i, c -> c?.let { drawCell(it, i * (column + gap), column, y) } }
                    y += cells.maxOf { it?.text?.size?.height ?: 0 } + rowGap
                }
                row(rows.hours)
                rows.scores.forEachIndexed { i, c ->
                    val x = i * (column + gap)
                    drawRoundRect(scoreColor(scores[i]), Offset(x, y), Size(column, scoreHeight.toPx()), CornerRadius(8.dp.toPx()))
                    drawCell(c, x, column, y + (scoreHeight.toPx() - c.text.size.height) / 2)
                }
                y += scoreHeight.toPx() + rowGap
                row(rows.rain)
                rows.arrows.forEachIndexed { i, turn -> turn?.let { drawArrow(Offset(i * (column + gap) + column / 2, y + ARROW.toPx() / 2), it, soft) } }
                if (rows.arrows.isNotEmpty()) y += ARROW.toPx() + rowGap
                row(rows.wind)
                row(rows.gusts)
            }
        )
    }
}

private class StripRows(
    val hours: List<Cell>, val scores: List<Cell>, val rain: List<Cell?>, val arrows: List<Float?>, val wind: List<Cell?>, val gusts: List<Cell?>
) {
    private val texts = listOf(hours, rain, wind, gusts).filter { it.isNotEmpty() }
    val textHeight: Int = texts.sumOf { row -> row.maxOf { it?.text?.size?.height ?: 0 } }
    val widest: Int = texts.maxOfOrNull { row -> row.maxOf { it?.text?.size?.width ?: 0 } } ?: 0
    val scoreHeight: Int = scores.maxOfOrNull { it.text.size.height } ?: 0
    /** Huecos entre filas: uno menos que las filas que se pintan. */
    val gaps: Int = texts.size + if (arrows.isEmpty()) 0 else 1
}

/** Centrado en su columna. */
private fun DrawScope.drawCell(cell: Cell, x: Float, column: Float, y: Float) =
    drawText(cell.text, topLeft = Offset(x + (column - cell.text.size.width) / 2, y))

/** La misma flecha que `WindArrow`, mirando al este antes de girar. */
private fun DrawScope.drawArrow(center: Offset, turn: Float, color: Color) = rotate(turn, center) {
    val w = ARROW.toPx()
    val tip = Offset(center.x + w * 0.42f, center.y)
    val stroke = w * 0.13f
    drawLine(color, Offset(center.x - w * 0.42f, center.y), tip, stroke, StrokeCap.Round)
    drawLine(color, Offset(center.x + w * 0.08f, center.y - w * 0.3f), tip, stroke, StrokeCap.Round)
    drawLine(color, Offset(center.x + w * 0.08f, center.y + w * 0.3f), tip, stroke, StrokeCap.Round)
}
