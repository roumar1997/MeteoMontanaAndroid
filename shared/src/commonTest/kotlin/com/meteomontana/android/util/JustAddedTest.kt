package com.meteomontana.android.util

import com.meteomontana.android.domain.util.JustAdded
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JustAddedTest {
    @Test fun `el nuevo este donde este en la lista`() {
        assertEquals("c", JustAdded.of(listOf("a", "b"), listOf("a", "c", "b")))
    }

    @Test fun `ni al llegar la lista ni al borrar ni con varios de golpe`() {
        assertNull(JustAdded.of(emptyList(), listOf("a")))
        assertNull(JustAdded.of(listOf("a", "b"), listOf("a")))
        assertNull(JustAdded.of(listOf("a"), listOf("a", "b", "c")))
    }
}
