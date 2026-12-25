package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals

/** Al proponer un parking el pin enseñaba una piedra (2026-12-25): cada cosa lleva el suyo. */
class PlacePinTest {
    @Test fun cadaCosaLlevaSuPin() {
        assertEquals(PlacePin.PARKING, PlacePins.of("PARKING"))
        assertEquals(PlacePin.SECTOR, PlacePins.of("ZONE"))
        assertEquals(PlacePin.SECTOR, PlacePins.of("SECTOR"))
        assertEquals(PlacePin.STONE, PlacePins.of("BLOCK"))
        assertEquals(PlacePin.STONE, PlacePins.of("boulder"))
    }

    @Test fun sinElementoSeMueveLaEscuela() {
        assertEquals(PlacePin.SCHOOL, PlacePins.of(null))
        assertEquals(PlacePin.SCHOOL, PlacePins.of("SCHOOL"))
    }
}
