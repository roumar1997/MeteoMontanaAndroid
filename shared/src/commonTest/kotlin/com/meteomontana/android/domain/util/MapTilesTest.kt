package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MapTilesTest {
    @Test fun the_origin_is_the_middle_of_the_world() {
        val (x, y) = MapTiles.position(0.0, 0.0, 1)
        assertEquals(1.0, x, 1e-9)
        assertEquals(1.0, y, 1e-9)
    }

    @Test fun madrid_falls_in_its_known_tile() {
        val (x, y) = MapTiles.position(40.4168, -3.7038, 10)
        assertEquals(501, x.toInt())
        assertEquals(386, y.toInt())
    }

    @Test fun the_tiles_cover_the_whole_crop() {
        val tiles = MapTiles.around(40.4168, -3.7038, 15, 1.0)
        assertTrue(tiles.minOf { it.dx } <= -0.5 && tiles.minOf { it.dy } <= -0.5)
        assertTrue(tiles.maxOf { it.dx } + 1 >= 0.5 && tiles.maxOf { it.dy } + 1 >= 0.5)
        assertEquals(tiles.size, tiles.map { it.x to it.y }.toSet().size)
    }
}
