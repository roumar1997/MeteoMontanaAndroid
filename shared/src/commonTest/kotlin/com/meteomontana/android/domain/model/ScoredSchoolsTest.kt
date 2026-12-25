package com.meteomontana.android.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class ScoredSchoolsTest {
    private val none = ScoredSchools(emptyList(), mapOf("a" to SchoolScore("a", 80, emptyList(), true)))

    @Test
    fun sinEscuelaOSinPrevisionNoCambiaNada() {
        assertSame(none, none.withScoreOf(null, null))
        assertSame(none, none.withScoreOf("b", null))
        assertEquals(80, none.score("a"))
    }
}
