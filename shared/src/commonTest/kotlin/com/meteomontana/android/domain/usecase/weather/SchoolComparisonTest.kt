package com.meteomontana.android.domain.usecase.weather

import kotlin.test.Test
import kotlin.test.assertEquals

class SchoolComparisonTest {
    private fun school(id: String, score: Int, dry: Boolean = true, km: Double? = null) = ComparedSchool(id, id, score, dry, null, km, 10, 5, 50, 0, null, null, null)

    @Test fun gana_la_de_mas_nota() = assertEquals("b", SchoolComparison.winner(listOf(school("a", 60), school("b", 80)))?.id)

    @Test fun con_la_misma_nota_gana_la_seca_y_luego_la_cercana() {
        assertEquals("b", SchoolComparison.winner(listOf(school("a", 80, dry = false), school("b", 80)))?.id)
        assertEquals("b", SchoolComparison.winner(listOf(school("a", 80, km = 40.0), school("b", 80, km = 10.0)))?.id)
    }

    @Test fun solo_destaca_lo_que_es_mejor_que_lo_demas() {
        assertEquals(setOf(1), SchoolComparison.lowest(listOf(12.0, 5.0, 9.0)))
        assertEquals(emptySet(), SchoolComparison.lowest(listOf(5.0, 5.0)))
        assertEquals(emptySet(), SchoolComparison.lowest(listOf(null, 5.0)))
        assertEquals(setOf(0, 2), SchoolComparison.lowest(listOf(5.0, 9.0, 5.0)))
    }
}
