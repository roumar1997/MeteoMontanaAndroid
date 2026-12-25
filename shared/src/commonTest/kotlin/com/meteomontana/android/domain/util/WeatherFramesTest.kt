package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertTrue

class WeatherFramesTest {
    @Test fun alrededorDeUnoMismoSeVenDosOTresKilometros() {
        for (lat in listOf(28.1, 40.5, 43.3)) {
            val f = WeatherFrames.aroundMe(lat, -4.1)
            assertTrue(Geo.haversineKm(lat, f.west, lat, f.east) in 2.0..3.0)
            assertTrue(Geo.haversineKm(f.south, -4.1, f.north, -4.1) in 1.0..2.0)
        }
    }
}
