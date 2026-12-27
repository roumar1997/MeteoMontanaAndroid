package com.meteomontana.android.domain.usecase.map

import com.meteomontana.android.domain.util.CameraSpot
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WholeViewTest {
    private val whole = CameraSpot(40.54, -4.18, 15.0, 0.0)

    @Test fun `en la escuela entera no hay a donde volver`() {
        assertFalse(WholeView.isAway(null, whole))
        assertFalse(WholeView.isAway(whole, whole))
        assertFalse(WholeView.isAway(whole, whole.copy(lat = 40.5401, zoom = 15.2, bearing = 90.0)))
    }

    @Test fun `al acercarse, alejarse o arrastrar el mapa se puede volver`() {
        assertTrue(WholeView.isAway(whole, whole.copy(zoom = 16.5)))
        assertTrue(WholeView.isAway(whole, whole.copy(zoom = 14.3)))
        assertTrue(WholeView.isAway(whole, whole.copy(lon = -4.17)))
    }
}
