package com.meteomontana.android.detail

import com.meteomontana.android.ui.screens.detail.BOULDER_GRADES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cómo se escriben las líneas para el servidor se prueba en `QueuedStoneTest`, que lo comparten las dos apps. */
class BoulderBloqueFormTest {

    @Test fun `BOULDER_GRADES contiene los grados esperados de la PWA`() {
        // Si esta lista cambia, los chips de grado en la UI cambian y se
        // rompe la paridad con la PWA.
        assertEquals(24, BOULDER_GRADES.size)
        assertTrue("debe contener 3 (mínimo)", BOULDER_GRADES.contains("3"))
        assertTrue("debe contener 9a (máximo realista)", BOULDER_GRADES.contains("9a"))
        assertTrue("debe contener PROY", BOULDER_GRADES.contains("PROY"))
        assertTrue("debe contener 6a, 6b, 6c con sus +", BOULDER_GRADES.containsAll(
            listOf("6a", "6a+", "6b", "6b+", "6c", "6c+")
        ))
        assertTrue("debe contener 7a-7c con sus +", BOULDER_GRADES.containsAll(
            listOf("7a", "7a+", "7b", "7b+", "7c", "7c+")
        ))
        assertTrue("debe contener 8a-8c con sus +", BOULDER_GRADES.containsAll(
            listOf("8a", "8a+", "8b", "8b+", "8c", "8c+")
        ))
    }
}
