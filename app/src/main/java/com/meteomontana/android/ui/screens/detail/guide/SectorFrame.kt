package com.meteomontana.android.ui.screens.detail.guide

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.data.map.MapStyles
import kotlin.math.hypot

/** Encuadre de la foto aérea de un sector. Puro: el mismo cálculo dibuja las fichas y sabe cuál se ha tocado. */
object SectorFrame {
    private const val WIDTH = 1100
    private const val HEIGHT = 750
    private const val AIR = 1.6
    private const val MIN_LAT = 0.0009
    private const val MIN_LON = 0.0013
    /** Hasta dónde vale un toque alrededor de una ficha, en píxeles de la foto. */
    private const val REACH = 90f

    const val RATIO = WIDTH.toFloat() / HEIGHT

    fun spots(stones: List<Block>): List<Block> = stones.filter { it.lat != 0.0 || it.lon != 0.0 }

    fun of(spots: List<Block>): AerialFrame? {
        if (spots.isEmpty()) return null
        val lats = spots.map { it.lat }
        val lons = spots.map { it.lon }
        val lat = (lats.min() + lats.max()) / 2
        val lon = (lons.min() + lons.max()) / 2
        val dLat = maxOf((lats.max() - lats.min()) * AIR, MIN_LAT) / 2
        val dLon = maxOf((lons.max() - lons.min()) * AIR, MIN_LON) / 2
        return AerialFrame(lat + dLat, lat - dLat, lon + dLon, lon - dLon, WIDTH, HEIGHT, MapStyles.SATELLITE_MAX_ZOOM)
    }

    /** La piedra que hay en ese punto de la foto ([x], [y] de 0 a 1), o null si se tocó el campo. */
    fun stoneAt(stones: List<Block>, x: Float, y: Float): Block? {
        val spots = spots(stones)
        val frame = of(spots) ?: return null
        return spots.map { b -> b to frame.pixel(b.lat, b.lon).let { (px, py) -> hypot(px - x * WIDTH, py - y * HEIGHT) } }
            .minByOrNull { it.second }?.takeIf { it.second <= REACH }?.first
    }
}
