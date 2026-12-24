package com.meteomontana.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.meteomontana.android.R
import com.meteomontana.android.navigation.Routes
import com.meteomontana.android.ui.components.HelpIcon
import com.meteomontana.android.ui.components.blockTouchesBelow
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingSegment
import com.meteomontana.android.ui.components.floating.FloatingSegmented
import com.meteomontana.android.ui.components.floating.floatingBar
import com.meteomontana.android.ui.guide.GuideHost
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.screens.radar.RadarScreen
import com.meteomontana.android.ui.screens.weather.WeatherExits
import com.meteomontana.android.ui.screens.weather.WeatherScreen

/**
 * Primera pestaña: Tiempo y Radar, cada uno con su mapa. Los dos siguen vivos al cambiar (el radar desde que se abre por
 * primera vez), así que volver no recarga ni parpadea. [visible]: la pestaña está a la vista y sin nada encima.
 */
@Composable
internal fun WeatherRadarTab(showRadar: Boolean, visible: Boolean, onShowRadar: (Boolean) -> Unit, openSheet: (String) -> Unit) {
    var radarOpened by remember { mutableStateOf(showRadar) }
    LaunchedEffect(showRadar) { if (showRadar) radarOpened = true }
    Box(Modifier.fillMaxSize()) {
        Layer(shown = !showRadar) {
            GuideHost("weather") {
                WeatherScreen(
                    visible = visible && !showRadar, header = { TabHeader(false, onShowRadar) },
                    exits = WeatherExits(
                        onDay = { school, lat, lon, day -> openSheet(if (school != null) Routes.dayDetail(school, day) else Routes.dayDetailByLocation(lat, lon, day)) },
                        onSchool = { openSheet(Routes.schoolDetail(it)) },
                        onStone = { school, stone -> openSheet(Routes.schoolDetail(school, blockId = stone)) }
                    )
                )
            }
        }
        if (radarOpened) Layer(shown = showRadar) {
            RadarScreen(visible = visible && showRadar, header = { TabHeader(true, onShowRadar) }, onSchool = { openSheet(Routes.schoolDetail(it)) })
        }
    }
}

/** Una de las dos capas: la que no se ve tampoco se toca ni la lee el lector de pantalla. */
@Composable
private fun Layer(shown: Boolean, content: @Composable () -> Unit) = Box(
    Modifier.fillMaxSize().zIndex(if (shown) 1f else 0f).graphicsLayer { alpha = if (shown) 1f else 0f }.blockTouchesBelow()
        .then(if (shown) Modifier else Modifier.clearAndSetSemantics {})
) { content() }

@Composable
private fun TabHeader(showRadar: Boolean, onShowRadar: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = Floating.Side), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
) {
    FloatingSegmented(
        listOf(FloatingSegment(false, stringResource(R.string.weather_toggle_weather)), FloatingSegment(true, stringResource(R.string.weather_toggle_radar))),
        showRadar, onShowRadar, Modifier.weight(1f).guideTarget("weather.toggle")
    )
    Box(Modifier.floatingBar()) { HelpIcon("weather") }
}
