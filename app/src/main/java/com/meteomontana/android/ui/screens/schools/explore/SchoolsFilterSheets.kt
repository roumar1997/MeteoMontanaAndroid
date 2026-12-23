package com.meteomontana.android.ui.screens.schools.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.util.gradeArgb
import com.meteomontana.android.ui.components.BETA_SOURCES
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FilterSection
import com.meteomontana.android.ui.components.floating.FilterSheetScope
import com.meteomontana.android.ui.components.floating.FloatingFilterSheet
import com.meteomontana.android.ui.components.floating.GradeRangeBar
import com.meteomontana.android.ui.screens.detail.EasyGrade
import com.meteomontana.android.ui.screens.detail.GradePill
import com.meteomontana.android.ui.screens.gyms.GymsViewModel
import com.meteomontana.android.ui.screens.gyms.gymActiveFilterCount
import com.meteomontana.android.ui.screens.schools.EXPLORE_GRADE_LADDER
import com.meteomontana.android.ui.screens.schools.ExploreLinesViewModel
import com.meteomontana.android.ui.screens.schools.ExploreSortBy
import com.meteomontana.android.ui.screens.schools.ROCK_TYPES
import com.meteomontana.android.ui.screens.schools.SchoolListUiState
import com.meteomontana.android.ui.screens.schools.SchoolListViewModel
import com.meteomontana.android.ui.screens.schools.SortBy
import com.meteomontana.android.ui.screens.schools.StyleFilter
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.util.CatalogLabels

/** Secciones de la hoja de filtros: cada chip de la lista abre la suya. */
enum class FilterFocus { GRADE, WHAT, ROCK, HEIGHT, DISTANCE, ORIENTATION, SHOW, SORT }

private val DISTANCES = listOf<Double?>(25.0, 50.0, 100.0, 150.0, 200.0, 300.0, 400.0, 500.0, null)
private val ORIENTATIONS = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")

@Composable
fun SchoolsFilterSheet(viewModel: SchoolListViewModel, activeCount: Int, onDismiss: () -> Unit) {
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val count = (state as? SchoolListUiState.Success)?.schools?.size ?: 0
    FloatingFilterSheet(
        title = stringResource(R.string.fl_filters), resultLabel = stringResource(R.string.fl_see, pluralStringResource(R.plurals.fl_schools, count, count)),
        clearLabel = stringResource(R.string.fl_filters_clear), canClear = activeCount > 0, onClear = viewModel::clearAllFilters, onDismiss = onDismiss
    ) {
        WhatSection(filters.style, viewModel::setStyle)
        RockSection(filters.rockTypes, viewModel::toggleRock, viewModel::clearRocks)
        DistanceSection(filters.maxDistanceKm, viewModel::setDistance)
        FilterSection(FilterFocus.SHOW.name, stringResource(R.string.fl_which_schools)) {
            ChoicePill(stringResource(R.string.fl_all_f), !filters.onlyFavorites && !filters.onlySavedOffline, {
                if (filters.onlyFavorites) viewModel.setOnlyFavorites(false)
                if (filters.onlySavedOffline) viewModel.setOnlySavedOffline(false)
            })
            ChoicePill(stringResource(R.string.schools_which_favs), filters.onlyFavorites, {
                if (filters.onlySavedOffline) viewModel.setOnlySavedOffline(false)
                viewModel.setOnlyFavorites(true)
            })
            ChoicePill(stringResource(R.string.fl_saved_offline), filters.onlySavedOffline, {
                if (filters.onlyFavorites) viewModel.setOnlyFavorites(false)
                viewModel.setOnlySavedOffline(true)
            })
        }
        FilterSection(FilterFocus.SORT.name, stringResource(R.string.fl_sort)) {
            SortBy.entries.forEach { ChoicePill(stringResource(it.shortLabel), it == filters.sortBy, { viewModel.setSort(it) }) }
        }
    }
}

@Composable
fun LinesFilterSheet(viewModel: SchoolListViewModel, explore: ExploreLinesViewModel, activeCount: Int, focus: FilterFocus?, onDismiss: () -> Unit) {
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val hits by explore.hits.collectAsStateWithLifecycle()
    val loading by explore.loading.collectAsStateWithLifecycle()
    val gradeMin by explore.gradeMin.collectAsStateWithLifecycle()
    val gradeMax by explore.gradeMax.collectAsStateWithLifecycle()
    val height by explore.height.collectAsStateWithLifecycle()
    val source by explore.heightSource.collectAsStateWithLifecycle()
    val orientations by explore.orientations.collectAsStateWithLifecycle()
    val sort by explore.sortBy.collectAsStateWithLifecycle()
    FloatingFilterSheet(
        title = stringResource(R.string.fl_filters),
        resultLabel = if (loading) stringResource(R.string.fl_searching) else stringResource(R.string.fl_see, linesCount(hits.size)),
        clearLabel = stringResource(R.string.fl_filters_clear), canClear = activeCount > 0,
        onClear = { viewModel.clearAllFilters(); explore.clearAll() }, onDismiss = onDismiss, focus = focus?.name
    ) {
        GradeSection(gradeMin, gradeMax, explore::setGradeRange)
        WhatSection(filters.style, viewModel::setStyle)
        RockSection(filters.rockTypes, viewModel::toggleRock, viewModel::clearRocks)
        FilterSection(FilterFocus.HEIGHT.name, stringResource(R.string.fl_height)) {
            ChoicePill(stringResource(R.string.fl_height_any), height == null, { explore.setHeight(null) })
            ChoicePill(stringResource(R.string.fl_height_tall), height == "TALL", { explore.setHeight("TALL") })
            ChoicePill(stringResource(R.string.fl_height_short_people), height == "SHORT", { explore.setHeight("SHORT") })
        }
        if (height != null) FilterSection("source", stringResource(R.string.fl_beta_source)) {
            BETA_SOURCES.forEach { (key, label) -> ChoicePill(stringResource(label), key == source, { explore.setHeightSource(key) }) }
        }
        DistanceSection(filters.maxDistanceKm, viewModel::setDistance)
        FilterSection(FilterFocus.ORIENTATION.name, stringResource(R.string.fl_orientation)) {
            ChoicePill(stringResource(R.string.fl_all_f), orientations.isEmpty(), explore::clearOrientations)
            ORIENTATIONS.forEach { o -> ChoicePill(CatalogLabels.aspect(o), o in orientations, { explore.toggleOrientation(o) }) }
        }
        FilterSection(FilterFocus.SORT.name, stringResource(R.string.fl_sort)) {
            ExploreSortBy.entries.forEach { ChoicePill(stringResource(it.shortLabel), it == sort, { explore.setSortBy(it) }) }
        }
    }
}

@Composable
fun GymsFilterSheet(viewModel: GymsViewModel, onDismiss: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val f = state.filters
    val n = state.items.size
    FloatingFilterSheet(
        title = stringResource(R.string.fl_filters), resultLabel = stringResource(R.string.fl_see, pluralStringResource(R.plurals.fl_gyms, n, n)),
        clearLabel = stringResource(R.string.fl_filters_clear), canClear = gymActiveFilterCount(f) > 0, onClear = viewModel::clearFilters, onDismiss = onDismiss
    ) {
        FilterSection("climb", stringResource(R.string.fl_climb)) {
            ChoicePill(stringResource(R.string.gym_filter_boulder), f.boulder, viewModel::toggleBoulder)
            ChoicePill(stringResource(R.string.gym_filter_rope), f.rope, viewModel::toggleRope)
        }
        FilterSection(FilterFocus.SHOW.name, stringResource(R.string.fl_which_gyms)) {
            ChoicePill(stringResource(R.string.gym_filter_free), f.onlyFree, viewModel::toggleFree)
            ChoicePill(stringResource(R.string.gym_filter_street), f.onlyStreet, viewModel::toggleStreet)
            ChoicePill(stringResource(R.string.gym_filter_open_now), f.openNow, viewModel::toggleOpenNow)
            ChoicePill(stringResource(R.string.gym_filter_favorites), f.onlyFavorites, viewModel::toggleFavorites)
            ChoicePill(stringResource(R.string.gym_filter_closed), f.showClosed, viewModel::toggleClosed)
        }
        DistanceSection(f.maxDistanceKm, viewModel::setMaxDistance)
    }
}

@Composable
private fun FilterSheetScope.WhatSection(style: StyleFilter, onStyle: (StyleFilter) -> Unit) =
    FilterSection(FilterFocus.WHAT.name, stringResource(R.string.fl_what)) {
        StyleFilter.entries.forEach { ChoicePill(stringResource(it.shortLabel), it == style, { onStyle(it) }) }
    }

@Composable
private fun FilterSheetScope.RockSection(rocks: List<String>, onToggle: (String) -> Unit, onClear: () -> Unit) =
    FilterSection(FilterFocus.ROCK.name, stringResource(R.string.fl_rock)) {
        ChoicePill(stringResource(R.string.fl_all_f), rocks.isEmpty(), onClear)
        ROCK_TYPES.forEach { ChoicePill(CatalogLabels.rock(it), it in rocks, { onToggle(it) }) }
    }

@Composable
private fun FilterSheetScope.DistanceSection(km: Double?, onPick: (Double?) -> Unit) =
    FilterSection(FilterFocus.DISTANCE.name, stringResource(R.string.fl_distance)) {
        DISTANCES.forEach { d -> ChoicePill(d?.let { "${it.toInt()} km" } ?: stringResource(R.string.fl_all_f), d == km, { onPick(d) }) }
    }

/** Barra de grados. En los topes no se manda límite: así entran también los que no tienen grado. */
@Composable
private fun FilterSheetScope.GradeSection(min: String?, max: String?, onChange: (String?, String?) -> Unit) {
    val ladder = EXPLORE_GRADE_LADDER
    val from = ladder.indexOf(min).coerceAtLeast(0)
    val to = ladder.indexOf(max).let { if (it < 0) ladder.lastIndex else it }
    FilterSection(FilterFocus.GRADE.name, stringResource(R.string.fl_grade)) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Word(stringResource(R.string.fl_grade_from)); GradePill(ladder[from], large = true)
                Spacer(Modifier.weight(1f))
                Word(stringResource(R.string.fl_grade_to)); GradePill(ladder[to], large = true)
            }
            GradeRangeBar(
                colors = ladder.map { g -> gradeArgb(g).let { (argb, _, easy) -> if (easy) EasyGrade else Color(argb.toInt()) } }, from = from, to = to,
                onChange = { a, b -> onChange(ladder[a].takeIf { a > 0 }, ladder[b].takeIf { b < ladder.lastIndex }) },
                descriptionFrom = stringResource(R.string.fl_grade_min), descriptionTo = stringResource(R.string.fl_grade_max)
            )
        }
    }
}

@Composable
private fun Word(text: String) = Text(text, color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontSize = 14.sp)
