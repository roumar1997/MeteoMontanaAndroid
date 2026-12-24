package com.meteomontana.android.ui.screens.gyms

import androidx.compose.foundation.Image
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.BoardKind

internal fun parseHex(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFF9AA0A6))

/** La pared de verdad de cada tablero, hecha en 3D (docs/tableros): Kilter negra con aros de luz, Moonboard amarilla y Tension gris con madera. */
private fun boardPhoto(b: BoardKind): Int = when (b) {
    BoardKind.KILTER -> R.drawable.board_kilter
    BoardKind.TENSION -> R.drawable.board_tension
    BoardKind.MOONBOARD -> R.drawable.board_moon
    BoardKind.SYSTEM -> R.drawable.board_system
}

@Composable
internal fun boardName(b: BoardKind): String = stringResource(
    when (b) {
        BoardKind.KILTER -> R.string.gym_board_kilter
        BoardKind.TENSION -> R.string.gym_board_tension
        BoardKind.MOONBOARD -> R.string.gym_board_moon
        BoardKind.SYSTEM -> R.string.gym_board_system
    }
)

/** El tablero en pequeño, para una fila: solo un trozo, que se distingan las presas. */
@Composable
internal fun BoardLogo(b: BoardKind, side: Dp = 42.dp) = Box(Modifier.size(side).clip(RoundedCornerShape(11.dp))) {
    BoardFace(b, Modifier.fillMaxSize().scale(LOGO_ZOOM))
}

/** La pared del tablero, llenando el hueco. */
@Composable
internal fun BoardFace(b: BoardKind, modifier: Modifier = Modifier) = Image(painterResource(boardPhoto(b)), null, modifier, contentScale = ContentScale.Crop)

private const val LOGO_ZOOM = 1.7f
