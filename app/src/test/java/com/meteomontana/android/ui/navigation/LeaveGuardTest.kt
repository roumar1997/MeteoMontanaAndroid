package com.meteomontana.android.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LeaveGuardTest {
    private val guard = LeaveGuard()
    private val form = Any()
    private var left = 0

    @Test fun `sin nada a medias se sale sin preguntar`() {
        guard.mark(form, false)
        guard.leave { left++ }
        assertEquals(1, left)
        assertNull(guard.asking)
    }

    @Test fun `con algo a medias no se sale hasta decir que si`() {
        guard.mark(form, true)
        guard.leave { left++ }
        assertEquals(0, left)
        assertNotNull(guard.asking)
        guard.stay()
        assertNull(guard.asking)
        guard.leave { left++ }
        val go = guard.asking!!
        guard.stay()
        guard.discard(go)
        assertEquals(1, left)
        guard.leave { left++ }
        assertEquals("ya descartado no vuelve a preguntar", 2, left)
    }

    @Test fun `otra pagina sin cambios no quita el aviso de la de debajo`() {
        guard.mark(form, true)
        guard.mark(Any(), false)
        guard.leave { left++ }
        assertEquals(0, left)
    }
}
