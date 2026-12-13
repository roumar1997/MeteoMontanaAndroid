package com.meteomontana.android.ui.screens.schools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** El panel de filtros de Escuelas / Vías-Bloques, conectado a sus dos ViewModel. */
@Composable
internal fun SchoolFiltersPanel(
    viewModel: SchoolListViewModel,
    explore: ExploreLinesViewModel,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val exploreTab by explore.tab.collectAsStateWithLifecycle()
    val gradeMin by explore.gradeMin.collectAsStateWithLifecycle()
    val gradeMax by explore.gradeMax.collectAsStateWithLifecycle()
    val orientations by explore.orientations.collectAsStateWithLifecycle()
    val exploreSortBy by explore.sortBy.collectAsStateWithLifecycle()
    val height by explore.height.collectAsStateWithLifecycle()
    val heightSource by explore.heightSource.collectAsStateWithLifecycle()

    FiltersSheet(
        resultCount = if (exploreTab == ExploreTab.Schools) (state as? SchoolListUiState.Success)?.schools?.size else null,
        onClear = { viewModel.clearAllFilters(); explore.clearAll() },
        onDismiss = onDismiss,
        modifier = modifier
    ) {
        SchoolFiltersBar(
            filters = filters,
            onDistance = viewModel::setDistance,
            onStyle = viewModel::setStyle,
            onRockToggle = viewModel::toggleRock,
            onOnlyFavorites = viewModel::setOnlyFavorites,
            onOnlySavedOffline = viewModel::setOnlySavedOffline,
            onSort = viewModel::setSort,
            onClearRocks = viewModel::clearRocks,
            exploreTab = exploreTab,
            gradeMin = gradeMin,
            gradeMax = gradeMax,
            onGradeMin = explore::setGradeMin,
            onGradeMax = explore::setGradeMax,
            orientations = orientations,
            onToggleOrientation = explore::toggleOrientation,
            exploreSortBy = exploreSortBy,
            onExploreSort = explore::setSortBy,
            exploreHeight = height,
            onExploreHeight = explore::setHeight,
            exploreHeightSource = heightSource,
            onExploreHeightSource = explore::setHeightSource
        )
    }
}
