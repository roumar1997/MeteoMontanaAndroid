package com.meteomontana.android.ui

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R

// Conmutador TIEMPO / RADAR de la primera pestaña.


/**
 * Conmutador TIEMPO ⇄ RADAR de la primera pestaña (segmented estilo Cumbre:
 * cápsula con borde Rule, segmento activo Terra).
 */
@Composable
internal fun WeatherRadarToggle(
    showRadar: Boolean,
    onSelect: (radar: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape)
        ) {
            @Composable
            fun segment(label: String, active: Boolean, onClick: () -> Unit) {
                Text(
                    label,
                    style = com.meteomontana.android.ui.theme.EyebrowTextStyle,
                    color = if (active) androidx.compose.ui.graphics.Color.White
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(androidx.compose.foundation.shape.CircleShape).background(
                            if (active) MaterialTheme.colorScheme.primary
                            else androidx.compose.ui.graphics.Color.Transparent
                        )
                        .clickable(onClick = onClick)
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                )
            }
            segment(
                androidx.compose.ui.res.stringResource(
                    com.meteomontana.android.R.string.weather_toggle_weather),
                !showRadar
            ) { onSelect(false) }
            segment(
                androidx.compose.ui.res.stringResource(
                    com.meteomontana.android.R.string.weather_toggle_radar),
                showRadar
            ) { onSelect(true) }
        }
    }
}
