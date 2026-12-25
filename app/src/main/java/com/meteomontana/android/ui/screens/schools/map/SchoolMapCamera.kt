package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.data.map.MapStyles
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.usecase.map.GeoBounds
import com.meteomontana.android.domain.usecase.map.MapFrameRoom
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import com.meteomontana.android.domain.util.Geo

// Estilos del mapa de una escuela (satélite/topográfico), zooms y encuadre inicial.


internal enum class MapStyleOption(val labelResId: Int) {
    SATELLITE(R.string.map_satellite),
    TOPO(R.string.map_topo)
}

internal fun styleJsonFor(style: MapStyleOption): String = when (style) {
    MapStyleOption.SATELLITE -> MapStyles.satellitePaper
    MapStyleOption.TOPO      -> MapStyles.topoPaper
}

/**
 * Tu posición solo entra en el encuadre inicial si ya estás entre las piedras. Con 20 km, abrir una escuela a 7 km desde casa las
 * dejaba todas amontonadas en una esquina (iOS encuadra solo las piedras).
 */
internal const val MAX_USER_LOCATION_INCLUDE_KM = 1.0

// ── Cuánto se acerca el mapa al tocar algo ───────────────────────────────────
// Son MÍNIMOS, nunca máximos: si el usuario ya está más cerca, se respeta su
// zoom y solo se centra. Forzar un zoom exacto le deshacía el trabajo — se
// acercaba con los dedos, tocaba una piedra y el mapa le alejaba de vuelta.
//
// Zoom FIJO y no encuadre calculado a propósito: los encuadres automáticos se
// iban a los extremos según cómo estuvieran repartidos los datos (una piedra
// despistada a 2 km dejaba el resto diminuto).
/** Al tocar un SECTOR: lo bastante cerca para distinguir sus piedras sueltas. */
internal const val ZOOM_SECTOR = 16.5
/** Al tocar una PIEDRA: un punto más cerca, ya estás mirando una en concreto. */
internal const val ZOOM_PIEDRA = 17.0

/** Lo que tapan arriba y abajo las piezas flotantes, y el aire a los lados. En píxeles. */
internal data class MapFrame(val top: Int = 0, val bottom: Int = 0, val side: Int = 100, val width: Int = 0, val height: Int = 0, val density: Float = 1f) {
    /** Lo mismo en puntos, con aire alrededor. Si entre lo de arriba y lo de abajo no queda sitio, se encuadra en el mapa entero. */
    fun room(): MapFrameRoom {
        val free = height - top - bottom > 120 * density
        fun dp(px: Int) = (px / density).toDouble()
        return MapFrameRoom(dp(width), dp(height), if (free) dp(top) + 20 else 60.0, if (free) dp(bottom) + 40 else 60.0, dp(side))
    }
}

/**
 * Encuadre del mapa: SOLO las piedras/muros visibles,
 * nunca parkings ni sectores — la lógica de qué puntos cuentan vive en shared ([MapGeometry.boundsForVisibleBlocks])
 * para que iOS la reutilice. Sin ninguna piedra: con [fallbackToAll] encuadra todos los marcadores (entrar en una
 * escuela vacía); sin él devuelve null (al filtrar, no se mueve la cámara). La ubicación del usuario se incluye SOLO
 * si ya está razonablemente cerca.
 */
internal fun fitSchoolBoundsCameraUpdate(
    markers: List<Block>,
    userLoc: com.meteomontana.android.domain.model.UserLocation?,
    /** Franjas tapadas por lo que flota encima, en píxeles: el encuadre se queda dentro de lo que se ve. */
    frame: MapFrame,
    fallbackToAll: Boolean = true
): org.maplibre.android.camera.CameraUpdate? {
    val stones = com.meteomontana.android.domain.usecase.map.MapGeometry.boundsForVisibleBlocks(markers, emptySet())
    val points: List<Pair<Double, Double>> = when {
        stones != null -> listOf(stones.south to stones.west, stones.north to stones.east)
        fallbackToAll -> markers.map { it.lat to it.lon }
        else -> emptyList()
    }
    if (points.isEmpty()) return null
    val boundsBuilder = LatLngBounds.Builder()
    points.forEach { boundsBuilder.include(LatLng(it.first, it.second)) }
    if (userLoc != null) {
        val avgLat = points.map { it.first }.average()
        val avgLon = points.map { it.second }.average()
        val distKm = Geo.haversineKm(userLoc.lat, userLoc.lon, avgLat, avgLon)
        if (distKm <= MAX_USER_LOCATION_INCLUDE_KM) {
            boundsBuilder.include(LatLng(userLoc.lat, userLoc.lon))
        }
    }
    val bounds = boundsBuilder.build()
    // La cámara se calcula aquí, sin márgenes: los de `newLatLngBounds` se quedan puestos y descentran lo que se mire después.
    val fit = com.meteomontana.android.domain.usecase.map.MapGeometry.cameraToFit(
        GeoBounds(south = bounds.latitudeSouth, west = bounds.longitudeWest, north = bounds.latitudeNorth, east = bounds.longitudeEast), frame.room()
    )
    val single = fit == null || (bounds.latitudeSpan < SAME_SPOT && bounds.longitudeSpan < SAME_SPOT)
    return if (single) flatCamera(points.first().first, points.first().second, ZOOM_SECTOR)
    else flatCamera(fit!!.center.lat, fit.center.lon, fit.zoom)
}

/** Una cámara mirando al norte y sin márgenes: el punto queda en el centro exacto de la pantalla. */
internal fun flatCamera(lat: Double, lon: Double, zoom: Double, bearing: Double = 0.0): org.maplibre.android.camera.CameraUpdate =
    CameraUpdateFactory.newCameraPosition(
        org.maplibre.android.camera.CameraPosition.Builder().target(LatLng(lat, lon)).zoom(zoom).bearing(bearing).padding(0.0, 0.0, 0.0, 0.0).build()
    )

private const val SAME_SPOT = 0.00002

/**
 * Al cambiar un filtro, vuelve a encuadrar (con animación) las piedras que quedan. Si no queda ninguna, no se mueve. La
 * primera vez no anima: el encuadre de entrada ya lo hace el mapa.
 */
@Composable
internal fun ReframeOnFilterChange(state: SchoolMapState, blocks: List<Block>) {
    val bounds = remember(blocks) { com.meteomontana.android.domain.usecase.map.MapGeometry.boundsForVisibleBlocks(blocks, emptySet()) }
    var last by remember { mutableStateOf(bounds) }
    androidx.compose.runtime.LaunchedEffect(bounds) {
        val before = last
        last = bounds
        if (before == null || before == bounds) return@LaunchedEffect
        val map = state.map ?: return@LaunchedEffect
        fitSchoolBoundsCameraUpdate(blocks, null, state.frame, fallbackToAll = false)?.let { runCatching { map.animateCamera(it) } }
    }
}
