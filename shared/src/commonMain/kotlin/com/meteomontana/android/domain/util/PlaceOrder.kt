package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Block

/** En qué orden salen los sectores y los parkings de una escuela. Compartido por Android e iOS. */
object PlaceOrder {
    /** A partir de aquí se considera que NO estás en la escuela. */
    private const val KM_TO_SORT_BY_PROXIMITY = 20.0

    /** Cerca de la escuela → por distancia (lo útil en la roca); lejos o sin ubicación → alfabético. */
    fun byProximity(items: List<Block>, userLat: Double?, userLon: Double?): List<Block> {
        val byName = items.sortedBy { it.name }
        if (userLat == null || userLon == null) return byName
        val withDistance = byName.map { it to Geo.haversineKm(userLat, userLon, it.lat, it.lon) }
        val inTheSchool = withDistance.any { it.second <= KM_TO_SORT_BY_PROXIMITY }
        return if (inTheSchool) withDistance.sortedBy { it.second }.map { it.first } else byName
    }
}
