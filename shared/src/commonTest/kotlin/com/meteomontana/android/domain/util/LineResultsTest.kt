package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.LineSearchHit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LineResultsTest {
    private fun hit(name: String?, block: String, sector: String? = null, grade: String? = null) = LineSearchHit(
        schoolId = "s", schoolName = "La Pedriza", blockId = block, blockName = block, lineId = name, lineName = name,
        grade = grade, sectorName = sector, photoPath = null, linePath = null, startType = null
    )

    private val hits = listOf(
        hit("Canción", "Piedra 1", "Collado", "7A"), hit("El techo", "Piedra 2", null, "5+"), hit(null, "Bola", " Collado ", "PROY")
    )

    @Test fun search_ignores_accents_and_looks_in_every_name() {
        assertEquals(listOf("Canción"), LineResults.matching(hits, "cancion").map { it.lineName })
        assertEquals(2, LineResults.matching(hits, "COLLADO").size)
        assertEquals(3, LineResults.matching(hits, "pedriza").size)
        assertEquals(3, LineResults.matching(hits, "  ").size)
    }

    @Test fun grade_span_uses_the_ladder_and_skips_projects() {
        assertEquals("5+" to "7A", LineResults.gradeSpan(hits, listOf("5", "5+", "6A", "7A")))
        assertNull(LineResults.gradeSpan(listOf(hits[2]), listOf("5", "5+")))
    }

    @Test fun lines_without_sector_go_last() {
        assertEquals(listOf("Collado", null), LineResults.sectors(listOf(hits[1], hits[0], hits[2])).map { it.name })
    }

    @Test fun thumbnail_centres_the_line_without_gaps() {
        // Foto apaisada 2:1 con la línea pegada a la derecha: se enseña la mitad derecha.
        val right = LineThumbCrop.place(2.0, listOf(0.9 to 0.2, 0.95 to 0.8))
        assertEquals(-1.0, right.left, 1e-9)
        assertEquals(0.0, right.top, 1e-9)
        assertEquals(-0.5, LineThumbCrop.place(2.0, emptyList()).left, 1e-9)
        assertEquals(0.0, LineThumbCrop.place(0.5, listOf(0.5 to 0.0)).top, 1e-9)
    }
}
