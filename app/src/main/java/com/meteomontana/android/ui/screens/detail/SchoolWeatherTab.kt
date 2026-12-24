package com.meteomontana.android.ui.screens.detail

import com.meteomontana.android.ui.components.NextDayRow
import com.meteomontana.android.ui.components.TodayStage
import com.meteomontana.android.ui.components.WhyThisIndex
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.MountainBulletin
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** Pestaña TIEMPO: hoy hora a hora, de qué sale la nota y los próximos días (tocar uno abre su detalle). */
@Composable
internal fun SchoolWeatherTab(forecast: Forecast, bulletin: MountainBulletin?, onDayClick: (Int) -> Unit) {
    val side = Modifier.padding(horizontal = Floating.Side)
    SchoolTodayCard(forecast, emptyList(), TodayStage.HOURS, side.padding(top = 2.dp).guideTarget("detail_weather.heat"))
    Box(side.fillMaxWidth().floatingCard().guideTarget("detail_weather.now")) {
        WhyThisIndex(forecast.current, Modifier.padding(horizontal = 14.dp), titleSize = 18, titleFamily = Serif)
    }
    if (bulletin != null) MountainBulletinCard(bulletin, side)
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
