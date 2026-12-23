package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LineNumberingTest {
    private val counts = listOf(2, 3)

    @Test fun los_numeros_siguen_de_una_foto_a_otra() {
        assertEquals(1, LineNumbering.number(counts, 0, 0, descending = false))
        assertEquals(3, LineNumbering.number(counts, 1, 0, descending = false))
        assertEquals(5, LineNumbering.number(counts, 1, 2, descending = false))
    }

    @Test fun de_derecha_a_izquierda_se_cuenta_al_reves() {
        assertEquals(5, LineNumbering.number(counts, 0, 0, descending = true))
        assertEquals(1, LineNumbering.number(counts, 1, 2, descending = true))
        assertEquals(-1, LineNumbering.step(descending = true))
    }

    @Test fun el_sentido_solo_cuenta_en_los_muros() {
        assertTrue(LineNumbering.descends("LINE", "RTL"))
        assertFalse(LineNumbering.descends("POINT", "RTL"))
        assertFalse(LineNumbering.descends("LINE", "LTR"))
    }
}
