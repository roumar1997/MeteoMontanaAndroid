package com.meteomontana.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.meteomontana.android.ui.theme.terraFillColor

/** Barra fina con el tirador redondo, como la del iPhone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlimSlider(value: Float, onValueChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val fill = if (enabled) terraFillColor() else MaterialTheme.colorScheme.outline
    Slider(
        value = value, onValueChange = onValueChange, valueRange = range, enabled = enabled, modifier = modifier,
        thumb = { Box(Modifier.size(20.dp).clip(CircleShape).background(fill)) },
        track = {
            val done = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline), Alignment.CenterStart) {
                Box(Modifier.fillMaxWidth(done).height(5.dp).background(fill))
            }
        }
    )
}
