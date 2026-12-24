package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Block
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
}
