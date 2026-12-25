package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals

class PhotoFrameTest {
    @Test fun `las fotos normales conservan su forma`() {
        assertEquals(0.75, PhotoFill.frameRatio(0.75, 360.0, 800.0), 0.001)
        assertEquals(0.75, PhotoFill.frameRatio(0.75, 393.0, 852.0), 0.001)
        assertEquals(1.5, PhotoFill.frameRatio(1.5, 360.0, 800.0), 0.001)
    }

    @Test fun `una captura de pantalla no se come la pantalla`() {
        val width = 360.0
        assertEquals(800 * 0.62, width / PhotoFill.frameRatio(0.46, width, 800.0), 0.01)
        assertEquals(360 * 0.62, 800 / PhotoFill.frameRatio(0.75, 800.0, 360.0), 0.01, "ni en horizontal")
    }

    @Test fun `sin medidas aun vale la de la foto`() = assertEquals(0.46, PhotoFill.frameRatio(0.46, 0.0, 800.0))
}
