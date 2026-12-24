package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Block
import kotlin.math.roundToInt

/** Lo que se sabe de una piedra nueva solo por dónde está: si ya hay otra ahí mismo y en qué sector cae. */
object StonePlace {
    /** Más cerca que esto, lo normal es que sea la misma piedra. */
    const val SAME_M = 14.0
    /** Más lejos, el sector sería adivinar. */
    const val SECTOR_M = 250.0
    /** Moverla menos que esto es que nadie la ha movido. */
    const val MOVED_M = 1.0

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
}
