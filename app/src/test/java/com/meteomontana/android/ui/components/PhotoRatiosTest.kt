package com.meteomontana.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoRatiosTest {
    private val ratios = PhotoRatios().apply { this[0] = 1f; this[1] = 0.5f }

    @Test fun restsOnTheShapeOfItsPhoto() {
        assertEquals(1f, ratios.between(0, 0f), 0.001f)
        assertEquals(0.5f, ratios.between(1, 0f), 0.001f)
    }

    @Test fun theHeightGrowsWithTheFinger() {
        // De alto 1 a alto 2: a medio camino, 1,5; y lo mismo viniendo de la otra.
        assertEquals(1 / 1.5f, ratios.between(0, 0.5f), 0.001f)
        assertEquals(1 / 1.5f, ratios.between(1, -0.5f), 0.001f)
    }
}
