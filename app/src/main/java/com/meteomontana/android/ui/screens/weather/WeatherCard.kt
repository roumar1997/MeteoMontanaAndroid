package com.meteomontana.android.ui.screens.weather

import com.meteomontana.android.util.AppText
import com.meteomontana.android.domain.util.oneDecimal
import com.meteomontana.android.ui.theme.scoreInk
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.DayForecast
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.util.GOOD_SCORE
import com.meteomontana.android.ui.components.HourlyScoreGrid
import com.meteomontana.android.ui.components.NextDayRow
import com.meteomontana.android.ui.components.StageArrows
import com.meteomontana.android.ui.components.StageGrip
import com.meteomontana.android.ui.components.TodayStage
import com.meteomontana.android.ui.components.WhyThisIndex
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.stageGestures
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import kotlin.math.roundToInt

private const val DAYS = 7
private val SIDE = 14.dp

/** Lo que se puede hacer desde la tarjeta del tiempo. */
internal class WeatherCardActions(
    val onStage: (TodayStage) -> Unit,
    val onDay: (Int) -> Unit,
    val onOpenSchool: (() -> Unit)?,
    val onRetry: () -> Unit,
    val onAskPermission: () -> Unit
)

/** El tiempo del sitio elegido, sobre el mapa: plegada, con las horas o entera. No pasa de [maxHeight]. */
@Composable
internal fun WeatherCard(state: WeatherUiState, stage: TodayStage, maxHeight: Dp, actions: WeatherCardActions, modifier: Modifier = Modifier) {
    val title = state.place?.name ?: stringResource(R.string.rt_here)
    val forecast = state.forecast
    Column(modifier.fillMaxWidth().heightIn(max = maxHeight).floatingCard()) {
        if (forecast == null) {
            Pending(title, state.problem, actions)
        } else {
            Column(Modifier.stageGestures(stage, actions.onStage)) {
                StageGrip(Modifier.align(Alignment.CenterHorizontally))
                Verdict(title, forecast.current, stage, actions.onStage)
            }
            AnimatedVisibility(stage != TodayStage.FOLDED) {
                val scroll = rememberScrollState()
                LaunchedEffect(state.place?.id) { scroll.scrollTo(0) }
                // En pantallas bajas o con letra grande se desliza todo; si cabe, las horas se quedan quietas.
                val pinned = maxHeight > PIN_HOURS_FROM
                Column(if (pinned) Modifier else Modifier.verticalScroll(scroll)) {
                    Hours(forecast, actions)
                    AnimatedVisibility(stage == TodayStage.FULL) {
                        Details(forecast, actions, if (pinned) scroll else null)
                    }
                    actions.onOpenSchool?.takeIf { stage == TodayStage.HOURS || !pinned }?.let { OpenSchool(it) }
                }
            }
        }
    }
}

private val PIN_HOURS_FROM = 460.dp

/** «88/100 · Donde estás · Sí, se escala · roca seca · 11°». */
@Composable
private fun Verdict(title: String, current: Current, stage: TodayStage, onStage: (TodayStage) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(start = SIDE, end = 10.dp, top = 6.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text("${current.score}", color = scoreInk(current.score), style = big(23))
        Text("/100", Modifier.padding(start = 1.dp, bottom = 3.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = TextStyle(fontFamily = Mono, fontSize = 9.sp, platformStyle = NoFontPadding))
    }
    Column(Modifier.weight(1f)) {
        Text(title, color = MaterialTheme.colorScheme.onBackground, style = big(17), maxLines = 2)
        val verdict = stringResource(if (current.score >= GOOD_SCORE) R.string.rt_climb_yes else R.string.rt_climb_no)
        val rock = stringResource(if (current.dryRock) R.string.rt_rock_dry else R.string.rt_rock_wet)
        Text("$verdict · $rock", color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp, platformStyle = NoFontPadding))
    }
    Text("${current.temperature.roundToInt()}°", color = MaterialTheme.colorScheme.onBackground, style = big(23))
    StageArrows(stage, onStage)
}

@Composable
private fun Hours(forecast: Forecast, actions: WeatherCardActions) = Column {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Box(Modifier.padding(vertical = 8.dp)) { HourlyScoreGrid(forecast, compact = true) }
    Row(
        Modifier.padding(horizontal = SIDE).padding(bottom = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface)
            .clickable(role = Role.Button) { actions.onDay(0) }.heightIn(min = 42.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(CumbreIcons.Clock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
        Text(stringResource(R.string.rt_all_hours), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = strong(13.5f))
        Icon(CumbreIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

/** Lo que falta por saber: los datos de ahora, los próximos días y de qué sale la nota. */
@Composable
private fun ColumnScope.Details(forecast: Forecast, actions: WeatherCardActions, scroll: ScrollState?) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Column((if (scroll != null) Modifier.verticalScroll(scroll) else Modifier).padding(horizontal = SIDE).padding(top = 12.dp)) {
        NowGrid(forecast.current)
        Text(stringResource(R.string.fl_next_days), Modifier.padding(start = 4.dp, top = 14.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.onBackground, style = strong(14f))
        NextDays(forecast.days.take(DAYS), actions.onDay)
        WhyThisIndex(forecast.current)
        actions.onOpenSchool?.takeIf { scroll != null }?.let { OpenSchool(it) }
    }
}

@Composable
private fun NextDays(days: List<DayForecast>, onDay: (Int) -> Unit) =
    Column(Modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface)) {
        days.forEachIndexed { i, day ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            NextDayRow(day, isToday = i == 0) { onDay(i) }
        }
    }

/** Los ocho datos de ahora; los usa también la pestaña Tiempo de una escuela. */
@Composable
internal fun NowGrid(c: Current, background: Color = MaterialTheme.colorScheme.surface) {
    val mm = { value: Double -> "${oneDecimal(value, AppText.lang())} mm" }
    val cells = listOf(
        stringResource(R.string.rt_humidity) to "${c.humidity.roundToInt()} %",
        stringResource(R.string.rt_wind) to "${c.windSpeed.roundToInt()} km/h",
        stringResource(R.string.rt_rain_24) to mm(c.precip24h),
        stringResource(R.string.rt_clouds) to "${c.cloudCover} %",
        stringResource(R.string.rt_rain_72) to mm(c.precip72h),
        stringResource(R.string.rt_dew) to (c.dewPoint?.let { "${it.roundToInt()}°" } ?: "—"),
        stringResource(R.string.rt_rain_chance) to "${c.precipitationProbability} %",
        stringResource(R.string.rt_rock) to stringResource(if (c.dryRock) R.string.rt_dry else R.string.rt_wet)
    )
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(background).padding(vertical = 6.dp)) {
        cells.chunked(4).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min)) {
                row.forEachIndexed { i, (label, value) ->
                    if (i > 0) VerticalDivider(Modifier.fillMaxHeight(), color = MaterialTheme.colorScheme.outline)
                    Column(Modifier.weight(1f).padding(horizontal = 3.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(value, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center, style = strong(14f))
                        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = TextStyle(fontFamily = Sans, fontSize = 11.5.sp, platformStyle = NoFontPadding))
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenSchool(onClick: () -> Unit) = Column {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 46.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(CumbreIcons.Mountain, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.rt_open_school), color = MaterialTheme.colorScheme.primary, style = strong(14f))
    }
}

/** Sin previsión: o viene de camino, o se dice qué pasa y cómo arreglarlo. */
@Composable
private fun Pending(title: String, problem: WeatherProblem?, actions: WeatherCardActions) = Column(
    Modifier.fillMaxWidth().padding(SIDE), verticalArrangement = Arrangement.spacedBy(10.dp)
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = big(17))
        if (problem == null) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    }
    val message = when (problem) {
        null -> stringResource(R.string.rt_loading)
        WeatherProblem.NoPermission -> stringResource(R.string.rt_need_location)
        WeatherProblem.NoFix -> stringResource(R.string.rt_no_fix)
        is WeatherProblem.Failed -> problem.message
    }
    Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 19.sp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (problem) {
            null -> Unit
            WeatherProblem.NoPermission -> FloatingPill(stringResource(R.string.rt_give_permission), actions.onAskPermission, active = true)
            else -> FloatingPill(stringResource(R.string.common_retry), actions.onRetry, active = true)
        }
        if (problem != null) actions.onOpenSchool?.let { FloatingPill(stringResource(R.string.rt_open_school), it) }
    }
}

private fun big(size: Int) = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = size.sp, platformStyle = NoFontPadding)

private fun strong(size: Float) = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = size.sp, platformStyle = NoFontPadding)
