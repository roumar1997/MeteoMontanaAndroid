package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.usecase.map.GeoPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StonePlaceTest {
    private fun at(id: String, type: String, metersNorth: Double, sector: String? = null) = Block(
        id = id, schoolId = "s", type = type, name = id, lat = 40.0 + metersNorth / 111_195.0, lon = -4.0, photoPath = null, description = null,
        createdByUid = "", createdAt = "", lines = emptyList(), sectorBlockId = sector
    )

    @Test fun solo_avisa_de_piedras_pegadas_y_la_mas_cercana_va_primero() {
        val blocks = listOf(at("lejos", "BLOCK", 20.0), at("b", "BLOCK", 10.0), at("a", "BLOCK", 3.0), at("p", "PARKING", 1.0))
        assertEquals(listOf("a", "b"), StonePlace.sameHere(40.0, -4.0, blocks).map { it.id })
    }

    @Test fun manda_el_sector_de_la_piedra_de_al_lado() {
        val blocks = listOf(at("norte", "ZONE", 60.0), at("sur", "ZONE", -200.0), at("piedra", "BLOCK", -10.0, sector = "sur"))
        assertEquals("sur", StonePlace.sectorAt(40.0, -4.0, blocks)?.id)
    }

    @Test fun sin_nada_cerca_no_se_adivina() {
        assertNull(StonePlace.sectorAt(40.0, -4.0, listOf(at("z", "ZONE", 400.0), at("suelta", "BLOCK", 5.0), at("rota", "BLOCK", 5.0, sector = "ya-no-existe"))))
    }

    @Test fun colocar_empieza_de_cerca_por_la_persona_por_lo_que_se_miraba_o_por_la_piedra_mas_cercana() {
        val school = School(id = "s", name = "s", location = null, region = null, style = null, rockType = null, lat = 40.0, lon = -4.0, source = null)
        val blocks = listOf(at("lejos", "BLOCK", 900.0), at("cerca", "BLOCK", 100.0), at("p", "PARKING", 1.0))
        val far = CameraSpot(40.0, -4.0, zoom = 13.0, bearing = 0.0)
        assertEquals(40.01, StonePlace.startingPoint(UserLocation(40.01, -4.0), school, far, blocks).lat)
        assertEquals(blocks[1].lat, StonePlace.startingPoint(UserLocation(41.0, -4.0), school, far, blocks).lat)
        assertEquals(40.0, StonePlace.startingPoint(null, school, far.copy(zoom = 17.0), blocks).lat)
        assertEquals(40.0, StonePlace.startingPoint(null, school, far, emptyList()).lat)
    }

    @Test fun las_piedras_en_el_mismo_punto_se_pintan_separadas_y_la_mas_antigua_no_se_mueve() {
        val stones = listOf(at("tercera", "BLOCK", 0.0).copy(createdAt = "3"), at("primera", "BLOCK", 0.0).copy(createdAt = "1"), at("segunda", "BLOCK", 0.5).copy(createdAt = "2"), at("lejos", "BLOCK", 10.0))
        val spots = StonePlace.spread(stones)
        assertEquals(setOf("segunda", "tercera"), spots.keys)
        val shown = stones.map { spots[it.id] ?: GeoPoint(it.lat, it.lon) }
        for (i in shown.indices) for (j in 0 until i) assertTrue(StonePlace.meters(shown[i].lat, shown[i].lon, shown[j].lat, shown[j].lon) >= 5, "$i y $j")
        assertEquals(spots, StonePlace.spread(stones.reversed()), "no depende del orden en que lleguen")
    }

    @Test fun la_que_se_aparta_no_cae_encima_de_una_vecina() {
        val east = 6 / (111_195.0 * cos(40.0 * PI / 180))
        val stones = listOf(at("a", "BLOCK", 0.0).copy(createdAt = "1"), at("tapada", "BLOCK", 0.0).copy(createdAt = "2"), at("vecina", "BLOCK", 0.0).copy(createdAt = "3", lon = -4.0 + east))
        val spots = StonePlace.spread(stones)
        assertEquals(setOf("tapada"), spots.keys)
        val shown = spots.getValue("tapada")
        for (s in stones - stones[1]) assertTrue(StonePlace.meters(shown.lat, shown.lon, s.lat, s.lon) >= 5, s.id)
    }

    @Test fun una_piedra_en_el_punto_de_un_parking_tambien_se_aparta() {
        assertEquals(setOf("piedra"), StonePlace.spread(listOf(at("piedra", "BLOCK", 0.0), at("p", "PARKING", 0.0))).keys)
        assertTrue(StonePlace.spread(listOf(at("muro", "BLOCK", 0.0).copy(geometry = "LINE"), at("b", "BLOCK", 0.0))).isEmpty(), "un muro se ve por su linea")
    }

    @Test fun la_punta_no_empieza_encima_de_una_piedra() {
        val school = School(id = "s", name = "s", location = null, region = null, style = null, rockType = null, lat = 40.0, lon = -4.0, source = null)
        val blocks = listOf(at("a", "BLOCK", 0.0))
        for (zoom in listOf(13.0, 18.0)) {
            val start = StonePlace.startingPoint(null, school, CameraSpot(40.0, -4.0, zoom = zoom, bearing = 0.0), blocks)
            assertEquals(8, StonePlace.meters(40.0, -4.0, start.lat, start.lon))
        }
        val east = StonePlace.beside(40.0, -4.0, emptyList())
        val next = StonePlace.beside(40.0, -4.0, blocks + blocks[0].copy(id = "b", lat = east.lat, lon = east.lon))
        assertTrue(StonePlace.meters(east.lat, east.lon, next.lat, next.lon) >= 5, "si el primer hueco esta cogido, el siguiente")
    }
}
