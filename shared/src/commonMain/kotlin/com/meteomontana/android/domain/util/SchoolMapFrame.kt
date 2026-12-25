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
 * - Si no: las escuelas visibles, TODAS (Canarias incluida: son España).
 */
object SchoolMapFrame {
    private const val KM_PER_DEGREE = 111.32
    private const val SINGLE_POINT_DEGREES = 0.03
    private const val EDGE_MARGIN = 0.08

    fun of(spots: List<GeoSpot>, userLat: Double?, userLon: Double?, radiusKm: Double?): GeoFrame? {
        if (spots.isEmpty()) return null
        if (radiusKm != null && userLat != null && userLon != null &&
            spots.all { Geo.haversineKm(userLat, userLon, it.lat, it.lon) <= radiusKm }
        ) {
            val dLat = radiusKm / KM_PER_DEGREE
            val dLon = dLat / cos(userLat * PI / 180.0).coerceAtLeast(0.2)
            return GeoFrame(userLat - dLat, userLon - dLon, userLat + dLat, userLon + dLon)
        }
        val core = spots
        val south = core.minOf { it.lat }
        val north = core.maxOf { it.lat }
        val west = core.minOf { it.lon }
        val east = core.maxOf { it.lon }
        // Un marcador mide más que un punto: sin aire, los de los bordes (Canarias) quedaban pegados o cortados.
        // Y nunca más cerca que para un punto solo: con uno al lado de la escuela, el mapa se metía entre las piedras y la nota
        // quedaba debajo de los botones (Álvaro, 2026-12-26).
        val span = maxOf(north - south, east - west)
        val pad = maxOf(span * EDGE_MARGIN, SINGLE_POINT_DEGREES - span / 2)
        return GeoFrame(south - pad, west - pad, north + pad, east + pad)
    }
}
