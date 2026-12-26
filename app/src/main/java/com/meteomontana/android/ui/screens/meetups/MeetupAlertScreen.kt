package com.meteomontana.android.ui.screens.meetups

import com.meteomontana.android.ui.navigation.rememberLeaving
import com.meteomontana.android.ui.screens.users.FailureSheet
import com.meteomontana.android.ui.screens.profile.DiaryNotice
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.ui.components.floating.CumbreSwitch
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.meetups.formatWeekday
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.theme.Sans

private val DISTANCES = listOf(null, 50, 100, 200)

/** Avisos de quedadas nuevas. Apagarlos se guarda en el momento; encenderlos o cambiarlos, con «Guardar». */
@Composable
fun MeetupAlertScreen(onBack: () -> Unit = {}, vm: MeetupAlertViewModel = hiltViewModel(), search: MeetupsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val schools by search.schoolResults.collectAsStateWithLifecycle()
    var pickingSchool by remember { mutableStateOf(false) }
    val form = state.form
    LaunchedEffect(state.saved) { if (state.saved) onBack() }

    FloatingPage(stringResource(R.string.meetup_alert_title), rememberLeaving(state.changed, onBack = onBack), footer = if (form?.enabled != true) null else ({
        WideButton(stringResource(if (state.saving) R.string.ac_saving else R.string.fl_save), vm::save, Modifier.fillMaxWidth(), enabled = !state.saving)
    })) {
        if (form == null) {
            DiaryNotice(state.loading, state.error, vm::load)
            return@FloatingPage
        }
        PageCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.meetup_alert_screen_v2_activar_alertas), color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans,
                        fontWeight = FontWeight.SemiBold, fontSize = 16.sp
                    )
                    SheetNote(stringResource(R.string.meetup_alert_screen_recibe_una_notificacion_cuando))
                }
                CumbreSwitch(form.enabled, vm::setEnabled, enabled = !state.saving)
            }
        }
        if (form.enabled) AlertChoices(form, state.isWoman, state.daysExpired && form.days.isEmpty(), onPickSchool = { pickingSchool = true }) { new -> vm.edit { new } }
    }
    FailureSheet(state.failure, vm::dismissFailure)
    if (pickingSchool) {
        val close = { pickingSchool = false; search.clearSchoolSearch() }
        SchoolPickerSheet(schools, search::searchSchools, { vm.edit { copy(schoolId = it.id, schoolName = it.name) }; close() }, close)
    }
}

@Composable
private fun AlertChoices(form: MeetupAlertForm, isWoman: Boolean, daysExpired: Boolean, onPickSchool: () -> Unit, onForm: (MeetupAlertForm) -> Unit) {
    PageCard(stringResource(R.string.fl_meetups_days)) {
        Pills {
            ChoicePill(stringResource(R.string.fl_meetups_any_day), form.days.isEmpty(), { onForm(form.copy(days = emptySet())) })
            nextDays(DAYS_AHEAD).forEach { d ->
                val on = d in form.days
                ChoicePill(formatWeekday(d), on, { onForm(form.copy(days = if (on) form.days - d else form.days + d)) })
            }
        }
        if (daysExpired) SheetNote(stringResource(R.string.meetup_alert_days_expired))
    }
    PageCard(stringResource(R.string.fl_meetups_kind)) {
        Pills {
            ChoicePill(stringResource(R.string.fl_meetups_any), form.discipline == null, { onForm(form.copy(discipline = null)) })
            listOf("BOULDER", "ROUTE").forEach { d -> ChoicePill(disciplineLabel(d), form.discipline == d, { onForm(form.copy(discipline = d)) }) }
        }
    }
    PageCard(stringResource(R.string.fl_distance)) {
        Pills {
            DISTANCES.forEach { km ->
                val label = km?.let { "$it km" } ?: stringResource(R.string.meetup_alert_screen_v3_sin_limite)
                ChoicePill(label, form.maxDistanceKm == km, { onForm(form.copy(maxDistanceKm = km)) })
            }
        }
    }
    PageCard(stringResource(R.string.fl_meetups_who)) {
        Pills {
            ChoicePill(stringResource(R.string.fl_all_f), form.privacy == null, { onForm(form.copy(privacy = null)) })
            (listOf("OPEN", "FOLLOWERS") + listOf("WOMEN").filter { isWoman || form.privacy == it }).forEach { p ->
                ChoicePill(privacyLabel(p), form.privacy == p, { onForm(form.copy(privacy = p)) })
            }
        }
        if (form.privacy == "WOMEN" && !isWoman) SheetNote(stringResource(R.string.meetup_alert_screen_necesitas_indicar_tu_genero))
    }
    PageCard(stringResource(R.string.meetups_filter_school)) {
        Pills {
            ChoicePill(stringResource(R.string.fl_all_f), form.schoolId == null, { onForm(form.copy(schoolId = null, schoolName = null)) })
            ChoicePill(form.schoolName ?: stringResource(R.string.create_meetup_school_search), form.schoolId != null, onPickSchool)
        }
    }
}
