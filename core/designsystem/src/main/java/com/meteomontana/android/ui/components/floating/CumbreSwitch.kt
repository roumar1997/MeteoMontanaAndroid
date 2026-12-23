package com.meteomontana.android.ui.components.floating

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.meteomontana.android.ui.theme.terraFillColor

/** El interruptor de la app: terracota encendido, gris apagado. Con [onChange] nulo lo mueve la fila que lo lleva. */
@Composable
fun CumbreSwitch(on: Boolean, onChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) = Switch(
    checked = on, onCheckedChange = onChange, modifier = modifier, enabled = enabled,
    colors = SwitchDefaults.colors(
        checkedTrackColor = terraFillColor(), checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent,
        uncheckedTrackColor = MaterialTheme.colorScheme.outline, uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent
    )
)
