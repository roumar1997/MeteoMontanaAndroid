package com.meteomontana.android.ui.components

import com.meteomontana.android.domain.util.localDecimals
import com.meteomontana.android.util.AppText
import com.meteomontana.android.domain.util.oneDecimal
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.DayForecast
import com.meteomontana.android.domain.model.ScoreFactor
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.util.CalendarLabels
import com.meteomontana.android.util.ForecastText
import java.time.LocalDate

/** De qué sale la nota: cada factor con su valor y si ayuda. */
@Composable
internal fun WhyThisIndex(current: Current, modifier: Modifier = Modifier, titleSize: Int = 14, titleFamily: androidx.compose.ui.text.font.FontFamily = Sans) {
    Column(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) {
        Text(stringResource(R.string.fl_why_index), color = MaterialTheme.colorScheme.onBackground,
            style = TextStyle(fontFamily = titleFamily, fontWeight = FontWeight.Bold, fontSize = titleSize.sp, platformStyle = NoFontPadding))
        val note = current.drying?.message ?: stringResource(if (current.dryRock) R.string.forecast_body_v3_lista_para_escalar else R.string.forecast_body_v3_mejor_esperar_a_que_seque)
        Text(note, Modifier.padding(top = 4.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp))
        current.factors.forEach { FactorLine(it) }
    }
}

@Composable
private fun FactorLine(factor: ScoreFactor) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        val style = TextStyle(fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 18.sp)
        Text(ForecastText.factorName(factor.name).lowercase().replaceFirstChar { it.uppercase() }, Modifier.weight(0.42f), color = MaterialTheme.colorScheme.onBackground, style = style)
        Text(
            localDecimals(ForecastText.factorDisplay(factor.display), AppText.lang()) + if (factor.passes) " ✓" else " ✕", Modifier.weight(0.58f), textAlign = TextAlign.End, style = style,
            color = if (factor.passes) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
        )
    }
}

/** Un día de los próximos: nota, nombre, máxima y mínima, y lluvia. */
@Composable
internal fun NextDayRow(day: DayForecast, isToday: Boolean, onClick: () -> Unit) {
    val date = LocalDate.parse(day.date)
    val name = if (isToday) stringResource(R.string.fl_today)
    else CalendarLabels.daysShortMonFirst()[date.dayOfWeek.value - 1].lowercase().replaceFirstChar { it.uppercase() } + " ${date.dayOfMonth}"
    val rain = if (day.precipitationTotal < 0.05) "0 mm" else "${oneDecimal(day.precipitationTotal, AppText.lang())} mm"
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
