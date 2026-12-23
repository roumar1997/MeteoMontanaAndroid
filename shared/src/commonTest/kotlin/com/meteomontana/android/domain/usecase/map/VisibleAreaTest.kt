package com.meteomontana.android.domain.usecase.map

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VisibleAreaTest {
    private val stone = GeoPoint(40.55, -4.18)

    @Test fun nothing_covering_the_map_keeps_the_point_in_the_middle() =
        assertEquals(stone, MapGeometry.centerForVisibleArea(stone, 16.0, 0.0, 0.0))

    @Test fun a_card_below_moves_the_centre_south_so_the_point_goes_up() {
        val c = MapGeometry.centerForVisibleArea(stone, 16.0, 0.0, 100.0)
        assertTrue(c.lat < stone.lat)
        assertTrue(abs(c.lon - stone.lon) < 1e-9)
        // A zoom 16 en España, 100 puntos son unos 90 metros.
        assertEquals(90.7, (stone.lat - c.lat) * 111_320, 1.0)
    }

    @Test fun with_the_map_turned_to_the_east_down_is_west() {
        val c = MapGeometry.centerForVisibleArea(stone, 16.0, 90.0, 100.0)
        assertTrue(c.lon < stone.lon)
        assertTrue(abs(c.lat - stone.lat) < 1e-9)
    }
}
