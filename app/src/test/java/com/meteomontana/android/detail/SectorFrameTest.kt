package com.meteomontana.android.detail

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.ui.screens.detail.guide.SectorFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SectorFrameTest {
    private fun stone(id: String, lat: Double, lon: Double) = Block(
        id = id, schoolId = "s", type = "BLOCK", name = id, lat = lat, lon = lon, photoPath = null, description = null,
        createdByUid = "u", createdAt = "2026-01-01", lines = emptyList()
    )

    private val stones = listOf(stone("a", 40.550, -4.180), stone("b", 40.554, -4.176))

    @Test fun `tocar la ficha de una piedra la encuentra`() {
        val frame = SectorFrame.of(stones)!!
        stones.forEach { s ->
            val (x, y) = frame.pixel(s.lat, s.lon)
            assertEquals(s.id, SectorFrame.stoneAt(stones, x / frame.width, y / frame.height)?.id)
        }
    }

    @Test fun `tocar el campo no abre nada`() = assertNull(SectorFrame.stoneAt(stones, 0.02f, 0.02f))

    @Test fun `sin coordenadas no hay foto`() = assertNull(SectorFrame.of(SectorFrame.spots(listOf(stone("z", 0.0, 0.0)))))
}
