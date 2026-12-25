package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlacingCameraTest {
    private val school = CameraSpot(40.0, -4.0, 14.0, 0.0)
    private val close = CameraSpot(40.01, -4.02, 18.0, 0.0)
    private val camera = PlacingCamera()
    private fun placing(now: CameraSpot) = camera.update(onMap = true, open = true, sent = false, now = now)
    private fun form(now: CameraSpot) = camera.update(onMap = false, open = true, sent = false, now = now)
    private fun closed(now: CameraSpot) = camera.update(onMap = false, open = false, sent = false, now = now)

    @Test fun `cancelar devuelve el mapa a donde estaba al empezar`() {
        assertNull(placing(school)); assertNull(placing(close))
        assertEquals(school, closed(close))
        assertNull(closed(school), "solo se vuelve una vez")
    }

    @Test fun `ir y volver del formulario no olvida el principio`() {
        placing(school); assertNull(form(close)); placing(close)
        assertEquals(school, closed(close))
    }

    @Test fun `al enviar el mapa se queda donde esta lo nuevo`() {
        placing(school); form(close)
        assertNull(camera.update(onMap = false, open = true, sent = true, now = close))
        assertNull(closed(close))
    }

    @Test fun `cerrar algo que no llego al mapa no lo mueve`() {
        form(school)
        assertNull(closed(school))
    }
}
