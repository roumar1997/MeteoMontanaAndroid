package com.meteomontana.android.ui.screens.meetups

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.ui.theme.Spacing

/** Quita todos los filtros de Quedadas. */
internal fun MeetupsViewModel.clearAllFilters() {
    setFilterRelation(null)
    setFilterPrivacy(null)
    setMaxDistance(null)
    setFilterDiscipline(null)
    clearFilterDays()
    setFilterSchool(null, null)
}

/** El contenido del panel de filtros de Quedadas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MeetupsFilterSections(
    state: MeetupsUiState,
    viewModel: MeetupsViewModel,
    isWoman: Boolean,
    onWomenGate: () -> Unit,
    onPickSchool: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FilterGroupLabel(stringResource(R.string.meetups_screen_v4_tipo_de_grupo))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(stringResource(R.string.meetups_filter_all), state.filterRelation == null && state.filterPrivacy == null) {
                viewModel.setFilterRelation(null); viewModel.setFilterPrivacy(null)
            }
            FilterChip(stringResource(R.string.meetups_filter_following), state.filterRelation == "following") {
                viewModel.setFilterRelation(if (state.filterRelation == "following") null else "following")
            }
            FilterChip(stringResource(R.string.create_meetup_privacy_followers), state.filterPrivacy == "FOLLOWERS") {
                viewModel.setFilterPrivacy(if (state.filterPrivacy == "FOLLOWERS") null else "FOLLOWERS")
            }
            FilterChip(stringResource(R.string.meetups_filter_women), state.filterPrivacy == "WOMEN") {
                if (isWoman) viewModel.setFilterPrivacy(
                    if (state.filterPrivacy == "WOMEN") null else "WOMEN")
                else onWomenGate()
            }
        }
        FilterGroupLabel(stringResource(R.string.w_distance_caps))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val distances = listOf(null to stringResource(R.string.w_any), 25 to "< 25 km", 50 to "< 50 km",
                100 to "< 100 km", 200 to "< 200 km", 500 to "< 500 km")
            distances.forEach { (km, label) ->
                FilterChip(label, state.maxDistanceKm == km) { viewModel.setMaxDistance(km) }
            }
        }
        FilterGroupLabel(stringResource(R.string.w_discipline2_caps))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val disciplines = listOf(null to stringResource(R.string.w_any), "BOULDER" to stringResource(com.meteomontana.android.core.ui.R.string.w_boulder),
                "ROUTE" to stringResource(com.meteomontana.android.core.ui.R.string.w_route), "BOTH" to stringResource(R.string.w_both))
            disciplines.forEach { (key, label) ->
                FilterChip(label, state.filterDiscipline == key) {
                    viewModel.setFilterDiscipline(key)
                }
            }
        }
        FilterGroupLabel(stringResource(R.string.meetups_screen_v4_dias))
        val next10 = remember { nextNDaysFilter(14) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(stringResource(R.string.meetups_screen_v4_cualquier_dia), state.filterDays.isEmpty()) { viewModel.clearFilterDays() }
            next10.forEach { (iso, label) ->
                FilterChip(label, state.filterDays.contains(iso)) { viewModel.toggleFilterDay(iso) }
            }
        }
        FilterGroupLabel(stringResource(R.string.w_school_caps))
        Row(
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(2.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
                .clickable { onPickSchool() }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Outlined.Search, null, Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = state.filterSchoolName ?: stringResource(R.string.create_meetup_school_search),
                style = MaterialTheme.typography.bodySmall,
                color = if (state.filterSchoolName != null) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (state.filterSchoolName != null) {
                IconButton(onClick = { viewModel.setFilterSchool(null, null) },
                    modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Outlined.Close, null, Modifier.size(14.dp))
                }
            }
        }
    }
}
