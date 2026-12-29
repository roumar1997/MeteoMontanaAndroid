package com.meteomontana.android.schools

import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.usecase.schools.SchoolNeighbours
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SchoolNeighboursTest {
    private fun school(name: String, lat: Double, lon: Double) = School(name, name, null, null, null, null, lat, lon, null)

    private val zarzalejo = school("Zarzalejo", 40.535, -4.179)
    private val escorial = school("El Escorial", 40.590, -4.150)
    private val pedriza = school("La Pedriza", 40.750, -3.880)
    private val siurana = school("Siurana", 41.257, 0.932)
    private val all = listOf(siurana, pedriza, escorial, zarzalejo)

    @Test
    fun `salen las mas cercanas primero y sin aviso si estan lejos`() {
        val near = SchoolNeighbours.around("Robledo", 40.500, -4.230, all, limit = 2)
        assertEquals(listOf("Zarzalejo", "El Escorial"), near.map { it.school.name })
        assertTrue(near.none { it.repeated })
    }

    @Test
    fun `en el mismo sitio es la misma aunque se llame distinto`() {
        assertTrue(SchoolNeighbours.around("Las Machotas", 40.536, -4.180, all).first().repeated)
    }

    @Test
    fun `el mismo nombre sin acentos ni articulo avisa y va la primera aunque haya otras mas cerca`() {
        val near = SchoolNeighbours.around("pedríza", 40.620, -4.050, all, limit = 1)
        assertEquals(listOf("La Pedriza"), near.map { it.school.name })
        assertTrue(near.single().repeated)
    }

    @Test
    fun `el mismo nombre en la otra punta no es la misma`() {
        assertFalse(SchoolNeighbours.around("Siurana", 40.535, -4.300, all).any { it.repeated })
    }

    @Test
    fun `el mapa ensena las dos mas cercanas sin pegarse ni irse lejos`() {
        fun tall(lat: Double, lon: Double, schools: List<School>) =
            SchoolNeighbours.frame(lat, lon, SchoolNeighbours.around("x", lat, lon, schools)).let { (it.north - it.south) / 2 * 111.32 }
        assertEquals(6.0, tall(40.560, -4.165, all), 0.01)
        assertEquals(30.0, tall(40.548, -4.183, emptyList()), 0.01)
        val far = SchoolNeighbours.around("x", 40.680, -4.050, all)
        val frame = SchoolNeighbours.frame(40.680, -4.050, far)
        far.take(2).forEach { assertTrue(it.school.lat in frame.south..frame.north && it.school.lon in frame.west..frame.east) }
    }

    @Test
    fun `un nombre vacio o muy corto no coincide con todas`() {
        assertTrue(SchoolNeighbours.around("", 40.450, -4.300, all).none { it.repeated })
        assertTrue(SchoolNeighbours.around("la", 40.450, -4.300, all).none { it.repeated })
    }
}
