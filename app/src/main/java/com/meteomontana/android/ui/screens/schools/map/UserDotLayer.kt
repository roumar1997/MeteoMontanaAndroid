package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.ui.components.userDotBitmap
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/**
 * Dónde estoy, en una capa propia por encima de las piedras: los marcadores normales se tapan entre sí según su altura en la
 * pantalla, y con una piedra al lado el punto azul no se veía (Álvaro, 2026-12-26).
 */
internal class UserDotLayer {
    private var drawn: Float? = null
    private var drawnIn: Style? = null

    fun show(map: MapLibreMap, user: UserLocation?, headingDeg: Float?) {
        val style = map.style?.takeIf { it.isFullyLoaded } ?: return
        val turn = headingDeg ?: NO_HEADING
        if (drawnIn !== style || drawn != turn) {
            style.addImage(ID, userDotBitmap(headingDeg))
            drawnIn = style
            drawn = turn
        }
        val features = FeatureCollection.fromFeatures(user?.let { listOf(Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat))) }.orEmpty())
        style.getSourceAs<GeoJsonSource>(ID)?.setGeoJson(features) ?: style.addSource(GeoJsonSource(ID, features))
        raise(map)
    }

    /** MapLibre pone la capa de los marcadores la última cuando la crea, un poco después de añadirlos. */
    fun raise(map: MapLibreMap) {
        val style = map.style?.takeIf { it.isFullyLoaded && it.getSource(ID) != null } ?: return
        if (style.layers.lastOrNull()?.id == ID) return
        style.removeLayer(ID)
        style.addLayer(
            SymbolLayer(ID, ID).withProperties(
                PropertyFactory.iconImage(ID), PropertyFactory.iconAllowOverlap(true), PropertyFactory.iconIgnorePlacement(true)
            )
        )
    }

    private companion object {
        const val ID = "me"
        const val NO_HEADING = -1f
    }
}
