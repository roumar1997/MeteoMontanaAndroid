package com.meteomontana.android.ui.screens.schools

import com.meteomontana.android.domain.util.Geo

/** Distancia aproximada en km. Null si no tenemos ubicación del usuario. */
internal fun haversineKm(lat1: Double?, lon1: Double?, lat2: Double, lon2: Double): Double? {
    if (lat1 == null || lon1 == null) return null
    return Geo.haversineKm(lat1, lon1, lat2, lon2)
}
