package com.meteomontana.android.ui.screens.day

import com.meteomontana.android.util.AppText
import com.meteomontana.android.domain.util.oneDecimal
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.DayForecast
import com.meteomontana.android.domain.util.DayHours
import com.meteomontana.android.domain.util.hourOfDay
import com.meteomontana.android.ui.components.HelpIcon
import com.meteomontana.android.ui.components.ScoreRing
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.util.CalendarLabels
import com.meteomontana.android.util.CatalogLabels
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

/** Un día hora a hora, con los otros días arriba para saltar entre ellos. */
@Composable
fun DayDetailScreen(onBack: () -> Unit, viewModel: DayDetailViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title = (state as? DayDetailUiState.Loaded)?.place ?: stringResource(if (state is DayDetailUiState.Loaded) R.string.rt_here else R.string.weather_title)
    FloatingPage(title, onBack, actions = { HelpIcon("weather") }) {
        when (val s = state) {
            DayDetailUiState.Loading -> Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() }
            is DayDetailUiState.Error -> PageCard {
                Text(s.message, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontSize = 14.sp))
                FloatingPill(stringResource(R.string.common_retry), viewModel::load, active = true)
            }
            is DayDetailUiState.Loaded -> DayBody(s, viewModel::choose)
        }
    }
}

@Composable
private fun DayBody(s: DayDetailUiState.Loaded, onDay: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var flashed by remember(s.index) { mutableStateOf<Int?>(null) }
    val rows = remember(s.index) { List(HOURS) { BringIntoViewRequester() } }
    DayStrip(s.days, s.index, onDay)
    DayCard(s) { hour ->
        flashed = hour
        rows.getOrNull(hour)?.let { row -> scope.launch { row.bringIntoView() } }
    }
    if (s.view.hours.isNotEmpty()) HourTable(s.view, s.forecast.lat, s.forecast.lon, rows, flashed)
}

private const val HOURS = 24

/** Los días de la semana con su nota; el que se mira, en blanco. */
@Composable
private fun DayStrip(days: List<DayForecast>, index: Int, onDay: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    val shape = RoundedCornerShape(14.dp)
    days.forEachIndexed { i, day ->
        val base = Modifier.weight(1f).then(if (i == index) Modifier.floatingCard(shape) else Modifier.clip(shape))
        Column(
            base.selectable(i == index, role = Role.Tab) { onDay(i) }.heightIn(min = 56.dp).padding(horizontal = 2.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            FitText(shortDay(day.date, i), MaterialTheme.colorScheme.onSurfaceVariant, TextStyle(fontFamily = Sans, fontSize = 11.5.sp, platformStyle = NoFontPadding))
            ScoreTag(day.avgScore, Modifier.size(width = 34.dp, height = 27.dp))
        }
    }
}

@Composable
internal fun ScoreTag(score: Int, modifier: Modifier = Modifier) = Box(modifier.clip(RoundedCornerShape(8.dp)).background(scoreColor(score)), Alignment.Center) {
    Text("$score", color = Color.White, maxLines = 1, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 13.sp, platformStyle = NoFontPadding))
}

@Composable
private fun DayCard(s: DayDetailUiState.Loaded, onHour: (Int) -> Unit) = PageCard {
    val day = s.view.day
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ScoreRing(day.avgScore, diameter = 50.dp)
        Column(Modifier.weight(1f)) {
            Text(longDay(day.date, s.index), color = MaterialTheme.colorScheme.onBackground,
                style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp, platformStyle = NoFontPadding))
            val word = CatalogLabels.scoreLabel(day.avgScore)
            Text("$word · ${day.tempMax.roundToInt()}° / ${day.tempMin.roundToInt()}° · ${rainText(day.precipitationTotal)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp, platformStyle = NoFontPadding))
        }
    }
    if (s.view.hours.isEmpty()) {
        Text(stringResource(R.string.rt_no_hours), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp))
        return@PageCard
    }
    HourBars(s.view, onHour)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(CumbreIcons.Clock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        val best = s.view.best
        Text(
            if (best == null) stringResource(R.string.rt_no_good_hour) else stringResource(R.string.rt_best_hours, best.from, best.to + 1),
            color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
        )
    }
}

private val BARS = 72.dp

/** La nota de cada hora en barras: tocar una lleva a su fila. */
@Composable
private fun HourBars(view: DayView, onHour: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    view.hours.forEach { h ->
        val label = stringResource(R.string.rt_hour_bar, h.hourOfDay, h.score)
        Column(
            Modifier.weight(1f).clickable(role = Role.Button) { onHour(h.hourOfDay) }.semantics { contentDescription = label }
                .alpha(if (DayHours.isPast(h, view.now)) PAST else 1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.height(BARS), Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().height((BARS * (h.score / 100f)).coerceAtLeast(4.dp)).clip(RoundedCornerShape(4.dp)).background(scoreColor(h.score)))
            }
            Text(
                if (h.hourOfDay % 3 == 0) "${h.hourOfDay}" else "", Modifier.padding(top = 3.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
                style = TextStyle(fontFamily = Sans, fontSize = 9.5.sp, platformStyle = NoFontPadding)
            )
        }
    }
}

internal const val PAST = 0.4f

/** «Vie 25», o «Hoy». */
@Composable
private fun shortDay(date: String, index: Int): String =
    if (index == 0) stringResource(R.string.fl_today)
    else LocalDate.parse(date.take(DATE)).let { "${CalendarLabels.daysShortMonFirst()[it.dayOfWeek.value - 1].capitalised()} ${it.dayOfMonth}" }

/** «Hoy», «Mañana» o «Viernes 25». */
@Composable
private fun longDay(date: String, index: Int): String = when (index) {
    0 -> stringResource(R.string.fl_today)
    1 -> stringResource(R.string.w_tomorrow)
    else -> LocalDate.parse(date.take(DATE)).let { "${CalendarLabels.daysLongMonFirst()[it.dayOfWeek.value - 1].capitalised()} ${it.dayOfMonth}" }
}

private const val DATE = 10

private fun String.capitalised() = lowercase().replaceFirstChar { it.uppercase() }

internal fun rainText(mm: Double): String = if (mm < 0.05) "0 mm" else "${oneDecimal(mm, AppText.lang())} mm"

