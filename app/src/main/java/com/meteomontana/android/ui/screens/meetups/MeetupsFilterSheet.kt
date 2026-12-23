package com.meteomontana.android.ui.screens.meetups

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FilterSection
import com.meteomontana.android.ui.components.floating.FloatingFilterSheet
import com.meteomontana.android.ui.meetups.formatWeekday

private val DISTANCES = listOf(25, 50, 100, 200, 500, null)

/** Cuántos filtros hay puestos, sin contar «Roca / Rocódromo», que se ve en su selector. */
internal val MeetupsUiState.activeFilters: Int
    get() = listOfNotNull(filterPrivacy, filterRelation, filterSchoolId, maxDistanceKm, filterDiscipline).size + filterDays.size

/** Quita todos los filtros de Quedadas. */
internal fun MeetupsViewModel.clearAllFilters() {
    setFilterRelation(null)
    setFilterPrivacy(null)
    setMaxDistance(null)
    setFilterDiscipline(null)
    clearFilterDays()
    setFilterSchool(null, null)
}

@Composable
internal fun MeetupsFilterSheet(viewModel: MeetupsViewModel, state: MeetupsUiState, count: Int, onEditProfile: () -> Unit, onDismiss: () -> Unit) {
    val gender by viewModel.myGender.collectAsStateWithLifecycle()
    val schools by viewModel.schoolResults.collectAsStateWithLifecycle()
    var pickingSchool by remember { mutableStateOf(false) }
    var womenNotice by remember { mutableStateOf(false) }
    FloatingFilterSheet(
        title = stringResource(R.string.fl_filters), resultLabel = stringResource(R.string.fl_see, pluralStringResource(R.plurals.fl_meetups, count, count)),
        clearLabel = stringResource(R.string.fl_filters_clear), canClear = state.activeFilters > 0, onClear = viewModel::clearAllFilters, onDismiss = onDismiss
    ) {
        FilterSection("days", stringResource(R.string.fl_meetups_days)) {
            ChoicePill(stringResource(R.string.fl_meetups_any_day), state.filterDays.isEmpty(), viewModel::clearFilterDays)
            nextDays(DAYS_AHEAD).forEach { d -> ChoicePill(formatWeekday(d), d in state.filterDays, { viewModel.toggleFilterDay(d) }) }
        }
        FilterSection("kind", stringResource(R.string.fl_meetups_kind)) {
            ChoicePill(stringResource(R.string.fl_meetups_any), state.filterDiscipline == null, { viewModel.setFilterDiscipline(null) })
            listOf("BOULDER", "ROUTE", "BOTH").forEach { d -> ChoicePill(disciplineLabel(d), state.filterDiscipline == d, { viewModel.setFilterDiscipline(d) }) }
        }
        FilterSection("distance", stringResource(R.string.fl_distance)) {
            DISTANCES.forEach { km ->
                ChoicePill(km?.let { "$it km" } ?: stringResource(R.string.fl_all_f), km == state.maxDistanceKm, { viewModel.setMaxDistance(km) })
            }
        }
        FilterSection("who", stringResource(R.string.fl_meetups_who)) {
            ChoicePill(stringResource(R.string.fl_all_f), state.filterRelation == null && state.filterPrivacy == null, {
                viewModel.setFilterRelation(null); viewModel.setFilterPrivacy(null)
            })
            val following = state.filterRelation == FOLLOWING
            ChoicePill(stringResource(R.string.meetups_filter_following), following, { viewModel.setFilterRelation(FOLLOWING.takeIf { !following }) })
            listOf("FOLLOWERS", "WOMEN").forEach { p ->
                val on = state.filterPrivacy == p
                ChoicePill(privacyLabel(p), on, { if (p == "WOMEN" && gender != "WOMAN") womenNotice = true else viewModel.setFilterPrivacy(p.takeIf { !on }) })
            }
        }
        FilterSection("school", stringResource(R.string.meetups_filter_school)) {
            ChoicePill(stringResource(R.string.fl_all_f), state.filterSchoolId == null, { viewModel.setFilterSchool(null, null) })
            ChoicePill(
                state.filterSchoolName ?: stringResource(R.string.create_meetup_school_search), state.filterSchoolId != null, { pickingSchool = true }
            )
        }
    }
    if (pickingSchool) {
        val close = { pickingSchool = false; viewModel.clearSchoolSearch() }
        SchoolPickerSheet(schools, viewModel::searchSchools, { viewModel.setFilterSchool(it.id, it.name); close() }, close)
    }
    if (womenNotice) GenderGateDialog(onEditProfile = { onDismiss(); onEditProfile() }, onDismiss = { womenNotice = false })
}

private const val FOLLOWING = "following"
