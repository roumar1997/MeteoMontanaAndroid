package com.meteomontana.android.topo

import com.meteomontana.android.domain.util.TopoJoin
import com.meteomontana.android.domain.util.TopoLineData
import com.meteomontana.android.domain.util.jointIndices
import com.meteomontana.android.domain.util.sharedSegmentLines
import com.meteomontana.android.domain.util.withSharedVertices
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Seguir a otra línea con el dedo, en una foto alta y estrecha en pantalla (225 × 487): el caso de las capturas de Álvaro. */
class TopoJoinTest {
    private val aspect = 487f / 225f
    private val reach = 16f / 225f
    private val zigzag = listOf(0.45f to 0.15f, 0.2f to 0.28f, 0.2f to 0.44f, 0.34f to 0.57f, 0.27f to 0.63f)
    private fun join(vararg others: List<Pair<Float, Float>>) = TopoJoin(others.toList(), aspect, reach)

    /** Un dedo que va por [path] con un temblor de [wobble] puntos de pantalla, avisando cada pocos puntos. */
    private fun finger(path: List<Pair<Float, Float>>, wobble: Float = 7f): List<Pair<Float, Float>> {
        var k = 0
        return path.zipWithNext().flatMap { (a, b) ->
            (0 until 20).map { i ->
                k++
                val shake = wobble * sin(k * PI / 9).toFloat()
                (a.first + (b.first - a.first) * i / 20 + shake / 225f) to (a.second + (b.second - a.second) * i / 20 + shake / 487f)
            }
        } + path.last()
    }

    /** Longitud de [line] que se pinta como camino compartido con [other], en puntos de pantalla. */
    private fun sharedLength(line: List<Pair<Float, Float>>, other: List<Pair<Float, Float>>): Float {
        val both = withSharedVertices(listOf(line, other))
        val keys = sharedSegmentLines(both.map { TopoLineData(null, null, null, it) })
        return both[0].zipWithNext().filter { (a, b) -> sharedSegmentLines(listOf(both[1], listOf(a, b)).map { TopoLineData(null, null, null, it) }).keys.any { it in keys } }
            .map { (a, b) -> hypot((a.first - b.first) * 225, (a.second - b.second) * 487) }.sum()
    }

    private fun length(line: List<Pair<Float, Float>>) = line.zipWithNext { a, b -> hypot((a.first - b.first) * 225, (a.second - b.second) * 487) }.sum()

    @Test fun `repasar una linea entera con el dedo la copia entera`() {
        assertEquals(zigzag, join(zigzag).stroke(finger(zigzag)))
    }

    @Test fun `al reves tambien`() {
        assertEquals(zigzag.reversed(), join(zigzag).stroke(finger(zigzag.reversed())))
    }

    @Test fun `mismo inicio, camino comun y luego se separa`() {
        val out = join(zigzag).stroke(finger(listOf(zigzag[0], zigzag[1], zigzag[2], 0.7f to 0.6f)))
        assertEquals(zigzag[0], out.first())
        assertTrue(zigzag[1] in out && zigzag[2] in out, "$out")
        assertEquals(0.7f to 0.6f, out.last())
        val common = length(zigzag.take(3))
        assertTrue(sharedLength(out, zigzag) > common * 0.85f, "compartido ${sharedLength(out, zigzag)} de $common")
    }

    @Test fun `entrar y salir a mitad de tramo tambien se comparte`() {
        val wall = listOf(0.5f to 0.9f, 0.5f to 0.1f)
        val out = join(wall).stroke(finger(listOf(0.1f to 0.85f, 0.5f to 0.7f, 0.5f to 0.35f, 0.9f to 0.2f), wobble = 2f))
        assertTrue(sharedLength(out, wall) > 0.25f * 487, "$out")
        assertTrue(out.size < 12, "sin escalones ni puntos de más: $out")
    }

    @Test fun `cruzarla no une`() {
        val wall = listOf(0.5f to 0.9f, 0.5f to 0.1f)
        assertEquals(0f, sharedLength(join(wall).stroke(finger(listOf(0.1f to 0.5f, 0.9f to 0.5f))), wall))
        assertEquals(0f, sharedLength(join(wall).stroke(finger(listOf(0.1f to 0.6f, 0.9f to 0.4f))), wall))
    }

    @Test fun `de una linea a otra que sale de ella`() {
        val main = listOf(0.5f to 0.9f, 0.5f to 0.5f, 0.2f to 0.1f)
        val branch = listOf(0.5f to 0.9f, 0.5f to 0.5f, 0.8f to 0.1f)
        assertEquals(branch, join(main, branch).stroke(finger(branch)))
        assertEquals(main, join(main, branch).stroke(finger(main)))
    }

    @Test fun `lejos de todo solo se suaviza`() {
        val out = join(zigzag).stroke(finger(listOf(0.8f to 0.9f, 0.8f to 0.3f), wobble = 1f))
        assertEquals(2, out.size)
    }

    @Test fun `tocando dos sitios de otra linea se sigue por ella`() {
        val j = join(zigzag)
        // A 10 puntos de la línea: lo que falla un dedo.
        var line = j.append(emptyList(), 0.45f + 10f / 225f to 0.15f)
        line = j.append(line, 0.34f - 10f / 225f to 0.57f)
        assertEquals(zigzag.take(4), line)
        // Y lo ya puesto no se mueve al seguir por otro lado.
        assertEquals(zigzag.take(4) + (0.8f to 0.7f), j.append(line, 0.8f to 0.7f))
    }

    @Test fun `tocar a mitad de un tramo cae donde se apunta y no en un vertice lejano`() {
        val (x, y) = join(listOf(0.1f to 0.9f, 0.1f to 0.1f)).append(emptyList(), 0.12f to 0.5f).single()
        assertTrue(abs(x - 0.1f) < 0.001f && abs(y - 0.5f) < 0.001f)
    }

    @Test fun `corregir un punto hasta otra linea lo pega a ella`() {
        val out = join(zigzag).moved(listOf(0.8f to 0.1f, 0.22f to 0.45f, 0.8f to 0.9f), 1)
        assertEquals(listOf(0.8f to 0.1f, 0.2f to 0.44f, 0.8f to 0.9f), out)
    }

    @Test fun `se marca donde deja la otra linea aunque no sea vertice suyo y no donde empiezan juntas`() {
        val wall = listOf(0.5f to 0.9f, 0.5f to 0.1f)
        assertEquals(setOf(1), jointIndices(listOf(0.5f to 0.9f, 0.5f to 0.4f, 0.52f to 0.3f), listOf(wall)))
        assertTrue(jointIndices(listOf(0.5f to 0.9f), emptyList()).isEmpty())
    }

    @Test fun `una tercera que se une a dos ya juntas se marca al entrar y al salir y no por en medio`() {
        val a = listOf(0.5f to 0.9f, 0.5f to 0.7f, 0.5f to 0.5f, 0.5f to 0.1f)
        val b = listOf(0.5f to 0.9f, 0.5f to 0.5f, 0.8f to 0.1f)
        val third = listOf(0.2f to 0.9f, 0.5f to 0.8f, 0.5f to 0.7f, 0.5f to 0.5f, 0.5f to 0.3f, 0.2f to 0.1f)
        assertEquals(setOf(1, 4), jointIndices(third, listOf(a, b)))
    }

    @Test fun `acabar a mitad de otra se marca en la punta`() {
        val wall = listOf(0.5f to 0.9f, 0.5f to 0.1f)
        assertEquals(setOf(1), jointIndices(listOf(0.2f to 0.9f, 0.5f to 0.4f), listOf(wall)))
    }
}
