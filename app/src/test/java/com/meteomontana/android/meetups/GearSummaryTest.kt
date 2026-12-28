package com.meteomontana.android.meetups

import com.meteomontana.android.EsTextSource
import com.meteomontana.android.ui.meetups.gearSummaryText
import org.junit.Assert.assertEquals
import org.junit.Test

class GearSummaryTest {
    init { EsTextSource.install() }

    @Test fun `el material sale siempre en el mismo orden`() {
        val one = gearSummaryText("""{"grigri":1,"crashpads":3,"cuerda":1,"cintas":2}""", null, gym = false)
        assertEquals(one, gearSummaryText("""{"cintas":2,"cuerda":1,"grigri":1,"crashpads":3}""", null, gym = false))
    }
}
