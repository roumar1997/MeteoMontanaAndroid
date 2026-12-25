package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GradeSpanTest {
    private val ladder = listOf("4", "5", "5+", "6a", "6b", "6c", "7a", "7b", "8a")
    private fun taps(vararg grades: String) = grades.fold(GradeSpan()) { span, g -> span.tap(g, ladder) }

    @Test fun `tocar uno es solo ese`() = assertEquals(GradeSpan("6b", "6b"), taps("6b"))

    @Test fun `tocar otro es el tramo entre los dos en cualquier orden`() {
        assertEquals(GradeSpan("6a", "7a"), taps("6a", "7a"))
        assertEquals(GradeSpan("6a", "7a"), taps("7a", "6a"))
    }

    @Test fun `tocar otra vez lo quita`() {
        assertFalse(taps("6b", "6b").active)
        assertEquals(GradeSpan("7a", "7a"), taps("6a", "7a", "6a"))
        assertEquals(GradeSpan("6a", "6a"), taps("6a", "7a", "7a"))
    }

    @Test fun `con un tramo tocar otro grado empieza de nuevo`() {
        assertEquals(GradeSpan("6b", "6b"), taps("6a", "7a", "6b"))
        assertEquals(GradeSpan("8a", "8a"), taps("6a", "7a", "8a"))
    }

    @Test fun `lo guardado con un lado abierto llega hasta el final de la escala`() {
        assertEquals(GradeSpan("6a", "8a"), GradeSpan("6a", null).on(ladder))
        assertEquals(GradeSpan("4", "6a"), GradeSpan(null, "6a").on(ladder))
        assertEquals(GradeSpan("6a", "7a"), GradeSpan("7a", "6a").on(ladder))
        assertEquals(GradeSpan(), GradeSpan("PROY", null).on(ladder))
    }

    @Test fun `lo elegido se lee de un vistazo`() {
        assertNull(GradeSpan().label)
        assertEquals("6B", taps("6b").label)
        assertEquals("6A–7A", taps("6a", "7a").label)
        assertTrue(taps("6a", "7a").has("6c", ladder))
        assertFalse(taps("6a", "7a").has("7b", ladder))
        assertFalse(GradeSpan().has("7b", ladder))
    }

    @Test fun `una fila por numero y los faciles juntos`() = assertEquals(
        listOf(listOf("4", "5", "5+"), listOf("6a", "6b", "6c"), listOf("7a", "7b"), listOf("8a")), GradeSpan.rows(ladder)
    )
}
