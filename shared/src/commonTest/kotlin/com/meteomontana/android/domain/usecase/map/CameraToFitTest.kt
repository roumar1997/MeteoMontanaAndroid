package com.meteomontana.android.domain.usecase.map

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CameraToFitTest {
    private val stones = GeoBounds(south = 40.530, west = -4.190, north = 40.538, east = -4.170)

    private fun y(lat: Double) = ln(tan(PI / 4 + lat * PI / 360)) / (2 * PI)

    /** Dónde cae un punto en la pantalla, desde arriba a la izquierda. */
    private fun GeoCamera.screen(lat: Double, lon: Double, room: MapFrameRoom): Pair<Double, Double> {
        val world = 512 * 2.0.pow(zoom)
        return room.width / 2 + (lon - center.lon) / 360 * world to room.height / 2 - (y(lat) - y(center.lat)) * world
    }

    private fun check(room: MapFrameRoom) {
        val camera = MapGeometry.cameraToFit(stones, room)!!
        val (left, bottom) = camera.screen(stones.south, stones.west, room)
        val (right, top) = camera.screen(stones.north, stones.east, room)
        assertTrue(left >= room.side - 0.01 && right <= room.width - room.right + 0.01)
        assertTrue(top >= room.top - 0.01 && bottom <= room.height - room.bottom + 0.01)
        // Toca los bordes por un lado al menos, y queda en medio de lo libre.
        assertTrue(abs(left - room.side) < 0.01 || abs(top - room.top) < 0.01)
        assertEquals((room.side + room.width - room.right) / 2, (left + right) / 2, 0.01)
        assertEquals((room.top + room.height - room.bottom) / 2, (top + bottom) / 2, 0.01)
    }

    @Test fun lasPiedrasCabenEntreLoQueTapaArribaYAbajo() {
        check(MapFrameRoom(402.0, 874.0, top = 314.0, bottom = 144.0, side = 40.0))
        check(MapFrameRoom(402.0, 874.0, top = 314.0, bottom = 312.0, side = 40.0))
        check(MapFrameRoom(402.0, 874.0, top = 314.0, bottom = 480.0, side = 40.0))
    }

    @Test fun nadaQuedaDebajoDeLosBotonesDeLaDerecha() {
        check(MapFrameRoom(390.0, 844.0, top = 324.0, bottom = 400.0, side = 40.0, right = MapFrameRoom.BESIDE_CONTROLS))
        check(MapFrameRoom(390.0, 844.0, top = 60.0, bottom = 60.0, side = 40.0, right = MapFrameRoom.BESIDE_CONTROLS))
    }

    @Test fun sinSitioOConUnSoloPuntoNoHayEncuadre() {
        assertNull(MapGeometry.cameraToFit(stones, MapFrameRoom(402.0, 600.0, top = 314.0, bottom = 312.0, side = 40.0)))
        assertNull(MapGeometry.cameraToFit(GeoBounds(40.0, -4.0, 40.0, -4.0), MapFrameRoom(402.0, 874.0, 0.0, 0.0, 40.0)))
    }
}
