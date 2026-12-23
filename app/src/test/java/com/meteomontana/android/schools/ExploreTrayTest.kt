package com.meteomontana.android.schools

import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.util.GeoSpot
import com.meteomontana.android.ui.screens.schools.ExploreGroup
import com.meteomontana.android.ui.screens.schools.explore.LineRow
import com.meteomontana.android.ui.screens.schools.explore.LineRows
import com.meteomontana.android.ui.screens.schools.explore.SchoolsPins
import com.meteomontana.android.ui.screens.schools.explore.trayFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las piezas sin pantalla de Escuelas: filas de «Vías y bloques», puntos y encuadre del mapa. */
class ExploreTrayTest {
    private fun hit(school: String, line: String, sector: String?) = LineSearchHit(
        schoolId = school, schoolName = school, blockId = "b", blockName = "b", lineId = line, lineName = line,
        grade = "6A", sectorName = sector, photoPath = null, linePath = null, startType = null
    )

    private fun group(id: String, vararg hits: LineSearchHit) = ExploreGroup(schoolId = id, schoolName = id, hits = hits.toList())
    private val withSectors = group("a", hit("a", "1", "Norte"), hit("a", "2", "Norte"), hit("a", "3", "Sur"))
    private val plain = group("b", hit("b", "4", null), hit("b", "5", null))
    private fun school(id: String, lat: Double) = School(id = id, name = id, location = null, region = null, style = null, rockType = null, lat = lat, lon = -3.7, source = null)

    @Test fun `todo empieza plegado y cada tarjeta se cierra sola`() {
        val rows = LineRows.grouped(listOf(withSectors, plain), emptySet(), emptySet(), searching = false)
        assertEquals(listOf("school-a", "school-b"), rows.map { it.key })
        assertTrue(rows.all { it.last })
    }

    @Test fun `una escuela sin sectores enseña sus lineas directamente`() {
        val rows = LineRows.grouped(listOf(withSectors, plain), setOf("b"), emptySet(), searching = false)
        assertEquals(listOf(false, false, true), rows.drop(1).map { it.last })
        assertTrue(rows.drop(2).all { it is LineRow.Line && !it.inSector })
    }

    @Test fun `al buscar se abre todo y solo la ultima fila cierra la tarjeta`() {
        val rows = LineRows.grouped(listOf(withSectors), emptySet(), emptySet(), searching = true)
        assertEquals(6, rows.size)
        assertEquals(1, rows.count { it.last })
        assertTrue(rows.last().last)
        assertEquals(rows.size, rows.map { it.key }.toSet().size)
    }

    @Test fun `la elegida va encima y una escuela fuera del catalogo no se pinta`() {
        val pins = SchoolsPins.schools(listOf(school("a", 40.0), school("b", 41.0)), { if (it == "b") 90 else 10 }, { false }, selected = "a")
        assertTrue(pins[0].order > pins[1].order)
        assertEquals(1, SchoolsPins.lines(listOf(withSectors, plain), mapOf("a" to school("a", 40.0)), { null }, null).size)
    }

    @Test fun `el encuadre incluye los puntos y a ti, y sin puntos no hay encuadre`() {
        assertNull(trayFrame(emptyList(), 40.0, -3.0))
        assertNotNull(trayFrame(listOf(GeoSpot(40.4, -3.7), GeoSpot(41.0, -3.9)), null, null))
        assertNotNull(trayFrame(listOf(GeoSpot(40.4, -3.7)), 40.0, -3.0))
    }
}
