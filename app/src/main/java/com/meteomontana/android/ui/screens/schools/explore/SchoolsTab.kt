package com.meteomontana.android.ui.screens.schools.explore

import com.meteomontana.android.ui.screens.MessageCard
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.TrayFold
import com.meteomontana.android.ui.components.trayCount
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.usecase.gym.WetRockAdvisor
import com.meteomontana.android.domain.util.GeoSpot
import com.meteomontana.android.ui.components.SchoolListItem
import com.meteomontana.android.ui.components.SkeletonSchoolRow
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.shimmer
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.screens.gyms.WetRockBanner
import com.meteomontana.android.ui.screens.schools.FavoritesCompareCard
import com.meteomontana.android.ui.screens.schools.LocationWarning
import com.meteomontana.android.ui.screens.schools.SchoolDryLine
import com.meteomontana.android.ui.screens.schools.SchoolListUiState
import com.meteomontana.android.ui.screens.schools.SchoolListViewModel

/** Qué hace cada toque de la lista de Escuelas. */
class SchoolsTabActions(
    val openSchool: (String) -> Unit,
    val openLine: (schoolId: String, lineId: String?, name: String?) -> Unit,
    val showGyms: (() -> Unit)?,
    val requestLocation: () -> Unit,
    val pin: PinActions
)

/** Pestaña «Escuelas»: la nota de cada una en el mapa y su tarjeta con las horas. */
@Composable
internal fun rememberSchoolsTab(vm: SchoolListViewModel, selected: String?, hasLocation: Boolean, actions: SchoolsTabActions): TrayTab {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val filters by vm.filters.collectAsStateWithLifecycle()
    val scores by vm.scores.collectAsStateWithLifecycle()
    val ranges by vm.rangeScores.collectAsStateWithLifecycle()
    val days by vm.selectedDays.collectAsStateWithLifecycle()
    val location by vm.userLocation.collectAsStateWithLifecycle()
    val lineHits by vm.viaHits.collectAsStateWithLifecycle()
    val favorites by vm.favoriteIds.collectAsStateWithLifecycle()
    val schools = (state as? SchoolListUiState.Success)?.schools.orEmpty()
    val searching = filters.query.trim().length >= 2
    fun score(id: String) = if (days.isNotEmpty()) ranges[id]?.combinedScore else scores[id]?.todayScore

    val pins = remember(schools, scores, ranges, days, selected) {
        SchoolsPins.schools(schools, ::score, { days.isEmpty() && scores[it]?.dryRock == false }, selected)
    }
    val frame = remember(schools, location) {
        trayFrame(schools.map { GeoSpot(it.lat, it.lon) }, location?.lat, location?.lon)
    }
    val fold = rememberFavoritesFold().takeIf { !filters.onlyFavorites && favorites.isNotEmpty() && filters.query.isBlank() }
    val lead = buildList {
        if (!hasLocation) add(TrayItem("location") { LocationCard(actions.requestLocation) })
        if (searching) add(TrayItem("spotlight") { SpotlightCard(schools.take(5), lineHits, actions) })
        if (filters.onlyFavorites || fold?.open == true) add(TrayItem("favorites") { FavoritesCompareCard(favorites, actions.openSchool, Modifier.padding(bottom = 10.dp)) })
        val showGyms = actions.showGyms
        if (showGyms != null && days.isEmpty() && WetRockAdvisor.isMostlyWet(schools.map { scores[it.id]?.dryRock })) {
            add(TrayItem("wet") { Box(Modifier.padding(bottom = 10.dp)) { WetRockBanner(showGyms) } })
        }
    }
    val best = schools.maxByOrNull { score(it.id) ?: -1 }?.takeIf { score(it.id) != null }
    return TrayTab(
        pins = pins, frame = frame,
        frameKey = "schools|${filters.maxDistanceKm}|${location != null}|${schools.map { it.id }.sorted().hashCode()}",
        countText = trayCount(state is SchoolListUiState.Loading, state is SchoolListUiState.Error) {
            pluralStringResource(R.plurals.fl_schools, schools.size, schools.size)
        },
        summary = best?.let { stringResource(R.string.fl_mini_best, it.name, score(it.id) ?: 0) } ?: stringResource(R.string.fl_mini_tap),
        lead = lead, fold = fold,
        pinCard = schools.find { it.id == selected }?.let { s ->
            { SchoolPinCard(s, score(s.id), if (days.isEmpty()) scores[s.id]?.dryRock else null, vm.distanceTo(s.lat, s.lon), null, actions.openSchool, actions.pin) }
        }
    ) {
        when (val s = state) {
            is SchoolListUiState.Loading -> skeletonCards()
            is SchoolListUiState.Error -> messageCard(s.message, R.string.common_retry, vm::refresh)
            is SchoolListUiState.Success ->
                if (s.schools.isEmpty()) messageCard(R.string.schools_empty, R.string.fl_filters_clear, vm::clearFilters)
                else s.schools.forEachIndexed { i, school -> trayItem(school.id, "school") { SchoolCard(vm, school, first = i == 0, actions.openSchool) } }
        }
    }
}

@Composable
private fun SchoolCard(vm: SchoolListViewModel, school: School, first: Boolean, open: (String) -> Unit) {
    val scores by vm.scores.collectAsStateWithLifecycle()
    val ranges by vm.rangeScores.collectAsStateWithLifecycle()
    val days by vm.selectedDays.collectAsStateWithLifecycle()
    val favorites by vm.favoriteIds.collectAsStateWithLifecycle()
    val comparing by vm.compareSelection.collectAsStateWithLifecycle()
    val score = scores[school.id]
    Box(Modifier.padding(bottom = 10.dp).guideTarget("schools.score", enabled = first).testTag("school_card")) {
        SchoolListItem(
            school = school, todayScore = score?.todayScore, hourlyScores = score?.hourlyScores, wind = score,
            distanceKm = vm.distanceTo(school.lat, school.lon), dry = score?.dryRock,
            range = if (days.isNotEmpty()) ranges[school.id] else null,
            isFavorite = school.id in favorites, selectedForCompare = school.id in comparing,
            // Comparando, el toque también elige.
            onClick = { if (comparing.isNotEmpty()) vm.toggleCompare(school.id) else open(school.id) },
            onLongClick = { vm.toggleCompare(school.id) }, onToggleFavorite = { vm.toggleFavorite(school.id) },
            dryLine = { SchoolDryLine(school.id, score?.dryRock == true) }
        )
    }
}

/** Tus favoritas día a día sin tener que quedarse solo con ellas: se despliega al lado del contador y se queda como lo dejes. */
@Composable
private fun rememberFavoritesFold(): TrayFold {
    val prefs = LocalContext.current.getSharedPreferences("schools", android.content.Context.MODE_PRIVATE)
    var open by remember { mutableStateOf(prefs.getBoolean("favoritesCompare", false)) }
    return TrayFold(stringResource(R.string.tc_compare_favs), Icons.Filled.Star, open) {
        open = !open
        prefs.edit().putBoolean("favoritesCompare", open).apply()
    }
}

@Composable
internal fun LocationCard(onRequest: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).floatingCard().padding(vertical = 10.dp)) { LocationWarning(false, onRequest) }
}

internal fun LazyListScope.skeletonCards() = repeat(5) { i ->
    trayItem("skeleton-$i", "skeleton") {
        Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).floatingCard().shimmer()) { SkeletonSchoolRow() }
    }
}

internal fun LazyListScope.messageCard(text: Int, action: Int, onAction: () -> Unit) = trayItem("message", "state") {
    Box(Modifier.padding(bottom = 10.dp)) { MessageCard(stringResource(text), null, stringResource(action), onAction) }
}

internal fun LazyListScope.messageCard(text: String, action: Int, onAction: () -> Unit) = trayItem("message", "state") {
    Box(Modifier.padding(bottom = 10.dp)) { MessageCard(text, null, stringResource(action), onAction) }
}
