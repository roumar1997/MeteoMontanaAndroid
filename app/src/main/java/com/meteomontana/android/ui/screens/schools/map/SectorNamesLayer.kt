package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.ui.components.areaLabelBitmap
import com.meteomontana.android.ui.components.mapLabelBitmap
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** El rótulo de un sector y el sitio de su pin. */
internal data class SectorName(val text: String, val lat: Double, val lon: Double, /** De una zona: cuántas piedras tiene. null = va bajo su pin. */ val stones: Int? = null) {
    val key: String get() = "$text|${stones ?: ""}"
}

/**
 * Los nombres de los sectores, en una capa propia por encima de las piedras: dibujados con su pin quedaban tapados por ellas
 * (Álvaro, 2026-12-26).
 */
internal class SectorNamesLayer {
    private var drawnIn: Style? = null
    private val images = mutableSetOf<String>()

    fun show(map: MapLibreMap, names: List<SectorName>, density: Float) {
        val style = map.style?.takeIf { it.isFullyLoaded } ?: return
        if (drawnIn !== style) { images.clear(); drawnIn = style }
        names.forEach { n ->
            if (images.add(n.key)) style.addImage(ID + n.key, n.stones?.let { areaLabelBitmap(n.text, it, density) } ?: mapLabelBitmap(n.text, density))
        }
        val features = FeatureCollection.fromFeatures(names.map { n ->
            Feature.fromGeometry(Point.fromLngLat(n.lon, n.lat)).apply { addStringProperty(IMAGE, ID + n.key) }
        })
        style.getSourceAs<GeoJsonSource>(ID)?.setGeoJson(features) ?: style.addSource(GeoJsonSource(ID, features))
        raise(map)
    }

    /** Por encima de los marcadores; de ella para arriba solo va dónde estoy. */
    fun raise(map: MapLibreMap) {
        val style = map.style?.takeIf { it.isFullyLoaded && it.getSource(ID) != null } ?: return
        val ids = style.layers.map { it.id }
        if (ID in ids && ids.drop(ids.indexOf(ID) + 1).all { it == UserDotLayer.ID }) return
        style.removeLayer(ID)
        style.addLayer(
            SymbolLayer(ID, ID).withProperties(
                PropertyFactory.iconImage(Expression.get(IMAGE)), PropertyFactory.iconAllowOverlap(true), PropertyFactory.iconIgnorePlacement(true)
            )
        )
    }

    private companion object {
        const val ID = "sector-names"
        const val IMAGE = "image"
    }
}
