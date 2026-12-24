package com.meteomontana.android.ui.screens.gyms

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.BoardKind

internal fun parseHex(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFF9AA0A6))

/** Color de fondo de cada tablero, el de verdad: Kilter negro, Moonboard amarillo, Tension madera. */
internal fun boardBase(b: BoardKind): Color = when (b) {
    BoardKind.KILTER -> Color(0xFF17171A)
    BoardKind.TENSION -> Color(0xFFD2A56C)
    BoardKind.MOONBOARD -> Color(0xFFF1BE18)
    BoardKind.SYSTEM -> Color(0xFF3E8E6B)
}

/** El color que se lee encima de cada tablero. */
internal fun boardInk(b: BoardKind): Color = if (b == BoardKind.KILTER || b == BoardKind.SYSTEM) Color.White else Color(0xFF1C1C1A)

@Composable
internal fun boardName(b: BoardKind): String = stringResource(
    when (b) {
        BoardKind.KILTER -> R.string.gym_board_kilter
        BoardKind.TENSION -> R.string.gym_board_tension
        BoardKind.MOONBOARD -> R.string.gym_board_moon
        BoardKind.SYSTEM -> R.string.gym_board_system
    }
)

/** El tablero en pequeño, para una fila. */
@Composable
internal fun BoardLogo(b: BoardKind, side: Dp = 42.dp) = Box(Modifier.size(side).clip(RoundedCornerShape(11.dp)).background(boardBase(b))) { BoardFace(b, Modifier.fillMaxSize()) }

/** Las presas de cada tablero dibujadas: la rejilla de siempre y unas pocas encendidas. */
@Composable
internal fun BoardFace(b: BoardKind, modifier: Modifier = Modifier) = Canvas(modifier) {
    when (b) {
        BoardKind.KILTER -> { holds(19.dp, 19.dp, 2.6.dp, Color(0xFF4A4A50)); lit(19.dp, 19.dp, 4.5.dp, KilterLit) }
        BoardKind.MOONBOARD -> { holds(25.dp, 21.dp, 4.2.dp, Color(0xFF2B2B28)); lit(25.dp, 21.dp, 5.5.dp, MoonLit) }
        BoardKind.TENSION -> {
            val step = 34.dp.toPx()
            generateSequence(step) { it + step }.takeWhile { it < size.width }.forEach { x -> drawLine(Color(0x40805A2E), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()) }
            holds(34.dp, 25.dp, 5.dp, Color(0xFF5B3517), stagger = true)
        }
        BoardKind.SYSTEM -> holds(24.dp, 24.dp, 4.dp, Color.White.copy(alpha = 0.35f))
    }
}

/** Presas en rejilla; con [stagger], una fila sí y otra no van corridas. */
private fun DrawScope.holds(dx: Dp, dy: Dp, radius: Dp, color: Color, stagger: Boolean = false) {
    var row = 0
    var y = dy.toPx() / 2
    while (y < size.height) {
        var x = dx.toPx() / 2 + if (stagger && row % 2 == 1) dx.toPx() / 2 else 0f
        while (x < size.width) { drawCircle(color, radius.toPx(), Offset(x, y)); x += dx.toPx() }
        y += dy.toPx()
        row++
    }
}

/** Las encendidas: columna y fila de la rejilla (se repiten a lo ancho) y su color. */
private fun DrawScope.lit(dx: Dp, dy: Dp, radius: Dp, spots: List<Triple<Int, Int, Color>>) = spots.forEach { (col, row, color) ->
    val at = Offset(dx.toPx() * (col + 0.5f), dy.toPx() * (row + 0.5f))
    if (at.x < size.width && at.y < size.height) drawCircle(color, radius.toPx(), at)
}

private val KilterLit = listOf(
    Triple(1, 0, Color(0xFF3DDC84)), Triple(8, 4, Color(0xFF3DDC84)), Triple(10, 2, Color(0xFF38B6FF)),
    Triple(12, 3, Color(0xFFFF5CC8)), Triple(14, 1, Color(0xFF38B6FF)), Triple(16, 0, Color(0xFFFFA63D))
)
private val MoonLit = listOf(Triple(0, 1, Color(0xFF2E7D32)), Triple(8, 3, Color(0xFF2E7D32)), Triple(10, 1, Color(0xFF1565C0)), Triple(12, 0, Color(0xFFC62828)))
