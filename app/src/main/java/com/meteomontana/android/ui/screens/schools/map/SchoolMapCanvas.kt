package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.domain.util.CameraSpot
import com.meteomontana.android.domain.util.SectorLabel
import com.meteomontana.android.domain.util.StonePlace
import com.meteomontana.android.domain.util.PlacePin
import com.meteomontana.android.ui.screens.propose.ProposeStep
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Image
import android.annotation.SuppressLint
import androidx.annotation.DrawableRes
import android.content.Context
import android.view.Gravity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.usecase.map.GeoPoint
import com.meteomontana.android.domain.usecase.map.SectorAreas
import com.meteomontana.android.domain.usecase.map.SectorAreasCache
import com.meteomontana.android.ui.components.MapViewLifecycleEffect
import com.meteomontana.android.ui.components.floating.MapInsets
import com.meteomontana.android.ui.components.rememberDeviceHeading
import com.meteomontana.android.data.map.newMapView
import kotlinx.coroutines.delay
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/** Todo lo que el mapa pinta en un momento dado. Va junto para que los avisos de MapLibre lean siempre lo último. */
private class Scene(
    val markers: List<Block>,
    val user: UserLocation?,
    val headingDeg: Float?,
    val wall: List<Pair<Double, Double>>,
    val spread: Map<String, GeoPoint>,
    val names: List<SectorName>
)

/**
 * El mapa de la escuela, de borde a borde. Solo pinta y avisa de los toques; lo que flota encima son otras piezas.
 * [insets] = franjas tapadas: el encuadre se hace dentro de lo que queda libre.
 */
@Composable
internal fun SchoolMapCanvas(
    state: SchoolMapState,
    school: School,
    blocks: List<Block>,
    user: UserLocation?,
    insets: MapInsets,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val placer = remember { MarkerPlacer() }
    val areaCache = remember(school.id) { SectorAreasCache() }
    val heading = rememberDeviceHeading()
    val schoolMarker = remember(school.id, school.name) { schoolMarker(school) }
    val markers = remember(blocks, schoolMarker, state.collapsedSectors, state.hiddenTypes) { listOf(schoolMarker) + state.visible(blocks) }
    val wall = if (state.edit.tracing) state.edit.preview else state.proposal.wall
    // Con todas, también las filtradas: si no, al filtrar cambiarían de sitio.
    val spread = remember(blocks) { StonePlace.spread(blocks) }
    val names = remember(markers, blocks) {
        markers.filter { it.type.equals("ZONE", true) && it.name.isNotBlank() }.map { s ->
            val hidden = if (s.id in state.collapsedSectors) blocks.count { it.sectorBlockId == s.id } else 0
            SectorName(SectorLabel.of(s.name, hidden), s.lat, s.lon)
        }
    }
    val scene = rememberUpdatedState(Scene(markers, user, heading, wall, spread, names))
    val allBlocks = rememberUpdatedState(blocks)

    fun paint(map: MapLibreMap) {
        val s = scene.value
        val zoom = map.cameraPosition.zoom
        // Colocando algo hace falta ver cada piedra con su número.
        val areas = if (SectorAreas.isFar(zoom) && !state.placing) areaCache.of(state.visible(allBlocks.value), allBlocks.value, zoom, GeoPoint(school.lat, school.lon), state.whole) else null
        state.areas = areas
        val names = areas?.mapNotNull { a -> a.name?.let { SectorName(it, a.label.lat, a.label.lon, a.count) } } ?: s.names.takeIf { zoom >= SectorLabel.MIN_ZOOM }.orEmpty()
        placer.place(context, map, s.markers, state.proposal.ghost, s.user, s.wall, s.headingDeg, s.spread, names, areas) { tapped ->
            // Señalando algo, tocar una piedra es señalar ahí: abrir su ficha taparía lo que se está haciendo.
            when {
                state.edit.tracing -> state.edit.addPoint(tapped.lat, tapped.lon)
                state.proposal.onMap -> state.proposal.tapMarker(tapped, SchoolMapState.SCHOOL_MARKER)
                else -> state.tap(tapped, allBlocks.value)
            }
        }
    }

    var styles by remember { mutableIntStateOf(0) }
    LaunchedEffect(state.map, state.proposal.ghost, markers, wall, user, heading, styles, state.placing, state.whole) {
        val map = state.map ?: return@LaunchedEffect
        paint(map)
        delay(150)
        placer.raise(map)
    }
    RepaintOnZoom(state.map, isEmpty = { scene.value.markers.isEmpty() }, paint = ::paint)
    MapViewLifecycleEffect(remember(state) { state.viewHolder() }) { state.map = null }

    val density = LocalDensity.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    val frame = with(density) { MapFrame(insets.top.roundToPx(), insets.bottom.roundToPx(), 40.dp.roundToPx(), size.width, size.height, density.density) }
    var framed by remember(state.map) { mutableStateOf(false) }
    // Colocando algo, el mapa no se mueve solo: se perdería el sitio que se estaba mirando.
    LaunchedEffect(state.placing) { if (state.placing) state.handled = true }
    LaunchedEffect(state.map, frame) {
        val map = state.map ?: return@LaunchedEffect
        state.frame = frame
        map.uiSettings.setCompassMargins(with(density) { 12.dp.roundToPx() }, frame.top + with(density) { 8.dp.roundToPx() }, 0, 0)
        // El primer encuadre espera a que se sepa cuánto tapan los controles: si no, saldría descentrado.
        // Hasta que alguien toca algo se reajusta (el tiempo llega después y la tarjeta crece); luego, nunca más solo.
        // Si se llega ya colocando (con la foto hecha fuera), el mapa es de la punta: se encuadra al acabar.
        if (frame.top == 0 || size == IntSize.Zero || state.placing || (framed && state.handled)) return@LaunchedEffect
        fitSchoolBoundsCameraUpdate(scene.value.markers, scene.value.user, frame)?.let { state.showWhole(it, animated = false) }
        framed = true
    }
    LaunchedEffect(state.map) {
        state.map?.addOnCameraIdleListener(state::moved)
        state.map?.addOnCameraMoveStartedListener { reason -> if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) state.handled = true }
    }
    ReframeOnFilterChange(state, blocks)
    FrameWhenStonesArrive(state, blocks, ready = framed)
    LaunchedEffect(state.style) {
        state.map?.setStyle(Style.Builder().fromJson(styleJsonFor(state.style))) { styles++ }
    }
    // Antes de que la punta mueva el mapa: hay que apuntar de dónde sale.
    LaunchedEffect(state.map, state.proposal.onMap, state.proposal.step is ProposeStep.Sent, state.proposal.open) { state.followPlacing() }
    PlaceUnderPin(state, school, user, blocks)

    Box(modifier.onSizeChanged { size = it }) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c -> createMapView(c, state, school, blocks = { allBlocks.value }, onReady = ::paint) }
        )
        // La punta del pin marca el centro exacto: la imagen va entera por encima de él.
        if (state.proposal.pinned) Image(
            painterResource(placePinArt(state.proposal.pin)), stringResource(R.string.pr_pin), Modifier.align(Alignment.Center).height(PIN_HEIGHT).offset(y = -PIN_HEIGHT / 2)
        )
    }
}

private val PIN_HEIGHT = 48.dp

/** El dibujo de cada pin; todos tienen el mismo tamaño y la punta en el mismo sitio. */
@DrawableRes
internal fun placePinArt(pin: PlacePin): Int = when (pin) {
    PlacePin.STONE -> R.drawable.ic_map_pin
    PlacePin.PARKING -> R.drawable.ic_map_place_parking
    PlacePin.SECTOR -> R.drawable.ic_map_place_sector
    PlacePin.SCHOOL -> R.drawable.ic_map_school
}

/** Mientras se coloca algo, el centro del mapa es el sitio: se le cuenta a la propuesta y se va a donde ella pida. */
@Composable
private fun PlaceUnderPin(state: SchoolMapState, school: School, user: UserLocation?, blocks: List<Block>) {
    val proposal = state.proposal
    fun report(map: MapLibreMap) { map.cameraPosition.target?.let { proposal.pointAt(it.latitude, it.longitude, map.cameraPosition.zoom) } }
    LaunchedEffect(state.map) { state.map?.let { map -> map.addOnCameraMoveListener { if (proposal.pinned) report(map) } } }
    LaunchedEffect(state.map, proposal.pinned) {
        val map = state.map ?: return@LaunchedEffect
        if (!proposal.pinned || proposal.aim != null) return@LaunchedEffect
        val at = map.cameraPosition
        val center = at.target ?: return@LaunchedEffect
        StonePlace.startingPoint(user, school, CameraSpot(center.latitude, center.longitude, at.zoom, at.bearing), blocks).let { proposal.startAt(it.lat, it.lon) }
    }
    LaunchedEffect(state.map, proposal.aim) {
        val map = state.map ?: return@LaunchedEffect
        proposal.aim?.let { state.centerOn(it) { proposal.arrived(); report(map) } }
    }
}

/** Marcador de la escuela: sirve para proponer moverla entera. */
private fun schoolMarker(school: School) = Block(
    id = SchoolMapState.SCHOOL_MARKER, schoolId = school.id, type = "SCHOOL", name = school.name, lat = school.lat, lon = school.lon,
    photoPath = null, description = null, createdByUid = "", createdAt = "", lines = emptyList()
)

@SuppressLint("ClickableViewAccessibility")
private fun createMapView(context: Context, state: SchoolMapState, school: School, blocks: () -> List<Block>, onReady: (MapLibreMap) -> Unit): MapView =
    newMapView(context).apply {
        onCreate(null)
        state.view = this
        getMapAsync { map ->
            map.cameraPosition = CameraPosition.Builder().target(LatLng(school.lat, school.lon)).zoom(15.0).build()
            map.setStyle(Style.Builder().fromJson(styleJsonFor(state.style))) { onReady(map) }
            map.uiSettings.apply {
                isTiltGesturesEnabled = false
                isLogoEnabled = false
                isAttributionEnabled = false
                // Sale al girar el mapa; tocarla vuelve al norte. La de serie es una flecha que no se ve sobre el satélite.
                isCompassEnabled = true
                setCompassFadeFacingNorth(true)
                setCompassGravity(Gravity.TOP or Gravity.START)
                ContextCompat.getDrawable(context, R.drawable.ic_brujula_mapa)?.let { setCompassImage(it) }
            }
            map.addOnMapClickListener { point ->
                val flow = state.proposal
                when {
                    state.edit.tracing -> { state.edit.addPoint(point.latitude, point.longitude); true }
                    flow.onMap -> { flow.tapMap(point.latitude, point.longitude); true }
                    else -> { state.pointed = null; state.tapArea(point.latitude, point.longitude, blocks()) }
                }
            }
            state.map = map
        }
        onStart()
        onResume()
    }

/**
 * Las zonas de los sectores dependen del zoom, así que se repinta al cambiarlo. De paso vigila que el SDK no haya perdido los
 * marcadores: pasa si un repintado coincide con un gesto.
 */
@Composable
private fun RepaintOnZoom(map: MapLibreMap?, isEmpty: () -> Boolean, paint: (MapLibreMap) -> Unit) {
    LaunchedEffect(map) {
        map ?: return@LaunchedEffect
        var last = map.cameraPosition.zoom
        map.addOnCameraIdleListener {
            val zoom = map.cameraPosition.zoom
            if (SectorAreas.isFar(zoom) != SectorAreas.isFar(last) || (SectorAreas.isFar(zoom) && kotlin.math.abs(zoom - last) > SectorAreas.ZOOM_STEP) || (map.annotations.isEmpty() && !isEmpty())) { last = zoom; paint(map) }
        }
    }
}

/** Las piedras llegan después que el mapa: la primera vez que hay, se encuadran. */
@Composable
private fun FrameWhenStonesArrive(state: SchoolMapState, blocks: List<Block>, ready: Boolean) {
    var done by remember { mutableStateOf(blocks.isNotEmpty()) }
    LaunchedEffect(blocks.isNotEmpty(), ready) {
        if (done || blocks.isEmpty() || !ready) return@LaunchedEffect
        done = true
        delay(50)
        if (state.litPlace == null && !state.placing) fitSchoolBoundsCameraUpdate(blocks, null, state.frame)?.let { state.showWhole(it, animated = false) }
    }
}
