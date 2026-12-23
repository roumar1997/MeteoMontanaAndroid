package com.meteomontana.android.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.DayForecast
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.util.CalendarLabels
import java.time.LocalDate

/** Pestaña TIEMPO: hoy hora a hora, de qué sale la nota y los próximos días (tocar uno abre su detalle). */
@Composable
internal fun SchoolWeatherTab(forecast: Forecast, onDayClick: (Int) -> Unit) {
    val side = Modifier.padding(horizontal = Floating.Side)
    SchoolTodayCard(forecast, emptyList(), TodayStage.HOURS, side.padding(top = 2.dp).guideTarget("detail_weather.heat"))
    Box(side.fillMaxWidth().floatingCard().guideTarget("detail_weather.now")) {
        WhyThisIndex(forecast.current, Modifier.padding(horizontal = 14.dp), titleSize = 18, titleFamily = Serif)
    }
    Column(side.guideTarget("detail_weather.days")) {
        Text(stringResource(R.string.fl_next_days), Modifier.padding(start = 4.dp, top = 6.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.onBackground,
            style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp))
        Column(Modifier.floatingCard()) {
            forecast.days.take(DAYS).forEachIndexed { i, day ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                NextDayRow(day, isToday = i == 0) { onDayClick(i) }
            }
        }
    }
}

private const val DAYS = 7

@Composable
private fun NextDayRow(day: DayForecast, isToday: Boolean, onClick: () -> Unit) {
    val date = LocalDate.parse(day.date)
    val name = if (isToday) stringResource(R.string.fl_today)
    else CalendarLabels.daysShortMonFirst()[date.dayOfWeek.value - 1].lowercase().replaceFirstChar { it.uppercase() } + " ${date.dayOfMonth}"
    val rain = if (day.precipitationTotal < 0.05) "0 mm" else "%.1f mm".format(day.precipitationTotal)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).defaultMinSize(minHeight = 44.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.clip(RoundedCornerShape(7.dp)).background(scoreColor(day.avgScore)).defaultMinSize(minWidth = 34.dp).padding(horizontal = 6.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
            Text("${day.avgScore}", color = Color.White, style = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 13.sp, platformStyle = NoFontPadding))
        }
        Text(name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.5.sp))
        Text("${Math.round(day.tempMax)}° / ${Math.round(day.tempMin)}° · $rain", color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp))
    }
}
