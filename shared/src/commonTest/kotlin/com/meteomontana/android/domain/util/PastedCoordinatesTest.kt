package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PastedCoordinatesTest {
    private fun assertPoint(lat: Double, lon: Double, text: String) {
        val p = PastedCoordinates.parse(text)
        assertEquals(lat, p?.lat); assertEquals(lon, p?.lon)
    }

    @Test fun lo_que_copia_google_maps() {
        assertPoint(40.4168, -3.7038, "40.4168, -3.7038")
        assertPoint(40.4168, -3.7038, "40.4168,-3.7038")
        assertPoint(40.4168, -3.7038, "(40.4168, -3.7038)")
    }

    @Test fun con_coma_decimal() = assertPoint(40.4168, -3.7038, "40,4168 -3,7038")

    @Test fun un_enlace_con_su_zoom_no_confunde() = assertPoint(40.4168, -3.7038, "https://www.google.com/maps/@40.4168,-3.7038,17z")

    @Test fun lo_que_no_son_coordenadas() {
        assertNull(PastedCoordinates.parse("hola"))
        assertNull(PastedCoordinates.parse("40.4168"))
        assertNull(PastedCoordinates.parse("140.5, -3.7"))
    }
}
