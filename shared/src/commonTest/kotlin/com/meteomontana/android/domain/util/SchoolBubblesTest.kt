package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.map.GeoBounds
import com.meteomontana.android.domain.usecase.map.MapFrameRoom
import com.meteomontana.android.domain.usecase.map.MapGeometry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SchoolBubblesTest {
    private val zarzalejo = ClimbedSchool("z", "Zarzalejo", 40.535, -4.18, 43, "7b+")
    private val escorial = ClimbedSchool("e", "El Escorial", 40.566, -4.158, 4, "7a")
    private val albarracin = ClimbedSchool("a", "Albarracín", 40.388, -1.407, 38, "7c")
    private val all = listOf(zarzalejo, escorial, albarracin)

    private fun entry(school: String?, name: String?, grade: String?, status: String = "DONE") = JournalSession(
        id = "$school$name$grade$status", schoolId = school, schoolName = name, sector = null, blockName = "x", grade = grade,
        notes = null, date = "2026-11-01", createdAt = "", status = status
    )

    private fun group(zoom: Double, schools: List<ClimbedSchool> = all) = SchoolBubbles.group(schools, zoom) { it.first().name }

    @Test fun `las que se pisan van juntas y suman`() {
        val far = group(4.5)
        assertEquals(2, far.size)
        assertEquals(listOf("z", "e"), far.first().schools.map { it.id })
        assertEquals(47, far.first().ascents)
        assertEquals("7b+", far.first().maxGrade)
    }

    @Test fun `de cerca cada una va por su lado`() = assertEquals(3, group(12.0).size)

    @Test fun `mas ascensos es un circulo mas grande`() {
        val near = group(12.0).associateBy { it.main.id }
        assertTrue(near.getValue("z").size > near.getValue("e").size)
    }

    @Test fun `un nombre que pisaria a otro circulo cambia de lado`() {
        val north = ClimbedSchool("n", "Norte", 41.0, -4.0, 20, null)
        // Justo debajo, a un círculo de distancia: el nombre de la de arriba ya no cabe debajo.
        val south = ClimbedSchool("s", "Sur", 40.5, -4.0, 10, null)
        val sides = SchoolBubbles.group(listOf(north, south), 5.5) { it.first().name }.associate { it.main.id to it.side }
        assertTrue(sides["n"] != BubbleLabelSide.BELOW)
        assertEquals(BubbleLabelSide.BELOW, sides["s"])
    }

    @Test fun `solo lo hecho en escuelas con sitio conocido`() {
        val places = listOf(SchoolSpot("z", "Zarzalejo", 40.5, -4.1), SchoolSpot("a", "Albarracín", 40.4, -1.4))
        val out = SchoolBubbles.climbed(
            listOf(
                entry("z", "Zarzalejo", "6a"), entry("z", "Zarzalejo", "7a"), entry("z", "Zarzalejo", "8a", "PROJECT"),
                entry(null, "Albarracín", "6b"), entry("perdida", "Otra", "6c")
            ), places
        )
        assertEquals(listOf("z" to 2, "a" to 1), out.map { it.id to it.ascents })
        assertEquals("7a", out.first().maxGrade)
    }

    /** Pantalla de 390 × 844 con las tarjetas dejando libre solo de [top] a [bottom]: ningún círculo se sale, ni su nombre si [names]. */
    private fun allFit(schools: List<ClimbedSchool>, top: Double, bottom: Double, names: Boolean = true) {
        val label = if (names) 15 else 0
        val name = { it: List<ClimbedSchool> -> if (it.size == 1) it.first().name else "${it.first().name} y ${it.size - 1} más" }
        val f = SchoolBubbles.frameIn(schools, 390.0 - 112, bottom - top - 16, name)!!
        val room = MapFrameRoom(390.0, 844.0, top = top + 8, bottom = 844 - bottom + 8, side = 56.0)
        val camera = MapGeometry.cameraToFit(GeoBounds(f.south, f.west, f.north, f.east), room)!!
        val world = 512 * 2.0.pow(camera.zoom)
        fun y(lat: Double) = ln(tan(PI / 4 + lat * PI / 360)) / (2 * PI)
        // MapLibre no deja ver más allá de los polos: si el mundo no llega, recolocaría la cámara.
        assertTrue(abs(y(camera.center.lat)) * world + 844 / 2 <= world / 2, "el mapa se movería solo")
        SchoolBubbles.group(schools, camera.zoom, name).forEach { b ->
            val x = 195 + (b.main.lon - camera.center.lon) / 360 * world
            val up = 422 - (y(b.main.lat) - y(camera.center.lat)) * world
            val r = b.size / 2
            assertTrue(up - r - (if (b.side == BubbleLabelSide.ABOVE) label else 0) >= top, "${b.main.name} bajo la tarjeta de arriba")
            assertTrue(up + r + (if (b.side == BubbleLabelSide.BELOW) label else 0) <= bottom, "${b.main.name} bajo la tarjeta de abajo")
            assertTrue(x - r >= 0 && x + r <= 390, "${b.main.name} fuera por un lado")
        }
    }

    @Test fun `los circulos caben enteros entre las tarjetas`() {
        val madrid = zarzalejo.copy(ascents = 300)
        val cadiz = ClimbedSchool("c", "San Bartolo", 36.09, -5.72, 3, "6b")
        val pirineos = ClimbedSchool("p", "Rodellar", 42.28, -0.08, 12, "8a")
        val canarias = ClimbedSchool("t", "Tamadaba", 28.05, -15.69, 6, "7a")
        for (free in listOf(300.0 to 507.0, 387.0 to 507.0, 101.0 to 700.0)) {
            allFit(listOf(madrid), free.first, free.second)
            allFit(listOf(madrid, escorial), free.first, free.second)
            allFit(listOf(madrid, cadiz, pirineos), free.first, free.second)
            // De Canarias a Pirineos en la franja mínima caben los círculos, pero no todos los nombres.
            allFit(listOf(madrid, cadiz, pirineos, canarias), free.first, free.second, names = free.second - free.first > 120)
        }
    }

    @Test fun `sin sitio o sin escuelas no hay encuadre`() {
        assertNull(SchoolBubbles.frameIn(emptyList(), 200.0, 200.0) { "" })
        assertNull(SchoolBubbles.frameIn(all, 200.0, 0.0) { "" })
    }

    @Test fun `una sola escuela se encuadra con aire alrededor`() {
        val f = SchoolBubbles.frame(listOf(zarzalejo))!!
        assertTrue(f.north > f.south && f.east > f.west)
        assertNull(SchoolBubbles.frame(emptyList()))
    }

    @Test fun `dos en el mismo sitio no se separan acercando`() {
        assertTrue(SchoolBubbles.sameSpot(listOf(zarzalejo, zarzalejo.copy(id = "z2"))))
        assertFalse(SchoolBubbles.sameSpot(listOf(zarzalejo, albarracin)))
    }
}
