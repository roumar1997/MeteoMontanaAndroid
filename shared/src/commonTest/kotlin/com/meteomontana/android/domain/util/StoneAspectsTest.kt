package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.OrientationSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StoneAspectsTest {
    private fun votes(photo: Int?, aspect: String?) = OrientationSummary(photo, if (aspect == null) emptyMap() else mapOf(aspect to 1), aspect, null)

    @Test fun thePhotoOnScreenGoesFirst() =
        assertEquals("S", StoneAspects.shown(listOf(votes(null, "N"), votes(0, null), votes(1, "S")), 1)?.consensus)

    @Test fun withoutVotesForThePhotoTheWholeStoneAnswers() {
        assertEquals("N", StoneAspects.shown(listOf(votes(null, "N"), votes(0, null)), 0)?.consensus)
        assertEquals("N", StoneAspects.shown(listOf(votes(1, "S"), votes(null, "N")), null)?.consensus)
        assertNull(StoneAspects.shown(emptyList(), 0))
    }
}
