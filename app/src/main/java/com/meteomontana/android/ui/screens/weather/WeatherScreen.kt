package com.meteomontana.android.ui.screens.weather

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.domain.util.WeatherFrames
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.LocalBubbleLift
import com.meteomontana.android.ui.components.LocalTabBarInset
import com.meteomontana.android.ui.components.OnTabReselect
import com.meteomontana.android.ui.components.TodayStage
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingMapControls
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.MapControl
import com.meteomontana.android.ui.components.floating.StatusBarShade
import com.meteomontana.android.ui.components.pinmap.PinMap
import com.meteomontana.android.ui.components.pinmap.PinMapPadding
import com.meteomontana.android.ui.components.pinmap.PinMapState
import com.meteomontana.android.ui.components.pinmap.rememberPinMapState
import com.meteomontana.android.ui.components.rainBlue
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.schools.explore.rememberLocationAccess

/** A dónde se va desde Tiempo. */
class WeatherExits(
    val onDay: (schoolId: String?, lat: Double, lon: Double, dayIndex: Int) -> Unit,
    val onSchool: (String) -> Unit,
    val onStone: (schoolId: String, blockId: String) -> Unit
)

/**
 * Tiempo: el mapa detrás, el sitio elegido arriba y su previsión en la tarjeta. Tocar una escuela del mapa la elige.
 * [visible]: la pestaña está a la vista; al volver a ella se refresca sin perder lo elegido.
 */
@Composable
fun WeatherScreen(visible: Boolean, exits: WeatherExits, header: @Composable () -> Unit, viewModel: WeatherViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val access = rememberLocationAccess(onGranted = {})
    LaunchedEffect(visible, access.granted) { if (visible) viewModel.refresh() }

    var stage by rememberSaveable { mutableStateOf(TodayStage.HOURS) }
    BackHandler(visible && stage == TodayStage.FULL) { stage = TodayStage.HOURS }
    val map = rememberPinMapState()
    OnTabReselect { stage = TodayStage.HOURS; map.home() }
    val density = LocalDensity.current
    val bottomInset = LocalTabBarInset.current
    var topHeight by remember { mutableStateOf(0.dp) }
    var cardHeight by remember { mutableStateOf(0.dp) }
    if (visible) LiftBubble(if (stage == TodayStage.FULL) null else cardHeight)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        WeatherMap(state, map, topHeight, bottomInset + cardHeight, ready = topHeight > 0.dp && cardHeight > 0.dp) { pin ->
            val stone = WeatherPins.stoneIdOf(pin)
            val school = state.onMap.schools.firstOrNull { it.id == pin }
            if (stone != null) state.place?.let { exits.onStone(it.id, stone) } else if (school != null) viewModel.choose(WeatherPlace(school.id, school.name))
        }
        StatusBarShade()
        Column(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().onSizeChanged { topHeight = with(density) { it.height.toDp() } }.statusBarsPadding()
                    .padding(top = 6.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(Floating.Gap)
            ) {
                header()
                PlaceChips(state, viewModel::choose)
            }
            if (stage != TodayStage.FULL) Box(Modifier.align(Alignment.End).padding(end = 10.dp)) {
                WeatherMapControls(map) {
                    viewModel.choose(null)
                    if (state.me == null) access.request()
                }
            }
        }
        WeatherCard(
            state, stage, maxHeight = (maxHeight - topHeight - bottomInset - Floating.Gap).coerceAtLeast(MIN_CARD),
            actions = WeatherCardActions(
                onStage = { stage = it },
                onDay = { day -> state.forecast?.let { exits.onDay(state.place?.id, it.lat, it.lon, day) } },
                onOpenSchool = state.place?.let { place -> { exits.onSchool(place.id) } },
                onRetry = viewModel::retry,
                onAskPermission = access::request
            ),
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = Floating.Side).padding(bottom = bottomInset + Floating.Gap)
                .onSizeChanged { cardHeight = with(density) { it.height.toDp() } + Floating.Gap }
        )
    }
}

private val MIN_CARD = 160.dp

/** La burbuja de Cumbri, encima de la tarjeta; con la tarjeta entera ([height] null) se aparta del todo. */
@Composable
internal fun LiftBubble(height: Dp?) {
    val lift = LocalBubbleLift.current
    LaunchedEffect(height) { lift.value = height ?: Dp.Unspecified }
}

@Composable
private fun WeatherMap(state: WeatherUiState, map: PinMapState, top: Dp, bottom: Dp, ready: Boolean, onPin: (String) -> Unit) {
    val context = LocalContext.current
    val painter = remember(context) { WeatherPinPainter(context) }
    val pins = remember(state.onMap, state.stones, state.place, state.forecast) { WeatherPins.weather(state) }
    val place = state.place
    val school = place?.let { p -> state.onMap.schools.firstOrNull { it.id == p.id } }
    val frame = remember(place, school, state.stones, state.me) {
        if (place == null) state.me?.let { WeatherFrames.aroundMe(it.lat, it.lon) } else school?.let { WeatherFrames.aroundSchool(it.lat, it.lon, state.stones) }
    }
    PinMap(
        pins, painter, map, onPin, Modifier.fillMaxSize(), userLat = state.me?.lat, userLon = state.me?.lon,
        frame = frame.takeIf { ready }, frameKey = "${state.picks}|${place?.id}|${place != null && state.stones.isNotEmpty()}",
        padding = PinMapPadding(top, bottom, sides = PinMapPadding.BESIDE_BUTTONS)
    )
}

/** «Tu ubicación» y las favoritas. */
@Composable
private fun PlaceChips(state: WeatherUiState, onChoose: (WeatherPlace?) -> Unit) {
    // Elegida en el mapa y sin ser favorita: también sale, para que se vea qué se está mirando.
    val picked = state.place?.takeIf { p -> state.favorites.none { it.id == p.id } }
    val places = state.favorites.map { WeatherPlace(it.id, it.name) } + listOfNotNull(picked)
    val row = rememberLazyListState()
    LaunchedEffect(state.place?.id, places.size) {
        val at = places.indexOfFirst { it.id == state.place?.id }
        if (at >= 0 || state.place == null) row.animateScrollToItem((at + 1).coerceAtLeast(0))
    }
    LazyRow(
        Modifier.fillMaxWidth().guideTarget("weather.chips"), state = row,
        contentPadding = PaddingValues(horizontal = Floating.Side, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "here") {
            FloatingPill(stringResource(R.string.weather_your_location), { onChoose(null) }, active = state.place == null, leading = CumbreIcons.Location, minHeight = 36.dp)
        }
        items(places, key = { it.id }) { p -> FloatingPill(p.name, { onChoose(p) }, active = p.id == state.place?.id, minHeight = 36.dp) }
    }
}

@Composable
private fun WeatherMapControls(map: PinMapState, onMe: () -> Unit) = FloatingMapControls(
    listOf(
        MapControl(CumbreIcons.Plus, stringResource(R.string.rt_zoom_in), { map.zoomBy(1.0) }),
        MapControl(CumbreIcons.Minus, stringResource(R.string.rt_zoom_out), { map.zoomBy(-1.0) }),
        MapControl(CumbreIcons.Location, stringResource(R.string.fl_my_location), onMe, tint = rainBlue())
    )
)
