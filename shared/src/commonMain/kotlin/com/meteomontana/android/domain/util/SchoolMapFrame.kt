package com.meteomontana.android.domain.util

import kotlin.math.PI
import kotlin.math.cos

data class GeoSpot(val lat: Double, val lon: Double)
data class GeoFrame(val south: Double, val west: Double, val north: Double, val east: Double)

/**
 * Qué trozo de mapa enseñar en Escuelas. Compartido por Android e iOS.
 *
 * - Con un radio elegido (y todo lo que se ve dentro de él): el círculo alrededor del usuario, para que
 *   50 km y 100 km se noten en el zoom.
 * - Si no: las escuelas visibles, sin las muy lejanas (Canarias, a ~1.700 km, alejaba el mapa hasta no verse nada).
 */
object SchoolMapFrame {
    private const val KM_PER_DEGREE = 111.32
    private const val OUTLIER_KM = 1200.0
    private const val SINGLE_POINT_DEGREES = 0.03

    fun of(spots: List<GeoSpot>, userLat: Double?, userLon: Double?, radiusKm: Double?): GeoFrame? {
        if (spots.isEmpty()) return null
        if (radiusKm != null && userLat != null && userLon != null &&
            spots.all { Geo.haversineKm(userLat, userLon, it.lat, it.lon) <= radiusKm }
        ) {
            val dLat = radiusKm / KM_PER_DEGREE
            val dLon = dLat / cos(userLat * PI / 180.0).coerceAtLeast(0.2)
            return GeoFrame(userLat - dLat, userLon - dLon, userLat + dLat, userLon + dLon)
        }
        val midLat = spots.map { it.lat }.sorted()[spots.size / 2]
        val midLon = spots.map { it.lon }.sorted()[spots.size / 2]
        val core = spots.filter { Geo.haversineKm(midLat, midLon, it.lat, it.lon) <= OUTLIER_KM }.ifEmpty { spots }
        val south = core.minOf { it.lat }
        val north = core.maxOf { it.lat }
        val west = core.minOf { it.lon }
        val east = core.maxOf { it.lon }
        val pad = if (south == north && west == east) SINGLE_POINT_DEGREES else 0.0
        return GeoFrame(south - pad, west - pad, north + pad, east + pad)
    }
}
