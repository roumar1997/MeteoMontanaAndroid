package com.meteomontana.android.domain.usecase.map

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.tan
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.util.Geo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/** Punto geográfico neutro (sin depender de MapLibre/CoreLocation). */
data class GeoPoint(val lat: Double, val lon: Double)

/** Rectángulo geográfico neutro: esquina suroeste (south, west) y noreste (north, east). */
data class GeoBounds(val south: Double, val west: Double, val north: Double, val east: Double) {
    /** Todos los puntos coinciden (una sola piedra): no se puede encuadrar un rectángulo sin área. */
    val isDegenerate: Boolean get() = south == north && west == east
}

/** Dónde se pone la cámara, mirando al norte. */
data class GeoCamera(val center: GeoPoint, val zoom: Double)

/** Lo que mide el mapa y lo que tapan los bordes, en puntos. [right] = el lado derecho, si tapa más que el izquierdo ([side]). */
data class MapFrameRoom(val width: Double, val height: Double, val top: Double, val bottom: Double, val side: Double, val right: Double) {
    constructor(width: Double, height: Double, top: Double, bottom: Double, side: Double) : this(width, height, top, bottom, side, side)

    companion object {
        /** El lado derecho del mapa de una escuela: ahí va la columna de botones. */
        const val BESIDE_CONTROLS = 78.0
    }
}

/**
 * Geometría PURA de los mapas de escuela: parseo del trazado de un muro y orden
 * de pintado de los marcadores. Extraído de MarkerPlacer/SchoolMapView para
 * testearlo sin MapLibre y tener UNA sola definición del formato del muro (antes
 * duplicada en Android y iOS). Hexagonal: no conoce el framework de mapas.
 */
object MapGeometry {
    private val json = Json { ignoreUnknownKeys = true }

    /** Parsea el `path` de un muro ("[[lat,lon],[lat,lon],...]") a puntos.
     *  Vacío si es nulo/blanco o no parsea (tolerante, nunca lanza). */
    fun parseWallPath(path: String?): List<GeoPoint> {
        if (path.isNullOrBlank()) return emptyList()
        return try {
            json.parseToJsonElement(path).jsonArray.mapNotNull { el ->
                // Por-elemento: un punto malformado se salta (no invalida el resto),
                // igual que el parser org.json original.
                try {
                    val pair = el.jsonArray
                    if (pair.size < 2) null
                    else GeoPoint(pair[0].jsonPrimitive.double, pair[1].jsonPrimitive.double)
                } catch (e: Exception) {
                    null
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Punto MEDIO del trazado de un muro (donde va su número/marcador), o null
     *  si no hay trazado válido (menos de 2 puntos). */
    fun wallMidpoint(path: String?): GeoPoint? {
        val pts = parseWallPath(path)
        return if (pts.size >= 2) pts[pts.size / 2] else null
    }

    /** Orden de pintado por tipo: piedras primero (0), luego parking (1), zona
     *  (2) y escuela/otros (3) — para que los sectores no queden tapados por las
     *  piedras. Menor = se pinta antes (debajo). */
    fun paintRank(type: String): Int = when (type.uppercase()) {
        "BLOCK" -> 0
        "PARKING" -> 1
        "ZONE" -> 2
        else -> 3
    }

    /** Centroide (media aritmética) de un conjunto de puntos; null si vacío. */
    fun centroid(points: List<GeoPoint>): GeoPoint? {
        if (points.isEmpty()) return null
        return GeoPoint(points.sumOf { it.lat } / points.size, points.sumOf { it.lon } / points.size)
    }

    /**
     * Dónde centrar el mapa para que [target] quede en medio de lo que se VE cuando algo tapa parte de la pantalla.
     * [shiftDp] = cuánto más tapa lo de abajo que lo de arriba, entre dos (positivo: el punto sube en pantalla).
     */
    fun centerForVisibleArea(target: GeoPoint, zoom: Double, bearingDeg: Double, shiftDp: Double): GeoPoint {
        val radians = kotlin.math.PI / 180
        val metersPerDp = EARTH_AROUND_M * kotlin.math.cos(target.lat * radians) / (TILE_DP * 2.0.pow(zoom))
        val down = (bearingDeg + 180) * radians
        val meters = shiftDp * metersPerDp
        val metersPerDegree = EARTH_AROUND_M / 360
        return GeoPoint(
            target.lat + meters * kotlin.math.cos(down) / metersPerDegree,
            target.lon + meters * kotlin.math.sin(down) / (metersPerDegree * kotlin.math.cos(target.lat * radians))
        )
    }

    /** La cámara que mete [bounds] en la parte libre, centrado en ella. null si no hay sitio o es un solo punto. */
    fun cameraToFit(bounds: GeoBounds, room: MapFrameRoom): GeoCamera? {
        val freeWidth = room.width - room.side - room.right
        val freeHeight = room.height - room.top - room.bottom
        val south = mercatorY(bounds.south)
        val north = mercatorY(bounds.north)
        val spanX = (bounds.east - bounds.west) / 360
        val spanY = north - south
        if (freeWidth <= 0 || freeHeight <= 0 || (spanX <= 0 && spanY <= 0)) return null
        val world = minOf(if (spanX > 0) freeWidth / spanX else Double.MAX_VALUE, if (spanY > 0) freeHeight / spanY else Double.MAX_VALUE)
        // Lo de abajo tapa más: el centro de la pantalla cae al sur del centro de las piedras.
        val y = (south + north) / 2 - (room.bottom - room.top) / 2 / world
        val lon = (bounds.west + bounds.east) / 2 + (room.right - room.side) / 2 / world * 360
        return GeoCamera(GeoPoint(latitudeAt(y), lon), log2(world / TILE_DP))
    }

    private fun mercatorY(lat: Double) = ln(tan(PI / 4 + lat * PI / 360)) / (2 * PI)
    private fun latitudeAt(y: Double) = (2 * atan(exp(y * 2 * PI)) - PI / 2) * 180 / PI

    private const val EARTH_AROUND_M = 40_075_016.686
    /** MapLibre: a zoom 0 el mundo entero mide 512 puntos. */
    private const val TILE_DP = 512.0

    /** Bloques dentro de [km] de (lat,lon), excluyendo opcionalmente [excludeId].
     *  Usado para "volar a la zona" de un parking (sectores/piedras cercanas). */
    fun blocksWithinKm(
        blocks: List<Block>, lat: Double, lon: Double, km: Double, excludeId: String? = null
    ): List<Block> = blocks.filter {
        it.id != excludeId && Geo.haversineKm(lat, lon, it.lat, it.lon) <= km
    }

    /**
     * Qué encuadra el mapa de una escuela: SOLO las piedras/muros (type BLOCK), nunca parkings, sectores ni
     * aproximaciones (una piedra lejana de un parking estiraba el zoom y dejaba las piedras diminutas).
     * [dimmedIds] = piedras que el filtro de grado deja atenuadas: no cuentan. null si no queda ninguna
     * (el que llama decide: al entrar cae a encuadrar todo; al filtrar no mueve la cámara).
     */
    fun boundsForVisibleBlocks(blocks: List<Block>, dimmedIds: Set<String> = emptySet()): GeoBounds? {
        val stones = blocks.filter { it.type.uppercase() == "BLOCK" && it.id !in dimmedIds }
        if (stones.isEmpty()) return null
        return GeoBounds(
            south = stones.minOf { it.lat }, west = stones.minOf { it.lon },
            north = stones.maxOf { it.lat }, east = stones.maxOf { it.lon }
        )
    }
}
