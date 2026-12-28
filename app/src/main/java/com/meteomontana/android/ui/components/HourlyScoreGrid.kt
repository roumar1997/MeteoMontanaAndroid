package com.meteomontana.android.ui.components

import com.meteomontana.android.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import com.meteomontana.android.util.AppText
import com.meteomontana.android.domain.util.oneDecimal
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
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
 * Mismas medidas que `HoursGrid` de iOS. La misma tabla que la tarjeta de la lista.
 */
@Composable
fun HourlyScoreGrid(
    forecast: Forecast,
    modifier: Modifier = Modifier,
    hoursAhead: Int = 16
) {
    val take = forecast.hours.fromNow(hoursAhead)
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Si alguna hora trae lluvia, todas le guardan el hueco: así flechas y viento quedan a la misma altura.
        val anyRain = take.any { it.precipitation > 0 }
        items(take) { h -> HourCell(h, anyRain, night = Daylight.isNight(h.time, forecast.lat, forecast.lon)) }
    }
}

@Composable
private fun HourCell(h: HourForecast, anyRain: Boolean, night: Boolean) {
    val ink2 = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.widthIn(min = 50.dp).width(IntrinsicSize.Max),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        MonoText(stringResource(R.string.rt_hour_label, h.time.substring(11, 13)), 11.sp, ink2)
        SkyIcon(h.weatherCode, night, 18.dp)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 28.dp)
                .clip(RoundedCornerShape(8.dp)).background(scoreColor(h.score)),
            contentAlignment = Alignment.Center
        ) { MonoText(h.score.toString(), 13.sp, Color.White, bold = true) }
        MonoText("${h.temperature.roundToInt()}°", 11.sp, ink2)
        if (h.precipitation > 0) {
            MonoText("${oneDecimal(h.precipitation, AppText.lang())} mm", 10.sp, Rain, bold = true)
        } else if (anyRain) {
            MonoText(" ", 10.sp, ink2)
        }
        WindArrow(h.windDirection, 13.dp, ink2)
        // Con aire a los lados: con la letra del móvil grande, los km/h de una hora se pegaban a los de la siguiente.
        Column(Modifier.padding(horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            MonoText("${h.windSpeed.roundToInt()} km/h", 11.sp, MaterialTheme.colorScheme.onSurface)
            h.windGust?.roundToInt()?.let { GustText(it, "$it km/h", 11.sp) }
        }
    }
}

@Composable
private fun MonoText(text: String, size: TextUnit, color: Color, bold: Boolean = false) {
    Text(text, fontFamily = Mono, fontSize = size, color = color, maxLines = 1,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
}
