package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Block
import kotlin.math.PI
import kotlin.math.cos

/** Qué trozo de mapa se encuadra en Tiempo y en Radar. */
object WeatherFrames {
    /** Media anchura y media altura, en km, de lo que se ve alrededor de uno mismo. */
    private const val NEAR_WIDE_KM = 1.2
    private const val NEAR_TALL_KM = 0.7
    private const val KM_PER_DEGREE = 111.32
    private const val SCHOOL_PAD = 0.012
    private const val STONES_PAD = 0.0012

    /** La península, Baleares y un poco de mar: por donde entra la lluvia. */
    val spain = GeoFrame(south = 35.7, west = -9.8, north = 44.0, east = 4.5)

    /** Alrededor de quien mira: su pueblo y sus calles. Con 10 km no se reconocía nada (Álvaro, 2026-12-25). */
    fun aroundMe(lat: Double, lon: Double): GeoFrame {
        val tall = NEAR_TALL_KM / KM_PER_DEGREE
        val wide = NEAR_WIDE_KM / KM_PER_DEGREE / cos(lat * PI / 180).coerceAtLeast(0.2)
        return GeoFrame(lat - tall, lon - wide, lat + tall, lon + wide)
    }

    /** Todo lo que tiene la escuela; sin piedras todavía, su sitio y un poco alrededor. */
    fun aroundSchool(lat: Double, lon: Double, stones: List<Block>): GeoFrame {
        val lats = stones.map { it.lat }.ifEmpty { listOf(lat) }
        val lons = stones.map { it.lon }.ifEmpty { listOf(lon) }
        val pad = if (stones.isEmpty()) SCHOOL_PAD else STONES_PAD
        return GeoFrame(lats.min() - pad, lons.min() - pad, lats.max() + pad, lons.max() + pad)
    }
}
