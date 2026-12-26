package com.meteomontana.android.data.repository

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BatchesTest {
    private val ids = (1..211).map { "s$it" }

    @Test
    fun everySchoolIsAskedForAndNoBatchGoesOverTheLimit() = runTest {
        val sizes = mutableListOf<Int>()
        assertEquals(ids, inBatches(ids, 50) { sizes += it.size; it })
        assertEquals(listOf(50, 50, 50, 50, 11), sizes)
    }

    @Test
    fun oneFailedBatchKeepsTheRest() = runTest {
        val got = inBatches(ids, 50) { if ("s60" in it) error("sin red") else it }
        assertEquals(161, got.size)
    }

    @Test
    fun ifEverythingFailsTheErrorGoesUp() = runTest {
        assertFailsWith<IllegalStateException> { inBatches<String>(ids, 50) { error("sin red") } }
    }

    @Test
    fun nothingToAskForIsNotAnError() = runTest {
        assertEquals(emptyList(), inBatches(emptyList(), 50) { it })
    }
}
