package com.meteomontana.android

import com.meteomontana.android.domain.util.SearchText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SearchTextTest {
    @Test fun ignoresAccentsAndCaseBothWays() {
        assertTrue(SearchText.matches("albarracin", "Albarracín"))
        assertTrue(SearchText.matches(" ALBARRACÍN ", "Albarracin"))
        assertTrue(SearchText.matches("pena", null, "La Peña"))
        assertFalse(SearchText.matches("pedriza", "Albarracín", null))
    }

    @Test fun blankMatchesEverything() {
        assertTrue(SearchText.matches("  ", null))
        assertEquals("aeioun", SearchText.normalize("ÁÉÍÓÜÑ"))
    }
}
