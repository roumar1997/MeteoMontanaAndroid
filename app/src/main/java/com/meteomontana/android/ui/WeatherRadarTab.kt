package com.meteomontana.android.ui

import com.meteomontana.android.ui.components.blockTouchesBelow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.meteomontana.android.navigation.Routes
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.screens.radar.RadarScreen
import com.meteomontana.android.ui.screens.weather.WeatherScreen

/** Primera pestaña: la capa TIEMPO y la capa RADAR (mapa a pantalla completa), con su conmutador. */
@Composable
internal fun WeatherRadarTab(
    weatherShowsRadar: Boolean,
    radarVisited: Boolean,
    /** La pestaña está a la vista (seleccionada y sin nada abierto encima). */
    weatherVisible: Boolean,
    onShowRadar: (Boolean) -> Unit,
    openSheet: (String) -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        // ── Capa TIEMPO ──
        Box(
            Modifier.fillMaxSize()
                .zIndex(if (!weatherShowsRadar) 1f else 0f)
                .graphicsLayer { alpha = if (!weatherShowsRadar) 1f else 0f }
                .blockTouchesBelow()
        ) {
            com.meteomontana.android.ui.guide.GuideHost("weather") {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                WeatherRadarToggle(
                    showRadar = false,
                    onSelect = { onShowRadar(it) },
                    modifier = Modifier.padding(top = 8.dp).guideTarget("weather.toggle")
                )
                WeatherScreen(
                    onDayClick = { schoolId, lat, lon, idx ->
                        if (schoolId != null) openSheet(Routes.dayDetail(schoolId, idx))
                        else openSheet(Routes.dayDetailByLocation(lat, lon, idx))
                    },
                    visible = weatherVisible && !weatherShowsRadar
                )
            }
            }
        }
        // ── Capa RADAR (mapa a pantalla completa) ──
        if (radarVisited) {
            Box(
                Modifier.fillMaxSize()
                    .zIndex(if (weatherShowsRadar) 1f else 0f)
                    .graphicsLayer { alpha = if (weatherShowsRadar) 1f else 0f }
                    .blockTouchesBelow()
            ) {
                RadarScreen(onSchoolDetail = { id ->
                    openSheet(Routes.schoolDetail(id))
                })
                WeatherRadarToggle(
                    showRadar = true,
                    onSelect = { onShowRadar(it) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 8.dp)
                        .zIndex(2f)
                )
            }
        }
    }
}
