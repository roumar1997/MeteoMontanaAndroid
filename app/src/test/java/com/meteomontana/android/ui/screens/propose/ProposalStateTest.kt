package com.meteomontana.android.ui.screens.propose

import com.meteomontana.android.domain.model.Block
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProposalStateTest {
    private val state = ProposalState()
    private fun marker(id: String) = Block(
        id = id, schoolId = "s", type = "BLOCK", name = "Piedra 1", lat = 40.0, lon = -4.0, photoPath = null, description = null,
        createdByUid = "", createdAt = "", lines = emptyList()
    )

    @Test fun `sin sitio puesto no se puede seguir`() {
        state.add(PlaceKind.PARKING)
        state.confirmPlace()
        assertEquals(ProposeStep.Place(PlaceKind.PARKING), state.step)
        assertNull(state.ghost)
    }

    @Test fun `cada toque cambia el sitio y seguir abre lo que toca`() {
        state.add(PlaceKind.SECTOR)
        state.tapMap(1.0, 2.0); state.tapMap(3.0, 4.0)
        assertEquals(3.0, state.ghost?.newLat)
        state.confirmPlace()
        assertEquals(ProposeStep.PlaceDetails(PlaceKind.SECTOR, 3.0, 4.0), state.step)
        assertFalse(state.onMap)
    }

    @Test fun `cambiar el sitio no pierde lo escrito`() {
        state.add(PlaceKind.STONE)
        state.tapMap(1.0, 2.0); state.confirmPlace()
        state.stone.discipline = "ROUTE"
        state.changePlace(); state.tapMap(5.0, 6.0); state.confirmPlace()
        assertEquals(ProposeStep.Stone(5.0, 6.0), state.step)
        assertEquals("ROUTE", state.stone.discipline)
    }

    @Test fun `cancelar el cambio de sitio vuelve a la piedra a medias`() {
        state.add(PlaceKind.STONE)
        state.tapMap(1.0, 2.0); state.confirmPlace()
        state.stone.discipline = "ROUTE"
        state.changePlace(); state.tapMap(5.0, 6.0); state.cancelPlacing()
        assertEquals(ProposeStep.Stone(1.0, 2.0), state.step)
        assertEquals("ROUTE", state.stone.discipline)
        state.close(); state.add(PlaceKind.STONE); state.cancelPlacing()
        assertNull(state.step)
    }

    @Test fun `el muro se traza a toques y vuelve a la misma piedra`() {
        state.add(PlaceKind.STONE)
        state.tapMap(1.0, 2.0); state.confirmPlace(); state.traceWall()
        state.tapMap(1.0, 1.0); state.tapMap(2.0, 2.0); state.tapMap(3.0, 3.0); state.undoWallPoint()
        assertEquals(2, state.wall.size)
        state.finishWall()
        assertEquals(ProposeStep.Stone(1.0, 2.0), state.step)
        assertEquals(2, state.stone.path.size)
    }

    @Test fun `mover la escuela va sin id y mover una piedra con el suyo`() {
        state.correctPosition(); state.tapMarker(marker("SCHOOL"), "SCHOOL")
        assertNull((state.step as ProposeStep.Move).target.id)
        state.correctPosition(); state.tapMarker(marker("b1"), "SCHOOL")
        assertEquals("b1", (state.step as ProposeStep.Move).target.id)
        assertNull(state.ghost?.newLat)
    }

    @Test fun `cerrar lo deja todo limpio`() {
        state.add(PlaceKind.PARKING); state.placeName = "Área"; state.tapMap(1.0, 1.0)
        state.close()
        assertFalse(state.open)
        assertTrue(state.placeName.isEmpty())
        assertNull(state.ghost)
    }
}
