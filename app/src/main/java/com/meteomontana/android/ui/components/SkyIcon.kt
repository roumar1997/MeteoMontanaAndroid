package com.meteomontana.android.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/** Hasta aquí el código dice «despejado o casi»: de día hay sol y de noche, luna. */
private const val CLEAR_SKY_CODES = 3

/** El cielo de una hora: de noche y despejado, la luna. Lo comparten la tira de horas y la tabla del día. */
@Composable
internal fun SkyIcon(code: Int, night: Boolean, size: Dp, clearTint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    if (night && code <= CLEAR_SKY_CODES) Icon(Icons.Outlined.DarkMode, null, tint = muted, modifier = Modifier.size(size))
    else WmoWeatherIcon(code, size = size, tint = if (code <= CLEAR_SKY_CODES) clearTint else muted)
}
