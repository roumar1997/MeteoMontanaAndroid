package com.meteomontana.android.ui.components.floating

import org.junit.Assert.assertEquals
import org.junit.Test

class MapTrayGeometryTest {
    private val g = MapTrayGeometry(controls = 200f, window = 226f, shrink = 96f, pill = 42f)

    @Test fun `la lista empieza donde acaba la ventana de mapa, dejando sitio al contador`() {
        assertEquals(384f, g.listTop)
    }

    @Test fun `el pliegue va de cero a uno y no se pasa`() {
        assertEquals(0f, g.progress(0f))
        assertEquals(0.5f, g.progress(48f))
        assertEquals(1f, g.progress(5_000f))
    }

    @Test fun `plegado, el mapa conserva su alto minimo bajo los controles`() {
        assertEquals(130f, g.clipTop - g.controls)
    }

    @Test fun `los toques por encima de la lista son del mapa`() {
        assertEquals(g.listTop, g.touchTop(0f))
        assertEquals(g.clipTop, g.touchTop(5_000f))
    }

    @Test fun `el mapa sube la mitad de lo que se encoge`() {
        assertEquals(0f, g.mapShift(0f), 0.001f)
        assertEquals(-48f, g.mapShift(1f))
    }

    @Test fun `sin nada que plegar cuenta como plegado`() {
        assertEquals(1f, g.copy(shrink = 0f).progress(0f))
    }
}
