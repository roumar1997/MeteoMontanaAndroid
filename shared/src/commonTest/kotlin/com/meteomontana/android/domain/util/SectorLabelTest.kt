package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals

class SectorLabelTest {
    @Test fun shortNamesGoWhole() = assertEquals("CAÑADA", SectorLabel.of(" Cañada ", 0))

    @Test fun hiddenStonesAreCountedEvenWhenTheNameIsCut() =
        assertEquals("EL MUNDO AL REVÉS… (+12)", SectorLabel.of("El mundo al revés de abajo", 12))
}
