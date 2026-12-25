package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals

class PhotoFrameTest {
    @Test fun `las fotos cuadradas y apaisadas conservan su forma`() {
        assertEquals(1.0, PhotoFill.frameRatio(1.0, 360.0, 800.0), 0.001)
        assertEquals(1.0, PhotoFill.frameRatio(1.0, 393.0, 852.0), 0.001)
        assertEquals(1.5, PhotoFill.frameRatio(1.5, 360.0, 800.0), 0.001)
    }

    @Test fun `una vertical deja ver lo de debajo`() {
        val width = 360.0
        assertEquals(800 * 0.42, width / PhotoFill.frameRatio(0.46, width, 800.0), 0.01)
        assertEquals(800 * 0.42, width / PhotoFill.frameRatio(0.75, width, 800.0), 0.01, "la de un móvil")
        assertEquals(360 * 0.42, 800 / PhotoFill.frameRatio(0.75, 800.0, 360.0), 0.01, "ni en horizontal")
    }

    @Test fun `sin medidas aun vale la de la foto`() = assertEquals(0.46, PhotoFill.frameRatio(0.46, 0.0, 800.0))
}
