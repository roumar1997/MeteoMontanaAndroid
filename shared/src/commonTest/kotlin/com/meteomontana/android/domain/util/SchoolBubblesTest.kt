package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.JournalSession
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
