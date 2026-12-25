package com.meteomontana.android.ui.screens.radar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.domain.util.WeatherFrames
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.ui.components.LocalTabBarInset
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingMapControls
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.MapControl
import com.meteomontana.android.ui.components.floating.StatusBarShade
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.pinmap.MapRaster
import com.meteomontana.android.ui.components.pinmap.PinMap
import com.meteomontana.android.ui.components.pinmap.PinMapPadding
import com.meteomontana.android.ui.components.OnTabReselect
import com.meteomontana.android.ui.components.pinmap.PinMapState
import com.meteomontana.android.ui.components.pinmap.rememberPinMapState
import com.meteomontana.android.ui.components.SlimSlider
import com.meteomontana.android.ui.components.rainBlue
import com.meteomontana.android.ui.components.rememberUserLocation
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.weather.LiftBubble
import com.meteomontana.android.ui.screens.weather.WeatherPinPainter
import com.meteomontana.android.ui.screens.weather.WeatherPins
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import kotlin.math.roundToInt

private const val MY_ZOOM = 9.0

/** Lo que se elige mirando el radar. */
private class RadarLook {
    var showSchools by mutableStateOf(true)
    var strength by mutableFloatStateOf(1f)
    var tuning by mutableStateOf(false)
    var school by mutableStateOf<School?>(null)
}

/** El mapa entero con la lluvia de AEMET encima y, abajo, el mando para pasar las horas de hoy o de ayer. */
@Composable
fun RadarScreen(visible: Boolean, header: @Composable () -> Unit, onSchool: (String) -> Unit, viewModel: RadarViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(visible) { if (visible) viewModel.refresh() }
    val playback = rememberRadarPlayback(state, visible)
    val map = rememberPinMapState()
    OnTabReselect { map.home() }
    val me = rememberUserLocation()
    val look = remember { RadarLook() }
    var expanded by rememberSaveable { mutableStateOf(true) }
    val density = LocalDensity.current
    val bottomInset = LocalTabBarInset.current
    var topHeight by remember { mutableStateOf(0.dp) }
    var cardHeight by remember { mutableStateOf(0.dp) }
    if (visible) LiftBubble(cardHeight)
    BackHandler(visible && look.school != null) { look.school = null }

    Box(Modifier.fillMaxSize()) {
        RadarMap(state, state.frames.getOrNull(playback.position), look, map, me, topHeight, bottomInset + cardHeight)
        StatusBarShade()
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.onSizeChanged { topHeight = with(density) { it.height.toDp() } }.statusBarsPadding().padding(top = 6.dp, bottom = 8.dp)) { header() }
            Row(Modifier.align(Alignment.End).padding(end = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (look.tuning) StrengthPanel(look.strength) { look.strength = it }
                RadarControls(look, map, me)
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = Floating.Side).padding(bottom = bottomInset + Floating.Gap)
                .onSizeChanged { cardHeight = with(density) { it.height.toDp() } + Floating.Gap },
            verticalArrangement = Arrangement.spacedBy(Floating.Gap)
        ) {
            look.school?.let { school -> RadarSchoolCard(school, onOpen = { onSchool(school.id) }, onClose = { look.school = null }) }
            RadarPlayer(state, playback, expanded, onExpand = { expanded = it }, onDay = viewModel::choose, onRetry = viewModel::retry)
        }
    }
}

@Composable
private fun RadarMap(state: RadarUiState, frame: RadarFrameUi?, look: RadarLook, map: PinMapState, me: UserLocation?, top: Dp, bottom: Dp) {
    val context = LocalContext.current
    val painter = remember(context) { WeatherPinPainter(context) }
    val pins = remember(state.onMap, look.showSchools) { if (look.showSchools) WeatherPins.radar(state.onMap) else emptyList() }
    PinMap(
        pins, painter, map, onSelect = { id -> look.school = state.onMap.schools.firstOrNull { it.id == id } }, modifier = Modifier.fillMaxSize(),
        userLat = me?.lat, userLon = me?.lon, frame = WeatherFrames.spain.takeIf { top > 0.dp && bottom > 0.dp }, frameKey = "spain",
        padding = PinMapPadding(top, bottom, sides = 6.dp),
        raster = state.bounds?.let { b -> MapRaster(b.north, b.south, b.east, b.west, frame?.bitmap, look.strength) },
        onTapEmpty = { look.school = null; look.tuning = false }
    )
}

@Composable
private fun RadarControls(look: RadarLook, map: PinMapState, me: UserLocation?) {
    val on = MaterialTheme.colorScheme.primary
    val controls = listOfNotNull(
        MapControl(CumbreIcons.Layers, stringResource(R.string.fl_map_layers), { map.satellite = !map.satellite }),
        MapControl(CumbreIcons.Pin, stringResource(R.string.rt_show_schools), { look.showSchools = !look.showSchools; look.school = null }, tint = on.takeIf { look.showSchools }),
        MapControl(Icons.Outlined.WaterDrop, stringResource(R.string.rt_rain_strength), { look.tuning = !look.tuning }, tint = rainBlue()),
        me?.let { MapControl(CumbreIcons.Location, stringResource(R.string.fl_my_location), { map.flyTo(it.lat, it.lon, MY_ZOOM) }, tint = rainBlue()) }
    )
    FloatingMapControls(controls)
}

/** Cuánto se ve la lluvia sobre el mapa. */
@Composable
private fun StrengthPanel(value: Float, onChange: (Float) -> Unit) = Column(Modifier.width(200.dp).floatingCard().padding(horizontal = 14.dp, vertical = 10.dp)) {
    Text(
        "${stringResource(R.string.rt_rain_strength)} · ${(value * 100).roundToInt()}\u00A0%", color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, platformStyle = NoFontPadding)
    )
    SlimSlider(value, onChange, 0.2f..1f)
}

@Composable
private fun RadarSchoolCard(school: School, onOpen: () -> Unit, onClose: () -> Unit) = Row(
    Modifier.fillMaxWidth().floatingCard().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically
) {
    Column(Modifier.weight(1f)) {
        Text(school.name, color = MaterialTheme.colorScheme.onBackground,
            style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, platformStyle = NoFontPadding))
        school.region?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp, platformStyle = NoFontPadding)) }
    }
    FloatingPill(stringResource(R.string.rt_open_school), onOpen, active = true)
    IconButton(onClick = onClose) {
        Icon(CumbreIcons.Close, stringResource(com.meteomontana.android.core.ui.R.string.common_close), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
