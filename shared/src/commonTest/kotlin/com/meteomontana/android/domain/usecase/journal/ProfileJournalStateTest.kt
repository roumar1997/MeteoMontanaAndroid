package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.SchoolScore
import com.meteomontana.android.domain.model.ScoredSchools
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileJournalStateTest {
    private val today = "2026-12-24"

    private fun entry(id: String, school: String? = "zarzalejo", status: String = "DONE", grade: String = "6a", date: String = "2026-12-01") = JournalSession(
        id, school, school, null, "Línea $id", grade, null, date, "${date}T10:00:00Z", lineId = id, status = status
    )

    private fun school(id: String) = School(id, id, null, "Madrid", null, null, 40.5, -4.1, null)
    private fun score(id: String, n: Int) = SchoolScore(id, n, emptyList(), true)

    @Test
    fun mientrasNoLlegaNoSeInventanCeros() {
        assertNull(ProfileJournalState.EMPTY.stats)
        assertNull(ProfileJournalState.EMPTY.missed().stats)
        assertTrue(ProfileJournalState.EMPTY.missed().failed)
    }

    @Test
    fun siFallaAlRefrescarSeQuedaLoQueSeVeia() {
        val s = ProfileJournalState.EMPTY.received(listOf(entry("a")), today).missed()
        assertFalse(s.failed)
        assertEquals(1, s.stats?.boulderCount)
    }

    @Test
    fun lasRepeticionesCuentanUnaVezEnLaListaPeroSeGuardan() {
        val s = ProfileJournalState.EMPTY.received(listOf(entry("a"), entry("a", date = "2026-12-08")), today)
        assertEquals(1, s.done.size)
        assertEquals(2, s.logged.size)
        assertEquals("2026-12-08", s.done.first().date)
    }

    @Test
    fun elMapaSaleLleguePrimeroElDiarioOLasEscuelas() {
        val places = ScoredSchools(listOf(school("zarzalejo")))
        val diaryFirst = ProfileJournalState.EMPTY.received(listOf(entry("a")), today).placed(places, today)
        val placesFirst = ProfileJournalState.EMPTY.placed(places, today).received(listOf(entry("a")), today)
        assertEquals(listOf("zarzalejo"), diaryFirst.climbed.map { it.id })
        assertEquals(diaryFirst.climbed, placesFirst.climbed)
    }

    @Test
    fun laMejorEscuelaParaMisProyectosEsLaDeMasNota() {
        val s = ProfileJournalState.EMPTY.received(listOf(entry("a", "pedriza", "PROJECT"), entry("b", "zarzalejo", "PROJECT")), today)
        assertEquals(null, s.bestProjectSchool()?.score)
        val scored = s.placed(ScoredSchools(listOf(school("pedriza"), school("zarzalejo")), mapOf("pedriza" to score("pedriza", 40), "zarzalejo" to score("zarzalejo", 88))), today)
        assertEquals(ProjectSchool("zarzalejo", 88), scored.bestProjectSchool())
        assertNull(ProfileJournalState.EMPTY.received(listOf(entry("a")), today).bestProjectSchool())
    }

    @Test
    fun daLaCaraElPrimerProyectoConFoto() {
        val s = ProfileJournalState.EMPTY.received(listOf(entry("a", status = "PROJECT"), entry("b", status = "PROJECT", date = "2026-11-01")), today)
        assertEquals("a", s.projectCover()?.id)
        assertEquals("b", s.described(mapOf("b" to ViaCatalogInfo("1", null, photoUrl = "https://x/y.jpg"))).projectCover()?.id)
    }
}
