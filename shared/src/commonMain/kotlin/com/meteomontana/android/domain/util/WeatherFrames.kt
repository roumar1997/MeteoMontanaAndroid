package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Block

/** Qué trozo de mapa se encuadra en Tiempo y en Radar. */
object WeatherFrames {
    private const val NEAR_LAT = 0.045
    private const val NEAR_LON = 0.06
    private const val SCHOOL_PAD = 0.012
    private const val STONES_PAD = 0.0012

    /** La península, Baleares y un poco de mar: por donde entra la lluvia. */
    val spain = GeoFrame(south = 35.7, west = -9.8, north = 44.0, east = 4.5)

    /** Alrededor de quien mira: unos kilómetros, para reconocer dónde está. */
    fun aroundMe(lat: Double, lon: Double) = GeoFrame(lat - NEAR_LAT, lon - NEAR_LON, lat + NEAR_LAT, lon + NEAR_LON)

    /** Todo lo que tiene la escuela; sin piedras todavía, su sitio y un poco alrededor. */
    fun aroundSchool(lat: Double, lon: Double, stones: List<Block>): GeoFrame {
        val lats = stones.map { it.lat }.ifEmpty { listOf(lat) }
        val lons = stones.map { it.lon }.ifEmpty { listOf(lon) }
        val pad = if (stones.isEmpty()) SCHOOL_PAD else STONES_PAD
        return GeoFrame(lats.min() - pad, lons.min() - pad, lats.max() + pad, lons.max() + pad)
    }
}
