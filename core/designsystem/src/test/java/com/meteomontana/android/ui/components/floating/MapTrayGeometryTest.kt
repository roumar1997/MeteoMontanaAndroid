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

    @Test fun `la tarjeta de un punto se apoya en el borde del mapa`() {
        assertEquals(200f + 226f - 116f, g.cardTop(card = 116f, minMap = 96f, limit = 700f))
    }

    @Test fun `si la tarjeta es alta deja sitio al punto y monta sobre la lista`() {
        assertEquals(296f, g.cardTop(card = 180f, minMap = 96f, limit = 700f))
    }

    @Test fun `la tarjeta nunca acaba bajo las pestanas`() {
        assertEquals(250f, g.cardTop(card = 180f, minMap = 96f, limit = 430f))
        assertEquals(200f, g.cardTop(card = 400f, minMap = 96f, limit = 430f))
    }

    @Test fun `sin nada que plegar cuenta como plegado`() {
        assertEquals(1f, g.copy(shrink = 0f).progress(0f))
    }

    @Test fun `con el teclado la lista va pegada a los controles y el mapa no se mueve de donde estaba plegado`() {
        val t = g.copy(typing = true)
        assertEquals(t.controls + t.pill / 4f, t.listTop)
        assertEquals(t.listTop, t.touchTop(0f))
        assertEquals(g.mapShift(1f), t.mapShift(t.progress(0f)))
        assertEquals(g.foldedInsets(844f), t.foldedInsets(844f))
    }

    @Test fun `buscando se encuadra justo en la ventana que queda a la vista`() {
        val (top, bottom) = g.foldedInsets(844f)
        assertEquals(g.controls, top + g.mapShift(1f))
        assertEquals(g.clipTop, 844f - bottom + g.mapShift(1f))
    }
}
