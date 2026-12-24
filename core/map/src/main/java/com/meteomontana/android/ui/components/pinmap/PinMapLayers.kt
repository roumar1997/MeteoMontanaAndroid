package com.meteomontana.android.ui.components.pinmap

import com.meteomontana.android.ui.components.userDotBitmap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

// Capas de MapLibre del mapa de puntos: una fuente con los puntos y otra con la posición del usuario.

internal const val PINS_LAYER = "pins-layer"
private const val PINS_SOURCE = "pins"
private const val USER_SOURCE = "me"
internal const val USER_LAYER = "me-layer"
private const val USER_IMAGE = "me-dot"
internal const val ID = "id"
private const val IMAGE = "image"
private const val IMAGE_LABELLED = "imageLabelled"
private const val IMAGE_CLOSE = "imageClose"
private const val ORDER = "order"

/** Zoom a partir del cual los puntos enseñan su nombre: más lejos se pisarían. */
private const val LABEL_ZOOM = 8.5f

/** Zoom en el que ya se distinguen las piedras de una escuela. */
private const val CLOSE_ZOOM = 13f
private const val CLUSTER_RADIUS = 34
private const val CLUSTER_MAX_ZOOM = 12

internal fun installPinLayers(style: Style, clustered: Boolean) {
    val options = GeoJsonOptions()
    if (clustered) options.withCluster(true).withClusterRadius(CLUSTER_RADIUS).withClusterMaxZoom(CLUSTER_MAX_ZOOM)
    style.addImage(USER_IMAGE, userDotBitmap())
    style.addSource(GeoJsonSource(USER_SOURCE, FeatureCollection.fromFeatures(emptyList())))
    style.addSource(GeoJsonSource(PINS_SOURCE, FeatureCollection.fromFeatures(emptyList()), options))
    style.addLayer(
        SymbolLayer(USER_LAYER, USER_SOURCE).withProperties(
            PropertyFactory.iconImage(USER_IMAGE), PropertyFactory.iconAllowOverlap(true), PropertyFactory.iconIgnorePlacement(true)
        )
    )
    val far = Expression.get(IMAGE)
    val near = Expression.get(IMAGE_LABELLED)
    val close = Expression.get(IMAGE_CLOSE)
    val single = Expression.step(Expression.zoom(), far, Expression.stop(LABEL_ZOOM, near), Expression.stop(CLOSE_ZOOM, close))
    // `zoom` solo puede ir en la expresión de fuera: el grupo se resuelve dentro de cada escalón.
    val image = if (!clustered) single else {
        val group = Expression.concat(Expression.literal(CLUSTER_PREFIX), Expression.toString(Expression.get("point_count")))
        fun orGroup(e: Expression) = Expression.switchCase(Expression.has("point_count"), group, e)
        Expression.step(Expression.zoom(), orGroup(far), Expression.stop(LABEL_ZOOM, orGroup(near)), Expression.stop(CLOSE_ZOOM, orGroup(close)))
    }
    style.addLayer(
        SymbolLayer(PINS_LAYER, PINS_SOURCE).withProperties(
            PropertyFactory.iconImage(image),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.symbolSortKey(Expression.coalesce(Expression.get(ORDER), Expression.literal(0)))
        )
    )
}

internal fun updatePins(style: Style, pins: List<MapPin>) {
    val features = pins.map { p ->
        Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat), null, p.id).apply {
            addStringProperty(ID, p.id)
            addStringProperty(IMAGE, p.image)
            addStringProperty(IMAGE_LABELLED, p.labelledImage)
            addStringProperty(IMAGE_CLOSE, p.closeImage)
            addNumberProperty(ORDER, p.order)
        }
    }
    style.getSourceAs<GeoJsonSource>(PINS_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(features))
}

internal fun updateUser(style: Style, lat: Double?, lon: Double?) {
    val features = if (lat == null || lon == null) emptyList() else listOf(Feature.fromGeometry(Point.fromLngLat(lon, lat)))
    style.getSourceAs<GeoJsonSource>(USER_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(features))
}
