package com.meteomontana.android.domain.usecase.contributions

import kotlin.test.Test
import kotlin.test.assertEquals

/** Los topes del servidor: pasarse era un rechazo sin explicación. */
class ProposalTextLimitsTest {
    @Test fun eachTextStopsWhereTheServerDoes() {
        val long = "a".repeat(2000)
        assertEquals(listOf(120, 1000, 500), listOf(ProposalTextLimits.name(long), ProposalTextLimits.notes(long), ProposalTextLimits.lineDescription(long)).map { it.length })
        assertEquals("Techo", ProposalTextLimits.name("Techo"))
    }

    @Test fun anEmojiIsNotCutInHalf() = assertEquals(119, ProposalTextLimits.name("a".repeat(119) + "🧗").length)
}
