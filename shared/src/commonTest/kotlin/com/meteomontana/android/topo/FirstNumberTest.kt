package com.meteomontana.android.topo

import com.meteomontana.android.domain.model.DrawOp
import com.meteomontana.android.domain.util.TopoLineData
import com.meteomontana.android.domain.util.renderTopo
import kotlin.test.Test
import kotlin.test.assertEquals

class FirstNumberTest {
    private val lines = listOf(0.2f, 0.7f).map { x -> TopoLineData(null, "6a", null, listOf(x to 0.1f, x to 0.9f)) }

    private fun numbers(first: Int) = renderTopo(lines, 1000f, 800f, firstNumber = first)
        .filterIsInstance<DrawOp.TextLabel>().mapNotNull { it.text.toIntOrNull() }

    @Test fun the_second_photo_keeps_counting() {
        assertEquals(listOf(1, 2), numbers(1))
        assertEquals(listOf(4, 5), numbers(4))
    }
}
