package com.meteomontana.android.ui.screens.propose

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TopoDrawingTest {
    private val line = listOf(Offset(0.1f, 0.9f), Offset(0.1f, 0.5f), Offset(0.1f, 0.1f))

    private fun drawing(vararg lines: List<Offset>) = TopoDrawing(lines.toList())

    @Test fun `deshacer quita el ultimo punto tocado`() {
        val d = drawing(emptyList())
        d.tap(0.2f, 0.8f); d.tap(0.2f, 0.4f)
        d.undo()
        assertEquals(1, d.points(0).size)
    }

    @Test fun `deshacer recupera una linea borrada`() {
        val d = drawing(line)
        d.clear()
        assertTrue(d.points(0).isEmpty())
        d.undo()
        assertEquals(line, d.points(0))
        assertFalse(d.canUndo)
    }

    @Test fun `ampliar con dos dedos deja la linea como estaba y no cuenta para deshacer`() {
        val d = drawing(line)
        d.strokeStart(0.7f, 0.7f); d.strokePoint(0.8f, 0.6f); d.strokeCancel()
        assertEquals(line, d.points(0))
        assertFalse(d.canUndo)
    }

    @Test fun `empezar sobre un punto lo mueve sin borrar la linea`() {
        val d = drawing(line)
        d.strokeStart(0.1f, 0.5f); d.strokePoint(0.3f, 0.5f); d.strokeEnd()
        assertEquals(3, d.points(0).size)
        assertEquals(0.3f, d.points(0)[1].x, 0.001f)
    }

    @Test fun `deshacer vuelve a la linea en la que se dibujo`() {
        val d = drawing(emptyList(), line)
        d.tap(0.5f, 0.5f)
        d.selected = 1
        d.undo()
        assertEquals(0, d.selected)
        assertTrue(d.points(0).isEmpty())
    }

    @Test fun `una linea antigua con cientos de puntos se limpia al corregirla`() {
        val dense = List(200) { Offset(0.5f, it / 200f) }
        val drawing = TopoDrawing(listOf(dense))
        drawing.strokeStart(0.5f, 0f)
        drawing.strokeEnd()
        assertTrue(drawing.points(0).size < 40)
        drawing.undo()
        assertEquals(200, drawing.points(0).size)
    }
}
