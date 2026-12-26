package com.meteomontana.android.ui.screens.detail

import com.meteomontana.android.ui.components.BubbleRoom
import com.meteomontana.android.domain.model.presence.PresencePlace
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meteomontana.android.ui.components.LocalSheetInsets
import com.meteomontana.android.ui.components.MonthlyStatsSection
import com.meteomontana.android.ui.components.NotesSection
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.screens.gyms.GymsNearbyBanner
import com.meteomontana.android.ui.screens.schools.map.SchoolMapState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Guía, Tiempo y Notas: papel opaco sobre el mapa, bajo la cabecera ([top]). Cada una guarda por dónde se iba leyendo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SchoolTabPages(
    tab: SchoolTab,
    s: SchoolDetailUiState.Success,
    models: SchoolDetailModels,
    map: SchoolMapState,
    top: Dp,
    exits: SchoolDetailExits,
    /** La guía trae su propia lista (perezosa: hay escuelas con cientos de líneas). */
    guide: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            refreshing = true
            models.detail.load()
            models.presence.load(PresencePlace.School(s.school.id), s.school.name)
            scope.launch { delay(800); refreshing = false }
        },
        // Se queda con los toques: si no, moverían el mapa de debajo.
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit) {}.padding(top = top + 4.dp)
    ) {
        if (tab == SchoolTab.BLOCKS) guide()
        else key(tab) {
            val scroll = rememberScrollState(map.pageScroll[tab] ?: 0)
            map.RememberPage(tab, scroll)
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(Floating.Gap)
            ) {
                Page(tab, s, models, exits)
                Spacer(Modifier.height(LocalSheetInsets.current.bottom + BubbleRoom))
            }
        }
    }
}

@Composable
private fun Page(tab: SchoolTab, s: SchoolDetailUiState.Success, models: SchoolDetailModels, exits: SchoolDetailExits) {
    val viewModel = models.detail
    when (tab) {
        SchoolTab.MAP, SchoolTab.BLOCKS -> Unit
        SchoolTab.WEATHER -> {
            val forecast = s.forecast
            if (forecast == null) WeatherPending(s.forecastError, viewModel::load, Modifier.padding(horizontal = Floating.Side))
            else {
                SchoolWeatherTab(forecast, s.mountainBulletin, exits.onDayClick)
                GymsNearbyBanner(forecast.lat, forecast.lon, forecast.current)
            }
        }
        SchoolTab.NOTES -> {
            NotesSection(notes = s.notes, failed = s.notesFailed, onRetry = viewModel::load, onPublish = viewModel::publishNote, schoolName = s.school.name, onVote = viewModel::voteNote)
            MonthlyStatsSection(stats = s.monthlyStats, isLoading = s.monthlyLoading)
        }
    }
}
