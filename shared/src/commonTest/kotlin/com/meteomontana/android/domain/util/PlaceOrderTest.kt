package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Block
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaceOrderTest {
    private fun sector(name: String, lat: Double) = Block(
        id = name, schoolId = "e", type = "ZONE", name = name, lat = lat, lon = -4.0,
        photoPath = null, description = null, createdByUid = "u", createdAt = "", lines = emptyList()
    )

    private val sectors = listOf(sector("B", 40.00), sector("A", 40.05), sector("C", 40.02))
    private fun names(lat: Double?, lon: Double?) = PlaceOrder.byProximity(sectors, lat, lon).map { it.name }

    @Test fun `en la escuela van por cercania`() = assertEquals(listOf("B", "C", "A"), names(40.0, -4.0))

    @Test fun `lejos de la escuela van por nombre`() = assertEquals(listOf("A", "B", "C"), names(42.0, -4.0))

    @Test fun `sin ubicacion van por nombre`() = assertEquals(listOf("A", "B", "C"), names(null, null))

    @Test fun `la distancia lleva la coma o el punto del idioma`() {
        assertEquals("350 m", shortDistance(0.35, "es"))
        assertEquals("1,2 km", shortDistance(1.234, "es"))
        assertEquals("1.2 km", shortDistance(1.234, "en"))
    }
}
