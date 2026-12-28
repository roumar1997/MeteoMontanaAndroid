package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals

class NextHourTest {
    @Test fun `espera a que empiece la hora siguiente y un poco mas`() {
        assertEquals(3_605_000L, NextHour.waitMillis(7_200_000L))
        assertEquals(6_000L, NextHour.waitMillis(10_799_000L))
    }
}
