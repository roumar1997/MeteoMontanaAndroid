package com.meteomontana.android.domain.usecase.map

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.util.CameraSpot
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SectorAreasTest {
    private val zoom = 15.0

    private fun block(id: String, type: String, lat: Double, lon: Double, sector: String? = null, name: String = id) = Block(
        id = id, schoolId = "s", type = type, name = name, lat = lat, lon = lon, photoPath = null, description = null,
        createdByUid = "", createdAt = "", lines = emptyList(), sectorBlockId = sector
    )

    private val pradera = listOf(
        block("pradera", "ZONE", 40.5400, -4.1800, name = "Pradera"),
        block("p1", "BLOCK", 40.5402, -4.1802, "pradera"), block("p2", "BLOCK", 40.5410, -4.1790, "pradera"), block("p3", "BLOCK", 40.5398, -4.1785, "pradera")
    )
    private val lejos = listOf(block("equipo", "ZONE", 40.5500, -4.1700, name = "Equipo A"), block("e1", "BLOCK", 40.5500, -4.1700, "equipo"))
    private val all = pradera + lejos

    @Test fun `cada zona rodea sus piedras y cuenta cuantas tiene`() {
        val areas = SectorAreas.of(all, all, zoom).associateBy { it.id }
        assertEquals(3, areas.getValue("pradera").count)
        assertEquals("Pradera", areas.getValue("pradera").name)
        val ring = areas.getValue("pradera").outline
        assertTrue(ring.minOf { it.lat } < 40.5398 && ring.maxOf { it.lat } > 40.5410)
        assertTrue(ring.minOf { it.lon } < -4.1802 && ring.maxOf { it.lon } > -4.1785)
    }

    @Test fun `con las piedras recogidas queda el nombre con su numero y sin contorno`() {
        val area = SectorAreas.of(all.filterNot { it.sectorBlockId == "pradera" }, all, zoom).first { it.id == "pradera" }
        assertEquals(3, area.count)
        assertTrue(area.outline.isEmpty())
        assertFalse(area.needsPin)
    }

    @Test fun `sin la capa de sectores no hay zonas`() =
        assertTrue(SectorAreas.of(all.filterNot { it.type == "ZONE" }, all, zoom).isEmpty())

    @Test fun `dos sectores en el mismo sitio no escriben un nombre encima del otro`() {
        val crowd = (1..40).map { block("z$it", "ZONE", 40.54, -4.18, name = "Sector numero $it") }
        val areas = SectorAreas.of(crowd, crowd, zoom)
        assertTrue(areas.any { it.name != null })
        assertTrue(areas.any { it.name == null })
        assertTrue(areas.filter { it.name == null }.all { it.needsPin })
        val named = areas.filter { it.name != null }
        assertEquals(named.size, named.map { it.label }.distinct().size)
    }

    @Test fun `cada nombre queda mas cerca de su zona que de la vecina`() {
        val column = (0..3).flatMap { i ->
            val lat = 40.5400 + i * 0.0012
            listOf(block("s$i", "ZONE", lat, -4.18, name = "Sector $i"), block("b$i", "BLOCK", lat, -4.18, "s$i"))
        }
        SectorAreas.of(column, column, zoom).forEach { a ->
            assertNotNull(a.name)
            val nearest = column.filter { it.type == "BLOCK" }.minBy { (it.lat - a.label.lat).let { d -> d * d } }
            assertEquals(a.id, nearest.sectorBlockId)
        }
    }

    @Test fun `tres zonas juntas no se cambian el nombre`() {
        fun zone(id: String, name: String, vararg at: Pair<Double, Double>) =
            listOf(block(id, "ZONE", at[0].first, at[0].second, name = name)) + at.mapIndexed { i, p -> block("$id$i", "BLOCK", p.first, p.second, id) }
        val place = zone("campo", "Campo de fútbol", 40.539322 to -4.177068, 40.539374 to -4.176728) +
            zone("alunecer", "Alunecer", 40.538180 to -4.177753, 40.538355 to -4.178255, 40.538582 to -4.177870) +
            zone("mundo", "Mundo al revés", 40.536798 to -4.174500, 40.537539 to -4.175047, 40.538861 to -4.175123) +
            zone("equipo", "Equipo A", 40.536806 to -4.179805, 40.536873 to -4.179673) +
            zone("inferior", "Pradera inferior", 40.535496 to -4.179773, 40.535866 to -4.179867) +
            zone("pradera", "Pradera", 40.534902 to -4.179661, 40.535556 to -4.178973, 40.536129 to -4.177036)
        listOf(14.0, 14.25, 14.5, 14.75, 15.0, 15.25, 15.5).forEach { zoom ->
            val areas = SectorAreas.of(place, place, zoom)
            areas.forEach { a ->
                assertNotNull(a.name, "$zoom ${a.id}")
                fun away(o: SectorArea): Double {
                    val dLat = maxOf(o.outline.minOf { it.lat } - a.label.lat, a.label.lat - o.outline.maxOf { it.lat }, 0.0)
                    val dLon = maxOf(o.outline.minOf { it.lon } - a.label.lon, a.label.lon - o.outline.maxOf { it.lon }, 0.0) * 0.76
                    return dLat * dLat + dLon * dLon
                }
                // Pradera inferior está metida en el rectángulo de Pradera, y a su izquierda se acaba la pantalla.
                if (a.id != "inferior") assertTrue(areas.filter { it.id != a.id }.none { away(it) < away(a) }, "$zoom ${a.id} parece de otra zona")
            }
        }
    }

    @Test fun `no se rehacen si nada ha cambiado`() {
        val cache = SectorAreasCache()
        val first = cache.of(all, all, zoom, null, null)
        assertTrue(first === cache.of(all.toList(), all.toList(), zoom, null, null))
        assertFalse(first === cache.of(all, all, 15.5, null, null))
    }

    @Test fun `tocar el nombre o el hueco de la zona va al sector, y tocar una piedra no`() {
        val areas = SectorAreas.of(all, all, zoom)
        val area = areas.first { it.id == "pradera" }
        assertEquals("pradera", SectorAreas.hit(areas, all, area.label, zoom))
        assertNull(SectorAreas.hit(areas, all, GeoPoint(40.5410, -4.1790), zoom))
        assertEquals("pradera", SectorAreas.hit(areas, pradera.take(1), GeoPoint(40.5404, -4.1791), zoom))
        assertNull(SectorAreas.hit(areas, all, GeoPoint(40.5450, -4.1750), zoom))
    }

    /** Albarracín en un iPhone (2026-12-27): «Arrastradero» y «Valle de la Madera» salían debajo de los botones de la derecha. */
    @Test fun `con la escuela entera en pantalla ningun nombre se sale ni queda bajo los botones`() {
        val sectors = listOf(
            Triple("Arrastradero", 40.38595, -1.40000), Triple("Entreaguas", 40.39075, -1.40770), Triple("La fuente", 40.38894, -1.40350),
            Triple("La fuente este", 40.38840, -1.39890), Triple("La Senda", 40.39136, -1.41050), Triple("Mezquita", 40.39270, -1.41620),
            Triple("Parking", 40.38876, -1.40980), Triple("Techos", 40.39190, -1.39830), Triple("Tierra media", 40.39650, -1.41535),
            Triple("Valle de la Madera", 40.38990, -1.39906)
        )
        val blocks = sectors.flatMap { (name, lat, lon) -> listOf(block(name, "ZONE", lat, lon), block("$name 1", "BLOCK", lat, lon, name)) }
        val room = MapFrameRoom(390.0, 844.0, top = 328.0, bottom = 402.0, side = 40.0, right = MapFrameRoom.BESIDE_CONTROLS)
        val camera = MapGeometry.cameraToFit(MapGeometry.boundsForVisibleBlocks(blocks)!!, room)!!
        val whole = WholeFrame(CameraSpot(camera.center.lat, camera.center.lon, camera.zoom, 0.0), room)
        val areas = SectorAreas.of(blocks, blocks, SectorAreas.step(camera.zoom), null, whole)
        val named = areas.filter { it.name != null }
        assertTrue(named.size >= 8, "solo salen ${named.size}")
        val world = 512 * 2.0.pow(camera.zoom)
        named.forEach { a ->
            val x = 195 + (a.label.lon - camera.center.lon) / 360 * world
            val half = ((a.name!!.length + 3) * 6.9 + 18) / 2
            assertTrue(x - half >= 0 && x + half <= 390 - 54, "${a.name} de ${x - half} a ${x + half}")
        }
    }

    @Test fun `de cerca vuelve el mapa de siempre`() {
        assertTrue(SectorAreas.isFar(15.3))
        assertFalse(SectorAreas.isFar(16.5))
        assertEquals(15.25, SectorAreas.step(15.37))
        assertNotNull(SectorAreas.of(emptyList(), emptyList(), zoom))
    }
}
