package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BetaQueryTest {
    @Test fun `el video no depende de la altura`() {
        assertNull(BetaQuery.code(null, withVideo = false, sendsOnly = true))
        assertEquals("ANY", BetaQuery.code(null, withVideo = true, sendsOnly = false))
    }

    @Test fun `la altura no obliga a tener video`() {
        assertEquals("TALL", BetaQuery.code("TALL", withVideo = false, sendsOnly = false))
        assertEquals("SHORT_SENDS", BetaQuery.code("SHORT", withVideo = false, sendsOnly = true))
        assertEquals("SHORT_VIDEO", BetaQuery.code("SHORT", withVideo = true, sendsOnly = true))
    }
}
