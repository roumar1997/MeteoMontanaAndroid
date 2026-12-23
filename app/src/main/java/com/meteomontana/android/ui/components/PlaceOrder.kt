package com.meteomontana.android.ui.components

import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.Color
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.util.Geo


/** A partir de aquí se considera que NO estás en la escuela (mismo criterio que el encuadre inicial del mapa). */
private const val KM_TO_SORT_BY_PROXIMITY = 20.0

/** Cerca de la escuela → por distancia (lo útil en la roca); lejos o sin GPS → alfabético. */
internal fun orderedByProximity(items: List<Block>, userLoc: UserLocation?): List<Block> {
    if (userLoc == null) return items.sortedBy { it.name }
    val withDistance = items.map { it to Geo.haversineKm(userLoc.lat, userLoc.lon, it.lat, it.lon) }
    val inTheSchool = withDistance.any { it.second <= KM_TO_SORT_BY_PROXIMITY }
    return if (inTheSchool) withDistance.sortedBy { it.second }.map { it.first } else items.sortedBy { it.name }
}
