package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals

class DayLettersTest {
    @Test fun miercoles_es_X_en_espanol_y_W_en_ingles() {
        assertEquals("X", DayLetters.of("2026-06-17", "es"))
        assertEquals("W", DayLetters.of("2026-06-17", "en"))
    }

    @Test fun domingo_es_el_ultimo() = assertEquals("D", DayLetters.of("2026-06-21", "es"))

    @Test fun una_fecha_rara_ensena_sus_cifras() = assertEquals("99", DayLetters.of("2026-06-99", "es"))
}
