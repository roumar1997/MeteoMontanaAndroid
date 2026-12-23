package com.meteomontana.android.domain.util

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan
import kotlin.math.cos

/** Una tesela y dónde va su esquina respecto al centro del recorte, en lados de tesela. */
data class TilePlacement(val x: Int, val y: Int, val dx: Double, val dy: Double)

/** Qué teselas hacen falta para un recorte de mapa centrado en un punto. Compartido por Android e iOS. */
object MapTiles {
    /** Foto aérea de Esri. Ojo: el orden es zoom, y, x. */
    const val SATELLITE = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"

    fun satelliteUrl(x: Int, y: Int, zoom: Int): String =
        SATELLITE.replace("{z}", "$zoom").replace("{x}", "$x").replace("{y}", "$y")

    /** Coordenadas del punto en teselas de ese [zoom] (proyección web de siempre). */
    fun position(lat: Double, lon: Double, zoom: Int): Pair<Double, Double> {
        val n = 2.0.pow(zoom)
        val r = lat * PI / 180
        return (lon + 180) / 360 * n to (1 - ln(tan(r) + 1 / cos(r)) / PI) / 2 * n
    }

    /** @param width ancho del recorte y [height] su alto, en lados de tesela. */
    fun around(lat: Double, lon: Double, zoom: Int, width: Double, height: Double = width): List<TilePlacement> {
        val (px, py) = position(lat, lon, zoom)
        return (floor(px - width / 2).toInt()..floor(px + width / 2).toInt()).flatMap { x ->
            (floor(py - height / 2).toInt()..floor(py + height / 2).toInt()).map { y -> TilePlacement(x, y, x - px, y - py) }
        }
    }
}
