package com.meteomontana.android.ui.screens.meetups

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
import com.meteomontana.android.domain.model.MeetupAlertState
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.meetups.formatWeekday
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.theme.Sans

private val DISTANCES = listOf(null, 50, 100, 200)

/** De qué quedadas se quiere un aviso. En los campos nulos, «cualquiera». */
private data class AlertForm(
    val enabled: Boolean = false, val days: Set<String> = emptySet(), val discipline: String? = null, val privacy: String? = null,
    val schoolId: String? = null, val schoolName: String? = null, val maxDistanceKm: Int? = null
) {
    constructor(a: MeetupAlertState?) : this(
        a?.enabled == true, a?.daysCsv.orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet(), a?.discipline, a?.privacy, a?.schoolId,
        a?.schoolName, a?.maxDistanceKm
    )
}

private fun MeetupsViewModel.save(f: AlertForm) =
    saveAlert(f.enabled, f.days.sorted().joinToString(",").ifEmpty { null }, f.schoolId, f.privacy, f.discipline, f.maxDistanceKm)

/** Avisos de quedadas nuevas. Apagarlos se guarda en el momento; encenderlos o cambiarlos, con «Guardar». */
@Composable
fun MeetupAlertScreen(onBack: () -> Unit = {}, viewModel: MeetupsViewModel = hiltViewModel()) {
    val saved by viewModel.alertState.collectAsStateWithLifecycle()
    val schools by viewModel.schoolResults.collectAsStateWithLifecycle()
    val gender by viewModel.myGender.collectAsStateWithLifecycle()
    val error by viewModel.alertError.collectAsStateWithLifecycle()
    var form by remember(saved) { mutableStateOf(AlertForm(saved)) }
    var pickingSchool by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.loadAlertState() }

    FloatingPage(stringResource(R.string.meetup_alert_title), onBack, footer = if (!form.enabled) null else ({
        WideButton(stringResource(R.string.fl_save), { viewModel.save(form); onBack() }, Modifier.fillMaxWidth())
    })) {
        PageCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.meetup_alert_screen_v2_activar_alertas), color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans,
                        fontWeight = FontWeight.SemiBold, fontSize = 16.sp
                    )
                    SheetNote(stringResource(R.string.meetup_alert_screen_recibe_una_notificacion_cuando))
                }
                CumbreSwitch(form.enabled, { on ->
                    form = form.copy(enabled = on)
                    if (!on) viewModel.save(form.copy(days = emptySet()))
                })
            }
        }
        if (form.enabled) AlertChoices(form, isWoman = gender == "WOMAN", onPickSchool = { pickingSchool = true }) { form = it }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontFamily = Sans, fontSize = 13.5.sp) }
    }
    if (pickingSchool) {
        val close = { pickingSchool = false; viewModel.clearSchoolSearch() }
        SchoolPickerSheet(schools, viewModel::searchSchools, { form = form.copy(schoolId = it.id, schoolName = it.name); close() }, close)
    }
}

@Composable
private fun AlertChoices(form: AlertForm, isWoman: Boolean, onPickSchool: () -> Unit, onForm: (AlertForm) -> Unit) {
    PageCard(stringResource(R.string.fl_meetups_days)) {
        Pills {
            ChoicePill(stringResource(R.string.fl_meetups_any_day), form.days.isEmpty(), { onForm(form.copy(days = emptySet())) })
            nextDays(DAYS_AHEAD).forEach { d ->
                val on = d in form.days
                ChoicePill(formatWeekday(d), on, { onForm(form.copy(days = if (on) form.days - d else form.days + d)) })
            }
        }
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
