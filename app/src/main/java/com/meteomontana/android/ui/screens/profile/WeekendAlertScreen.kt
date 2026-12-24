package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.SchoolAlerts
import com.meteomontana.android.domain.model.WeekendAlert
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.propose.FieldLabel
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.screens.profile.PageNote
import com.meteomontana.android.ui.screens.meetups.Pills
import com.meteomontana.android.ui.screens.meetups.SchoolPickerSheet
import com.meteomontana.android.ui.screens.users.FailureSheet
import com.meteomontana.android.util.CalendarLabels

private val HOURS = listOf(7, 8, 9, 10, 20, 21)
private val RADII = listOf(25, 50, 100, 200)
private val THRESHOLDS = listOf(60, 70, 80)

/** Alerta de tiempo: qué avisos quiero y, al encender cada uno, cómo. */
@Composable
internal fun WeekendAlertScreen(onBack: () -> Unit, vm: WeatherAlertViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onBack() }
    FloatingPage(stringResource(R.string.weekend_alert_screen_v2_alerta_de_tiempo), onBack, footer = {
        if (state.alert != null) WideButton(stringResource(if (state.saving) R.string.ac_saving else R.string.ac_save), vm::save, Modifier.fillMaxWidth(), enabled = !state.saving)
    }) {
        val alert = state.alert
        if (alert == null) {
            DiaryNotice(state.loading, state.error, vm::load)
            return@FloatingPage
        }
        PageNote(stringResource(R.string.ac_alerts_note))
        PageCard {
            SwitchRow(stringResource(R.string.ac_weekend), stringResource(R.string.ac_weekend_note), alert.enabled) { on -> vm.edit { copy(enabled = on) } }
            if (alert.enabled) WeekendOptions(state, alert, vm)
        }
        PageCard {
            SwitchRow(stringResource(R.string.ac_today), stringResource(R.string.ac_today_note), alert.optimalEnabled == true) { on -> vm.edit { copy(optimalEnabled = on) } }
            if (alert.optimalEnabled == true) Column {
                FieldLabel(stringResource(R.string.ac_threshold))
                Options(THRESHOLDS, alert.optimalThreshold ?: WeatherAlertState.DEFAULT_THRESHOLD, { "$it" }) { t -> vm.edit { copy(optimalThreshold = t) } }
            }
        }
        state.schools?.let { SchoolSwitches(it, vm::editSchools) }
    }
    FailureSheet(state.failure, vm::dismissFailure)
}

@Composable
private fun SchoolSwitches(alerts: SchoolAlerts, edit: (SchoolAlerts.() -> SchoolAlerts) -> Unit) = PageCard {
    SwitchRow(stringResource(R.string.ac_dry), stringResource(R.string.ac_dry_note), alerts.dry) { on -> edit { copy(dry = on) } }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SwitchRow(stringResource(R.string.ac_wind), stringResource(R.string.ac_wind_note), alerts.wind) { on -> edit { copy(wind = on) } }
}

/** Qué días comparo, cuándo me avisan y entre qué escuelas. */
@Composable
private fun WeekendOptions(state: WeatherAlertState, alert: WeekendAlert, vm: WeatherAlertViewModel) = Column {
    FieldLabel(stringResource(R.string.ac_days))
    WeekRow({ it in alert.alertDays }, vm::toggleDay)
    FieldLabel(stringResource(R.string.ac_notify_day))
    WeekRow({ it == alert.notifyDay }) { d -> vm.edit { copy(notifyDay = d) } }
    FieldLabel(stringResource(R.string.ac_notify_hour))
    // Si se guardó otra hora (desde el asistente), también sale.
    Options((HOURS + alert.notifyHour).distinct().sorted(), alert.notifyHour, { "$it:00" }) { h -> vm.edit { copy(notifyHour = h) } }
    FieldLabel(stringResource(R.string.ac_compare))
    Options(listOf(false, true), state.nearby, { stringResource(if (it) R.string.ac_nearby else R.string.ac_my_schools) }, vm::setNearby)
    if (state.nearby) {
        FieldLabel(stringResource(R.string.ac_radius))
        Options(RADII, alert.radiusKm ?: WeatherAlertState.DEFAULT_RADIUS, { "$it km" }) { km -> vm.edit { copy(radiusKm = km) } }
        PageNote(stringResource(R.string.weekend_alert_screen_v2_compararemos_las_3_mejores_escuelas))
    } else ChosenSchools(state, alert, vm)
}

@Composable
private fun ChosenSchools(state: WeatherAlertState, alert: WeekendAlert, vm: WeatherAlertViewModel) {
    var picking by remember { mutableStateOf(false) }
    FieldLabel(stringResource(R.string.ac_schools_max, WeatherAlertState.MAX_SCHOOLS))
    Pills {
        alert.schoolIds.forEach { id -> FloatingPill(state.names[id] ?: id, { vm.remove(id) }, active = true, trailing = CumbreIcons.Close) }
        if (alert.schoolIds.size < WeatherAlertState.MAX_SCHOOLS) FloatingPill(stringResource(R.string.ac_add_school), { picking = true }, leading = CumbreIcons.Plus)
    }
    if (picking) SchoolPickerSheet(state.results, vm::search, { vm.add(it.id); picking = false }, { vm.search(""); picking = false })
}

/** La semana entera en una fila, de lunes (1) a domingo (7). */
@Composable
private fun WeekRow(selected: (Int) -> Boolean, onDay: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    val names = CalendarLabels.daysLongMonFirst()
    CalendarLabels.dayLettersMonFirst().forEachIndexed { i, letter ->
        ChoicePill(letter, selected(i + 1), { onDay(i + 1) }, Modifier.weight(1f).semantics { contentDescription = names[i] })
    }
}

/** Una opción entre varias. */
@Composable
private fun <T> Options(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) =
    Pills { options.forEach { ChoicePill(label(it), it == selected, { onSelect(it) }) } }
