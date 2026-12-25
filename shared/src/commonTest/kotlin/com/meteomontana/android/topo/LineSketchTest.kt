package com.meteomontana.android.topo

import com.meteomontana.android.domain.util.LineSketch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Los gestos del editor de líneas. */
class LineSketchTest {
    private val line = listOf(0.1f to 0.9f, 0.1f to 0.5f, 0.1f to 0.1f)
    private fun sketch(vararg lines: List<Pair<Float, Float>>) = LineSketch(lines.toList())
    private fun LineSketch.drag(vararg points: Pair<Float, Float>) {
        strokeStart(points.first().first, points.first().second)
        points.drop(1).forEach { strokePoint(it.first, it.second) }
        strokeEnd()
    }

    @Test fun `deshacer quita el ultimo punto tocado`() {
        val d = sketch(emptyList())
        d.tap(0.2f, 0.8f); d.tap(0.2f, 0.4f)
        d.undo()
        assertEquals(1, d.current.size)
    }

    @Test fun `deshacer recupera una linea borrada`() {
        val d = sketch(line)
        d.clear()
        assertTrue(d.current.isEmpty())
        d.undo()
        assertEquals(line, d.current)
    }

    @Test fun `deshacer va toque a toque hasta vaciar la linea`() {
        val d = sketch(emptyList())
        listOf(0.9f, 0.6f, 0.3f).forEach { d.tap(0.5f, it) }
        listOf(2, 1, 0).forEach { left -> assertTrue(d.canUndo); d.undo(); assertEquals(left, d.current.size) }
        assertFalse(d.canUndo)
        d.undo()
        assertTrue(d.current.isEmpty())
    }

    @Test fun `un trazo seguido se deshace de una vez y los toques que lo siguen uno a uno`() {
        val d = sketch(emptyList())
        d.drag(0.5f to 0.9f, 0.7f to 0.7f, 0.5f to 0.5f)
        val stroke = d.current
        d.tap(0.5f, 0.3f); d.tap(0.5f, 0.1f)
        d.undo(); d.undo()
        assertEquals(stroke, d.current)
        d.undo()
        assertTrue(d.current.isEmpty())
    }

    @Test fun `una linea que ya venia dibujada se deshace punto a punto`() {
        val d = sketch(line)
        d.tap(0.5f, 0.1f)
        d.undo()
        assertEquals(line, d.current)
        d.undo()
        assertEquals(line.dropLast(1), d.current)
        d.undo(); d.undo()
        assertTrue(d.current.isEmpty())
        assertFalse(d.canUndo)
    }

    @Test fun `en una antigua con cientos de puntos cada paso se nota`() {
        val d = sketch(List(200) { 0.5f to it / 200f })
        d.undo()
        assertTrue(d.current.size < 40)
    }

    @Test fun `ampliar con dos dedos deja la linea como estaba y no cuenta para deshacer`() {
        val d = sketch(line)
        d.strokeStart(0.7f, 0.7f); d.strokePoint(0.8f, 0.6f); d.strokeCancel()
        assertEquals(line, d.current)
        assertFalse(d.drawing)
        // El paso anterior sigue siendo el último punto, no el gesto cancelado.
        d.undo()
        assertEquals(line.dropLast(1), d.current)
    }

    @Test fun `empezar sobre un punto lo mueve sin borrar la linea`() {
        val d = sketch(line)
        d.drag(0.1f to 0.5f, 0.3f to 0.5f)
        assertEquals(listOf(line[0], 0.3f to 0.5f, line[2]), d.current)
    }

    @Test fun `arrastrar desde el final sigue la linea`() {
        val d = sketch(line)
        d.drag(0.1f to 0.1f, 0.3f to 0.1f, 0.6f to 0.1f)
        assertEquals(line + (0.6f to 0.1f), d.current)
        // También cuando solo hay un punto tocado.
        val one = sketch(emptyList())
        one.tap(0.5f, 0.9f)
        one.drag(0.5f to 0.9f, 0.5f to 0.6f, 0.5f to 0.3f)
        assertEquals(listOf(0.5f to 0.9f, 0.5f to 0.3f), one.current)
    }

    @Test fun `coger la linea por en medio la dobla sin borrarla`() {
        val s = sketch(listOf(0.5f to 0.9f, 0.5f to 0.5f, 0.5f to 0.1f))
        s.drag(0.5f to 0.7f, 0.6f to 0.7f, 0.7f to 0.7f)
        assertEquals(listOf(0.5f to 0.9f, 0.7f to 0.7f, 0.5f to 0.5f, 0.5f to 0.1f), s.current)
        s.undo()
        assertEquals(3, s.current.size)
    }

    @Test fun `empezar lejos de la linea la traza de nuevo`() {
        val s = sketch(listOf(0.5f to 0.9f, 0.5f to 0.5f, 0.5f to 0.1f))
        s.drag(0.1f to 0.9f, 0.1f to 0.5f, 0.1f to 0.1f)
        assertEquals(0.1f, s.current.first().first, 0.01f)
    }

    @Test fun `arrastrar el final hacia atras lo acorta`() {
        val d = sketch(line)
        d.drag(0.1f to 0.1f, 0.1f to 0.2f, 0.1f to 0.3f)
        assertEquals(line.dropLast(1) + (0.1f to 0.3f), d.current)
    }

    @Test fun `dejar el dedo en el final sin moverlo no cambia nada`() {
        val d = sketch(line)
        d.drag(0.1f to 0.1f, 0.101f to 0.101f)
        assertEquals(line, d.current)
        d.undo()
        assertEquals(2, d.current.size, "ese gesto no puede costar un deshacer")
    }

    @Test fun `deshacer solo toca la linea elegida`() {
        val d = sketch(emptyList(), emptyList())
        d.tap(0.5f, 0.5f)
        d.selected = 1
        assertFalse(d.canUndo)
        d.tap(0.2f, 0.2f)
        d.selected = 0
        d.undo()
        assertTrue(d.current.isEmpty())
        assertEquals(1, d.lines[1].size)
    }

    @Test fun `una linea antigua con cientos de puntos se limpia al corregirla`() {
        val d = sketch(List(200) { 0.5f to it / 200f })
        d.strokeStart(0.5f, 0f); d.strokeEnd()
        assertTrue(d.current.size < 40)
        d.undo()
        assertEquals(200, d.current.size)
    }

    @Test fun `con unir apagado una linea pegada a otra se queda donde se dibuja`() {
        val beside = listOf(0.12f to 0.9f, 0.12f to 0.1f)
        val off = sketch(emptyList(), line).apply { joins = false }
        off.drag(*beside.toTypedArray())
        assertEquals(beside, off.current)
        assertTrue(off.joints.isEmpty())
        val on = sketch(emptyList(), line)
        on.drag(*beside.toTypedArray())
        assertEquals(line, on.current)
        assertTrue(on.joints.isEmpty(), "van juntas de punta a punta: no hay donde marcar")
    }

    @Test fun `a mitad de un trazo nada cambia de sitio`() {
        val s = sketch(emptyList(), emptyList())
        s.strokeStart(0.1f, 0.9f); s.strokePoint(0.1f, 0.5f); s.strokePoint(0.1f, 0.1f)
        assertEquals(false, s.isDrawn(0))
        s.strokeEnd()
        assertEquals(true, s.isDrawn(0))
    }

    @Test fun `la siguiente sin dibujar`() {
        val d = LineSketch(listOf(emptyList(), line, emptyList()), first = 1)
        assertEquals(2, d.nextUndrawn())
        d.selected = 2
        assertEquals(0, d.nextUndrawn())
        assertNull(sketch(line).nextUndrawn())
        assertTrue(d.hasOthers)
        assertFalse(sketch(line, emptyList()).hasOthers)
    }
}
