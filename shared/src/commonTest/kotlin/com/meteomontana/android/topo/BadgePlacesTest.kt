package com.meteomontana.android.topo

import com.meteomontana.android.domain.util.BadgeLine
import com.meteomontana.android.domain.util.placeBadges
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Los números y las salidas de líneas que se juntan tienen que leerse todos. */
class BadgePlacesTest {
    private val w = 360f
    private val h = 480f
    private fun line(vararg points: Pair<Float, Float>, on: Boolean = true) = BadgeLine(points.toList(), number = on, start = on)
    private fun place(vararg lines: BadgeLine) = placeBadges(lines.toList(), w, h, numberSpacing = 22f, startSpacing = 25f)

    private fun assertAllReadable(vararg lines: BadgeLine) {
        val all = place(*lines).flatMap { listOfNotNull(it.number?.let { p -> p to 11f }, it.start?.let { p -> p to 12.5f }) }
        for (i in all.indices) for (j in i + 1 until all.size) {
            val (a, ra) = all[i]; val (b, rb) = all[j]
            assertTrue(hypot(a.first - b.first, a.second - b.second) > (ra + rb) * 0.95f, "$i y $j se pisan: $a $b")
        }
        all.forEach { (p, r) -> assertTrue(p.first in r - 0.1f..w - r + 0.1f && p.second in r - 0.1f..h - r + 0.1f, "fuera de la foto: $p") }
    }

    @Test fun `una linea suelta los lleva en sus puntas`() {
        val p = place(line(0.5f to 0.1f, 0.5f to 0.9f)).single()
        assertEquals(180f to 48f, p.number)
        assertEquals(180f to 432f, p.start)
    }

    @Test fun `las que salen del mismo punto se ponen en fila centradas`() {
        val foot = 0.5f to 0.9f
        val places = place(line(0.2f to 0.1f, foot), line(0.5f to 0.1f, foot), line(0.8f to 0.1f, foot))
        assertEquals(listOf(155f, 180f, 205f), places.map { it.start!!.first })
        assertEquals(1, places.map { it.start!!.second }.distinct().size)
    }

    @Test fun `las que salen casi del mismo punto tampoco se tapan`() =
        assertAllReadable(line(0.3f to 0.1f, 0.50f to 0.9f), line(0.5f to 0.1f, 0.52f to 0.9f), line(0.7f to 0.1f, 0.51f to 0.88f))

    @Test fun `el numero de una linea no tapa la salida de otra`() =
        assertAllReadable(line(0.5f to 0.2f, 0.5f to 0.5f), line(0.5f to 0.5f, 0.5f to 0.8f), line(0.5f to 0.51f, 0.9f to 0.8f))

    @Test fun `en una esquina se reparten hacia dentro`() =
        assertAllReadable(line(0.3f to 0.1f, 0f to 1f), line(0.5f to 0.1f, 0f to 1f), line(0.7f to 0.1f, 0f to 1f), line(0.9f to 0.1f, 0.01f to 0.99f))

    @Test fun `trece lineas con la misma salida se leen todas`() =
        assertAllReadable(*Array(13) { line((it + 1) / 14f to 0.1f, 0.5f to 0.9f) })

    @Test fun `las apagadas no ocupan sitio y con un solo punto no hay salida`() {
        val foot = 0.5f to 0.9f
        val (on, off) = place(line(0.2f to 0.1f, foot), line(0.8f to 0.1f, foot, on = false))
        assertEquals(180f, on.start!!.first)
        assertNull(off.number)
        assertNull(place(line(foot)).single().start)
    }
}
