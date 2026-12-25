package com.meteomontana.android.ui.components

import com.meteomontana.android.util.AppText
import com.meteomontana.android.domain.util.oneDecimal
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.HourForecast
import com.meteomontana.android.domain.util.Daylight
import com.meteomontana.android.domain.util.fromNow
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.Rain
import com.meteomontana.android.ui.theme.scoreColor
import kotlin.math.roundToInt

/**
 * «PRÓXIMAS 16 H»: por hora, hora · icono · puntuación · temperatura · lluvia (si la hay) · flecha · viento · rachas.
 * Mismas medidas que `HoursGrid` de iOS; [compact] es la versión apretada de la ficha (caben ~10 horas).
 */
@Composable
fun HourlyScoreGrid(
    forecast: Forecast,
    modifier: Modifier = Modifier,
    hoursAhead: Int = 16,
    compact: Boolean = false
) {
    val take = forecast.hours.fromNow(hoursAhead)
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp)
    ) {
        // Si alguna hora trae lluvia, todas le guardan el hueco: así flechas y viento quedan a la misma altura.
        val anyRain = take.any { it.precipitation > 0 }
        items(take) { h -> HourCell(h, compact, anyRain, night = Daylight.isNight(h.time, forecast.lat, forecast.lon)) }
    }
}

@Composable
private fun HourCell(h: HourForecast, compact: Boolean, anyRain: Boolean, night: Boolean) {
    val ink2 = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp)
    ) {
        MonoText(h.time.substring(11, 13), if (compact) 10.sp else 11.sp, ink2)
        SkyIcon(h.weatherCode, night, if (compact) 16.dp else 22.dp)
        Box(
            Modifier.size(width = if (compact) 28.dp else 30.dp, height = if (compact) 20.dp else 30.dp)
                .clip(RoundedCornerShape(6.dp)).background(scoreColor(h.score)),
            contentAlignment = Alignment.Center
        ) { MonoText(h.score.toString(), 11.sp, Color.White, bold = true) }
        MonoText("${h.temperature.roundToInt()}°", 11.sp, ink2)
        if (h.precipitation > 0) {
            MonoText("${oneDecimal(h.precipitation, AppText.lang())} mm", 9.sp, Rain, bold = true)
        } else if (anyRain || !compact) {
            MonoText(" ", 9.sp, ink2)
        }
        WindArrow(h.windDirection, if (compact) 12.dp else 16.dp, ink2)
        MonoText("${h.windSpeed.roundToInt()} km/h", 9.sp, MaterialTheme.colorScheme.onSurface, bold = true)
        h.windGust?.roundToInt()?.let { GustText(it, "$it km/h", 9.sp) }
    }
}

@Composable
private fun MonoText(text: String, size: TextUnit, color: Color, bold: Boolean = false) {
    Text(text, fontFamily = Mono, fontSize = size, color = color, maxLines = 1,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
}
