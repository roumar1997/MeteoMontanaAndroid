package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.usecase.map.GeoPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** Lo que se sabe de una piedra nueva solo por dónde está: si ya hay otra ahí mismo y en qué sector cae. */
object StonePlace {
    /** Más cerca que esto, lo normal es que sea la misma piedra. */
    const val SAME_M = 14.0
    /** Más lejos, el sector sería adivinar. */
    const val SECTOR_M = 250.0
    /** Moverla menos que esto es que nadie la ha movido. */
    const val MOVED_M = 1.0
    /** Más lejos de la escuela que esto, donde está la persona no dice dónde está la piedra. */
    const val HERE_KM = 3.0
    /** Desde más lejos, la punta tapa medio valle y el sitio no diría nada. */
    const val PRECISE_ZOOM = 15.5
    /** Más cerca que esto, el marcador de una piedra tapa entero al de la otra. */
    const val SAME_SPOT_M = 1.5
    /** Lo que se aparta en el mapa la que quedaría tapada: al ampliar se ven y se tocan las dos. */
    const val APART_M = 6.0
    /** Una piedra nueva sin sitio conocido no empieza más cerca de otra que esto. */
    const val CLEAR_M = 5.0
    /** Se aprecia la roca y se distinguen piedras de al lado. */
    const val CLOSE_LOOK = 18.0

    fun meters(fromLat: Double, fromLon: Double, lat: Double, lon: Double): Int = (Geo.haversineKm(fromLat, fromLon, lat, lon) * 1000).roundToInt()

    /** Las que podrían ser la misma, de más cerca a más lejos. */
    fun sameHere(lat: Double, lon: Double, blocks: List<Block>): List<Block> = PhotoPlacement.nearbyBlocks(lat, lon, blocks, SAME_M)

    /**
     * El sector que le toca: el de la piedra con sector más cercana o el propio sector, lo que esté más cerca. Manda la piedra
     * de al lado porque el punto de un sector es solo su centro. Null si no hay nada cerca.
     */
    fun sectorAt(lat: Double, lon: Double, blocks: List<Block>): Block? {
        val sectors = blocks.filter { it.type.equals("ZONE", ignoreCase = true) }.associateBy { it.id }
        return blocks
            .mapNotNull { b -> (sectors[b.id] ?: b.sectorBlockId?.let(sectors::get))?.let { it to meters(lat, lon, b.lat, b.lon) } }
            .filter { (_, m) -> m <= SECTOR_M }
            .minByOrNull { (_, m) -> m }?.first
    }

    /**
     * A cuántos km de [school] se hizo una foto, si fue demasiado lejos para que la piedra esté ahí; null = fue en la escuela. La foto
     * vale igual, pero su sitio no: se pone a mano (Álvaro, 2026-12-25).
     */
    fun farKm(lat: Double, lon: Double, school: School): Int? =
        Geo.haversineKm(lat, lon, school.lat, school.lon).takeIf { it > PhotoPlacement.RADIO_ESCUELA_KM }?.roundToInt()

    /**
     * Dónde se empieza a colocar, ya de cerca: donde está la persona si está en la escuela; si no, lo que se estaba mirando. Desde lejos
     * el centro del mapa puede ser un campo cualquiera, así que se empieza por la piedra más cercana a él.
     */
    fun startingPoint(user: UserLocation?, school: School, look: CameraSpot, blocks: List<Block>): GeoPoint {
        if (user != null && Geo.haversineKm(user.lat, user.lon, school.lat, school.lon) <= HERE_KM) return GeoPoint(user.lat, user.lon)
        val nearest = blocks.filter { it.isStone }.minByOrNull { exactMeters(look.lat, look.lon, it.lat, it.lon) } ?: return GeoPoint(look.lat, look.lon)
        val overIt = exactMeters(look.lat, look.lon, nearest.lat, nearest.lon) < CLEAR_M
        return if (look.zoom < PRECISE_ZOOM || overIt) beside(nearest.lat, nearest.lon, blocks) else GeoPoint(look.lat, look.lon)
    }

    /** Al lado de un sitio y no encima: sin mover la punta, la piedra nueva acabaría justo donde está la otra. */
    fun beside(lat: Double, lon: Double, blocks: List<Block>): GeoPoint {
        val stones = blocks.filter { it.isStone }
        val options = (0 until RING).map { around(lat, lon, it, BESIDE_M) }
        return options.firstOrNull { o -> stones.none { exactMeters(o.lat, o.lon, it.lat, it.lon) < CLEAR_M } } ?: options.first()
    }

    /**
     * Dónde se pinta cada piedra que quedaría tapada por otra puesta en el mismo punto; las que no salen aquí van en su sitio. La más
     * antigua no se mueve y las demás la rodean. Solo cambia el dibujo: el sitio guardado es el que es.
     */
    fun spread(blocks: List<Block>): Map<String, GeoPoint> {
        val stones = blocks.filter { it.isStone && !it.geometry.equals("LINE", ignoreCase = true) }.sortedWith(compareBy({ it.createdAt }, { it.id }))
        // Por cuadrículas: en una escuela con miles de piedras, compararlas todas con todas se notaría.
        val grid = HashMap<Pair<Int, Int>, MutableList<GeoPoint>>()
        fun cell(degrees: Double) = floor(degrees / CELL).toInt()
        fun put(at: GeoPoint) { grid.getOrPut(cell(at.lat) to cell(at.lon)) { mutableListOf() } += at }
        fun under(at: GeoPoint): GeoPoint? {
            for (y in -1..1) for (x in -1..1) grid[cell(at.lat) + y to cell(at.lon) + x]?.firstOrNull { exactMeters(at.lat, at.lon, it.lat, it.lon) < SAME_SPOT_M }?.let { return it }
            return null
        }
        blocks.filterNot { it.isStone }.forEach { put(GeoPoint(it.lat, it.lon)) }
        // Primero las que se quedan en su sitio: una apartada no puede ir a caer encima de una vecina.
        val hidden = stones.mapNotNull { s ->
            val own = GeoPoint(s.lat, s.lon)
            val centre = under(own)
            if (centre == null) put(own)
            centre?.let { s.id to it }
        }
        val turns = HashMap<GeoPoint, Int>()
        return hidden.associate { (id, centre) ->
            var turn = turns[centre] ?: 0
            while (under(around(centre.lat, centre.lon, turn, APART_M)) != null) turn++
            turns[centre] = turn + 1
            id to around(centre.lat, centre.lon, turn, APART_M).also(::put)
        }
    }

    /** El hueco número [turn] alrededor de un punto: seis por vuelta, empezando por el este, y cada vuelta más lejos. */
    private fun around(lat: Double, lon: Double, turn: Int, apart: Double): GeoPoint {
        val angle = 2 * PI * (turn % RING) / RING
        val away = apart * (1 + turn / RING)
        return GeoPoint(lat + sin(angle) * away / METERS_PER_DEGREE, lon + cos(angle) * away / (METERS_PER_DEGREE * cos(lat * PI / 180)))
    }

    private fun exactMeters(fromLat: Double, fromLon: Double, lat: Double, lon: Double): Double = Geo.haversineKm(fromLat, fromLon, lat, lon) * 1000

    private const val RING = 6
    /** Unos 3 m: más que [SAME_SPOT_M], para que baste con mirar las cuadrículas de al lado. */
    private const val CELL = 0.00003
    private const val BESIDE_M = 8.0
    private const val METERS_PER_DEGREE = 111_195.0
}
