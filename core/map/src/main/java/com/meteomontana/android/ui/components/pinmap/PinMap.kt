package com.meteomontana.android.ui.components.pinmap

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import android.graphics.RectF
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import com.meteomontana.android.data.map.MapStyles
import com.meteomontana.android.data.map.newMapView
import com.meteomontana.android.domain.util.GeoFrame
import com.meteomontana.android.ui.components.MapViewLifecycleEffect
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.geojson.Point

private const val SPAIN_LAT = 40.4
private const val SPAIN_LON = -3.7

/** Media anchura del dedo, en dp: se busca el punto más cercano dentro de ese cuadrado. */
private const val TOUCH_DP = 20f

/**
 * Mapa de puntos de toda la app (escuelas, vías, rocódromos y quedadas): uno solo, siempre abierto y detrás de las tarjetas.
 *
 * Los puntos son una capa nativa: al mover o hacer zoom no se rehace nada, y cambiar de selección solo actualiza la fuente.
 * No sabe qué representa cada punto; quien lo usa le da los [pins], quien los dibuja y qué encuadrar.
 *
 * @param raster imagen que va entre el mapa y los puntos (la lluvia del radar).
 * @param frame qué encuadrar; se repite solo cuando cambia [frameKey].
 */
@Composable
fun PinMap(
    pins: List<MapPin>,
    painter: PinPainter,
    state: PinMapState,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    userLat: Double? = null,
    userLon: Double? = null,
    frame: GeoFrame? = null,
    frameKey: String = "",
    padding: PinMapPadding = PinMapPadding(),
    clustered: Boolean = false,
    raster: MapRaster? = null,
    onTapEmpty: () -> Unit = {}
) {
    val density = LocalDensity.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val mapView = remember { mutableStateOf<MapView?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var idle by remember { mutableIntStateOf(0) }
    val painterNow by rememberUpdatedState(painter)
    val selectNow by rememberUpdatedState(onSelect)
    val tapEmptyNow by rememberUpdatedState(onTapEmpty)
    val pinsNow by rememberUpdatedState(pins)

    SideEffect {
        with(density) {
            state.paddingPx = intArrayOf(
                padding.sides.roundToPx(), (padding.top + padding.breath).roundToPx(), padding.sides.roundToPx(), (padding.bottom + padding.breath).roundToPx()
            )
        }
    }
    SideEffect { if (frame != null) state.ask(frame) }
    MapViewLifecycleEffect(mapView) { state.map = null; style = null }

    Box(modifier) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            buildMapView(
                context, state,
                paint = { painterNow.paint(it) },
                onIdle = { idle++ },
                onTap = { map, point ->
                    when (val hit = hitTest(map, point, TOUCH_DP * density.density)) {
                        null -> tapEmptyNow()
                        else -> if (hit.clusterAt != null) state.zoomIn(hit.clusterAt.latitude, hit.clusterAt.longitude) else hit.id?.let(selectNow)
                    }
                }
            ).also { mapView.value = it }
        }
    )
        // El crédito que piden el mapa y las fotos de satélite, siempre dentro de la parte libre.
        Text(
            if (state.satellite) "MapLibre · Esri" else "MapLibre · © OpenStreetMap",
            Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = (padding.bottom - 14.dp).coerceAtLeast(2.dp)),
            color = if (state.satellite || dark) Color.White else Color(0xFF5A574F),
            style = TextStyle(fontSize = 10.sp, shadow = if (state.satellite) Shadow(Color.Black.copy(alpha = 0.7f), blurRadius = 4f) else null)
        )
    }

    LaunchedEffect(state.map, state.satellite, dark, clustered) {
        val map = state.map ?: return@LaunchedEffect
        style = null
        map.setStyle(Style.Builder().fromJson(styleJson(state.satellite, dark))) { loaded ->
            installPinLayers(loaded, clustered)
            style = loaded
        }
    }
    LaunchedEffect(style, pins) { style?.takeIf { it.isFullyLoaded }?.let { updatePins(it, pins) } }
    RasterEffects(style, raster)
    LaunchedEffect(style, userLat, userLon) { style?.takeIf { it.isFullyLoaded }?.let { updateUser(it, userLat, userLon) } }
    LaunchedEffect(state.map, frameKey, frame != null) {
        if (state.map == null || frame == null || state.fittedKey == frameKey) return@LaunchedEffect
        val first = state.fittedKey == null
        // Al volver a la pantalla no se encuadra otra vez ([PinMapState.fittedKey] sobrevive): se respeta dónde estaba el usuario.
        // Una cámara guardada sin haber encuadrado nunca es solo la de arranque, de antes de que llegaran los datos.
        state.fittedKey = frameKey
        state.fit(frame, animate = !first)
    }
    // La parte libre cambia (pantalla completa, días desplegados): lo que estaba centrado sigue centrado.
    var centredFor by remember { mutableStateOf(padding) }
    LaunchedEffect(padding) {
        val shift = with(density) { ((padding.top - centredFor.top) - (padding.bottom - centredFor.bottom)).toPx() / 2f }
        centredFor = padding
        if (state.fittedKey == null || shift == 0f) return@LaunchedEffect
        // Desplazar corta el viaje que estuviera en marcha: con algo encuadrado se encuadra otra vez, ya en el sitio nuevo.
        val held = state.holding
        when {
            held != null -> state.fit(held)
            state.aim != null -> state.aimAgain()
            else -> runCatching { state.map?.scrollBy(0f, shift, 300) }
        }
    }
    LaunchedEffect(idle, pins, padding) {
        val map = state.map ?: return@LaunchedEffect
        val view = mapView.value ?: return@LaunchedEffect
        val limit = view.height - with(density) { padding.bottom.toPx() }
        state.hiddenBelow = pinsNow.count {
            val p = map.projection.toScreenLocation(LatLng(it.lat, it.lon))
            p.y > limit && p.y < view.height && p.x > 0 && p.x < view.width
        }
    }
}

private fun styleJson(satellite: Boolean, dark: Boolean): String = when {
    satellite -> MapStyles.satellitePaper
    dark -> MapStyles.darkPaper
    else -> MapStyles.osmPaper
}

private fun buildMapView(
    context: Context,
    state: PinMapState,
    paint: (String) -> android.graphics.Bitmap?,
    onIdle: () -> Unit,
    onTap: (MapLibreMap, LatLng) -> Unit
): MapView = newMapView(context).apply {
    onCreate(null)
    getMapAsync { map ->
        map.uiSettings.apply {
            isTiltGesturesEnabled = false
            isRotateGesturesEnabled = false
            isCompassEnabled = false
            isLogoEnabled = false
            isAttributionEnabled = false
        }
        map.cameraPosition = state.savedCamera
            ?: CameraPosition.Builder().target(LatLng(SPAIN_LAT, SPAIN_LON)).zoom(START_ZOOM).build()
        // Cada dibujo se crea cuando hace falta por primera vez: con 190 escuelas, solo los que están a la vista.
        addOnStyleImageMissingListener { key ->
            val style = map.style ?: return@addOnStyleImageMissingListener
            paint(key)?.let { style.addImage(key, it) }
        }
        map.addOnCameraMoveStartedListener { reason ->
            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) state.letGo()
        }
        map.addOnCameraIdleListener { state.savedCamera = map.cameraPosition; state.zoom = map.cameraPosition.zoom; onIdle() }
        map.addOnMapClickListener { onTap(map, it); true }
        state.map = map
    }
    onStart()
    onResume()
}

private class Hit(val id: String?, val clusterAt: LatLng?)

/** El punto pulsado: de los que caen bajo el dedo, el más cercano a la yema. */
private fun hitTest(map: MapLibreMap, at: LatLng, radius: Float): Hit? {
    val p = map.projection.toScreenLocation(at)
    val found = map.queryRenderedFeatures(RectF(p.x - radius, p.y - radius, p.x + radius, p.y + radius), PINS_LAYER)
    val nearest = found.mapNotNull { f -> (f.geometry() as? Point)?.let { f to LatLng(it.latitude(), it.longitude()) } }
        .minByOrNull { (_, ll) ->
            val s = map.projection.toScreenLocation(ll)
            (s.x - p.x) * (s.x - p.x) + (s.y - p.y) * (s.y - p.y)
        } ?: return null
    return if (nearest.first.hasProperty("point_count")) Hit(null, nearest.second) else Hit(nearest.first.getStringProperty(ID), null)
}
