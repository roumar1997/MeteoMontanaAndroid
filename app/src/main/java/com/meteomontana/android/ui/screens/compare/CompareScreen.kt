package com.meteomontana.android.ui.screens.compare

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.BestDay
import com.meteomontana.android.domain.usecase.weather.ComparedSchool
import com.meteomontana.android.domain.usecase.weather.SchoolComparison
import com.meteomontana.android.ui.components.ScoreRing
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.screens.profile.DiaryNotice
import com.meteomontana.android.ui.screens.profile.MenuCard
import com.meteomontana.android.ui.screens.profile.MenuChevron
import com.meteomontana.android.ui.screens.profile.MenuLine
import com.meteomontana.android.ui.screens.profile.TwoLines
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.util.CalendarLabels
import com.meteomontana.android.util.CatalogLabels
import java.time.LocalDate
import kotlin.math.roundToInt

/** Dos o tres escuelas lado a lado: cuál está mejor hoy y en qué gana cada una. */
@Composable
internal fun CompareScreen(onBack: () -> Unit, onSchool: (String) -> Unit, vm: CompareViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    FloatingPage(stringResource(R.string.compare_title), onBack) {
        if (state.schools.isEmpty()) {
            DiaryNotice(state.loading, state.error.orEmpty(), vm::load)
            return@FloatingPage
        }
        if (state.missing > 0) PageCard {
            SheetNote(pluralStringResource(R.plurals.cmp_missing, state.missing, state.missing))
            WideButton(stringResource(R.string.common_retry), vm::load, Modifier.fillMaxWidth(), look = WideButtonLook.Soft)
        }
        SchoolComparison.winner(state.schools)?.takeIf { state.schools.size > 1 }?.let { WinnerCard(it) { onSchool(it.id) } }
        PageCard { CompareTable(state.schools, onSchool) }
    }
}

@Composable
private fun WinnerCard(best: ComparedSchool, onClick: () -> Unit) = MenuCard {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        ScoreRing(best.score, wet = !best.dryRock)
        TwoLines(best.name, stringResource(R.string.cmp_best_today), Modifier.weight(1f))
        MenuChevron()
    }
}

private class Metric(val label: Int, val values: List<String>, val best: Set<Int> = emptySet())

@Composable
private fun metricsOf(s: List<ComparedSchool>): List<Metric> {
    val dry = s.indices.filter { s[it].dryRock }.toSet()
    return listOf(
        Metric(R.string.compare_rock, s.map { stringResource(if (it.dryRock) R.string.cmp_dry else R.string.cmp_wet) }, if (dry.size == s.size) emptySet() else dry),
        Metric(R.string.cmp_rock_type, s.map { it.rockType?.let(CatalogLabels::rock) ?: NONE }),
        Metric(R.string.compare_distance, s.map { c -> c.distanceKm?.let { "${it.roundToInt()} km" } ?: NONE }, SchoolComparison.lowest(s.map { it.distanceKm })),
        Metric(R.string.cmp_temperature, s.map { "${it.temperature}°" }),
        Metric(R.string.compare_wind, s.map { "${it.wind} km/h" }, SchoolComparison.lowest(s.map { it.wind.toDouble() })),
        Metric(R.string.compare_humidity, s.map { "${it.humidity} %" }, SchoolComparison.lowest(s.map { it.humidity.toDouble() })),
        Metric(R.string.cmp_rain, s.map { "${it.rainChance} %" }, SchoolComparison.lowest(s.map { it.rainChance.toDouble() })),
        Metric(R.string.cmp_window, s.map { if (it.windowStart != null && it.windowEnd != null) "${it.windowStart}–${it.windowEnd} h" else NONE }),
        Metric(R.string.compare_best_day, s.map { c -> c.bestDay?.let { bestDayText(it) } ?: NONE })
    )
}

/** «sáb · 92»; hoy y mañana, por su nombre. */
@Composable
private fun bestDayText(day: BestDay): String {
    val name = when (day.daysFromToday) {
        0 -> stringResource(R.string.cmp_today)
        1 -> stringResource(R.string.cmp_tomorrow)
        else -> runCatching { CalendarLabels.daysShortMonFirst()[LocalDate.parse(day.date.take(10)).dayOfWeek.value - 1] }.getOrDefault(day.date)
    }
    return "$name · ${day.score}"
}

/** Cada dato con su nombre encima y un valor por escuela: así cabe con tres escuelas, pantalla estrecha y letra grande. */
@Composable
private fun CompareTable(schools: List<ComparedSchool>, onSchool: (String) -> Unit) = Column {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        schools.forEach { s ->
            Column(
                Modifier.weight(1f).clickable(role = Role.Button) { onSchool(s.id) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ScoreRing(s.score, wet = !s.dryRock, diameter = 48.dp)
                Text(
                    s.name, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, lineHeight = 17.sp)
                )
            }
        }
    }
    metricsOf(schools).forEach { m ->
        MenuLine()
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(m.label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp))
            Row(Modifier.fillMaxWidth().heightIn(min = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                m.values.forEachIndexed { i, value ->
                    val best = i in m.best
                    Text(
                        value, Modifier.weight(1f), textAlign = TextAlign.Center, color = if (best) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                        style = TextStyle(fontFamily = Sans, fontWeight = if (best) FontWeight.Bold else FontWeight.Medium, fontSize = 15.sp, lineHeight = 19.sp)
                    )
                }
            }
        }
    }
}

private const val NONE = "—"
