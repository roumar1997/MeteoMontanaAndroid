package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals

class DecimalsTest {
    @Test
    fun unDecimalConLaComaDelIdioma() {
        assertEquals("0,4", oneDecimal(0.44, "es"))
        assertEquals("0.4", oneDecimal(0.44, "en"))
        assertEquals("12,0", oneDecimal(11.96, "es"))
        assertEquals("0,0", oneDecimal(-0.01, "es"))
        assertEquals("-1,5", oneDecimal(-1.5, "es"))
    }

    @Test
    fun losNumerosYaEscritosTambien() {
        assertEquals("0,0 mm", localDecimals("0.0 mm", "es"))
        assertEquals("0.0 mm", localDecimals("0.0 mm", "en"))
        assertEquals("Seca. Buena", localDecimals("Seca. Buena", "es"))
    }
}
