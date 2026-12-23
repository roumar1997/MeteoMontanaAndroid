package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.usecase.map.GeoPoint

/** Las coordenadas que copia Google Maps («40.4168, -3.7038»), escritas con punto o con coma decimal. */
object PastedCoordinates {
    private val number = Regex("-?\\d+(?:[.,]\\d+)?")

    /** Latitud y longitud, o null si el texto no lleva dos números que lo sean. */
    fun parse(text: String): GeoPoint? {
        // Con punto decimal, la coma separa; con coma decimal, separan el espacio o el punto y coma.
        val pointDecimal = Regex("-?\\d+\\.\\d+").findAll(text).map { it.value }.toList()
        val found = if (pointDecimal.size >= 2) pointDecimal else number.findAll(text).map { it.value }.toList()
        if (found.size < 2) return null
        val lat = found[0].replace(',', '.').toDoubleOrNull() ?: return null
        val lon = found[1].replace(',', '.').toDoubleOrNull() ?: return null
        return GeoPoint(lat, lon).takeIf { lat in -90.0..90.0 && lon in -180.0..180.0 }
    }
}
