package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BubbleDockTest {
    private val area = BubbleArea(width = 390.0, height = 800.0, top = 50.0, bottom = 80.0)

    @Test fun `sin moverla va abajo a la derecha y sube lo que le piden`() {
        assertEquals(BubblePoint(328.0, 664.0), BubbleDock.place(null, area, 0.0))
        assertEquals(BubblePoint(328.0, 598.0), BubbleDock.place(null, area, 66.0))
    }

    @Test fun `movida se queda donde se dejo aunque la pantalla pida subirla`() {
        val spot = assertNotNull(BubbleDock.drop(30.0, 300.0, area, 0.0))
        assertFalse(spot.right)
        assertEquals(BubblePoint(14.0, 300.0), BubbleDock.place(spot, area, 0.0))
        assertEquals(BubbleDock.place(spot, area, 0.0), BubbleDock.place(spot, area, 200.0))
    }

    @Test fun `se pega al lado mas cercano`() {
        assertTrue(assertNotNull(BubbleDock.drop(180.0, 300.0, area, 0.0)).right)
        assertFalse(assertNotNull(BubbleDock.drop(160.0, 300.0, area, 0.0)).right)
    }

    @Test fun `ni tapa las pestanas ni la hora ni se sale`() {
        assertEquals(BubblePoint(328.0, 664.0), BubbleDock.drag(900.0, 900.0, area))
        assertEquals(BubblePoint(14.0, 58.0), BubbleDock.drag(-50.0, -50.0, area))
    }

    @Test fun `soltarla en su esquina la devuelve a su sitio`() {
        assertNull(BubbleDock.drop(320.0, 650.0, area, 0.0))
        assertNull(BubbleDock.drop(320.0, 600.0, area, 66.0))
        assertNotNull(BubbleDock.drop(320.0, 500.0, area, 0.0))
    }

    @Test fun `en otra pantalla guarda la proporcion`() {
        val spot = assertNotNull(BubbleDock.drop(14.0, 361.0, area, 0.0))
        val small = BubbleArea(320.0, 500.0, 50.0, 80.0)
        assertEquals(BubblePoint(14.0, 211.0), BubbleDock.place(spot, small, 0.0))
    }

    @Test fun `sin sitio no se rompe`() {
        val tiny = BubbleArea(60.0, 100.0, 50.0, 80.0)
        assertEquals(BubblePoint(14.0, 58.0), BubbleDock.place(null, tiny, 30.0))
        assertEquals(1.0, BubbleDock.drop(0.0, 0.0, tiny, 0.0)?.height ?: 1.0)
    }

    @Test fun `se guarda y se recupera`() {
        val spot = BubbleSpot(false, 0.25)
        assertEquals(spot, BubbleDock.decode(BubbleDock.encode(spot)))
        assertNull(BubbleDock.decode(BubbleDock.encode(null)))
        listOf(null, "", "X0.5", "R", "Rx", "R7").forEach { assertNull(BubbleDock.decode(it)) }
    }
}
