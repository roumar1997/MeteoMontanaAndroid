package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.usecase.map.GeoPoint
import kotlin.math.roundToInt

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
        if (look.zoom < PRECISE_ZOOM) blocks.filter { it.isStone }.minByOrNull { meters(look.lat, look.lon, it.lat, it.lon) }?.let { return GeoPoint(it.lat, it.lon) }
        return GeoPoint(look.lat, look.lon)
    }
}
