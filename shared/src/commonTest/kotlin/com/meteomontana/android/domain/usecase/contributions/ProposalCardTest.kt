package com.meteomontana.android.domain.usecase.contributions

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.Contribution
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProposalCardTest {

    private fun proposal(type: String, name: String? = null, target: String? = null, lines: String? = null) = Contribution(
        id = "c", type = type, status = "PENDING", schoolId = "s", schoolName = "Albarracín", name = name, lat = 40.0, lon = -1.0, notes = null, description = null,
        submittedByName = null, reviewReason = null, createdAt = null, reviewedAt = null, photoUrl = null, bloquesJson = lines, topoLinesJson = null, targetBlockId = target
    )

    private val stone = Block(
        id = "b1", schoolId = "s", type = "BLOCK", name = "12", lat = 40.0, lon = -1.0, photoPath = "https://p/hoy.jpg", description = null, createdByUid = "u",
        createdAt = "", lines = emptyList()
    )

    @Test fun aNewStoneIsKnownByItsLinesAndPhoto() {
        val card = ProposalCard.of(proposal("BOULDER", lines = """[{"name":"Techo","photoUrl":null},{"name":"","photoUrl":"https://p/1.jpg"}]"""), null)
        assertEquals(ProposalType.Stone, card.type)
        assertEquals(2, card.lines)
        assertEquals(listOf("Techo"), card.lineNames)
        assertEquals("https://p/1.jpg", card.photo)
        assertNull(card.blockId)
    }

    @Test fun changesAreNamedAfterTheStoneAndOpenIt() {
        val card = ProposalCard.of(proposal("BOULDER", target = "b1"), stone)
        assertEquals("12", card.target)
        assertEquals("https://p/hoy.jpg", card.photo)
        assertEquals("b1", card.blockId)
    }

    @Test fun aRenameShowsBothNames() {
        val card = ProposalCard.of(proposal("BLOCK_NAME_CORRECTION", name = "Arrastradero", target = "b1"), stone.copy(type = "ZONE", name = "Arastradero"))
        assertEquals("Arastradero", card.target)
        assertEquals("Arrastradero", card.newName)
    }

    @Test fun aMoveSaysHowFar() {
        val card = ProposalCard.of(proposal("POSITION_CORRECTION", name = "12", target = "b1").copy(proposedLat = 40.0001, proposedLon = -1.0), null)
        assertEquals("12", card.target)
        assertTrue(card.movedMeters!! in 10..12)
    }

    @Test fun whatWasApprovedOpensWhatItCreated() {
        assertEquals("z9", ProposalCard.of(proposal("SECTOR", name = "Norte").copy(createdBlockId = "z9"), null).blockId)
    }

    @Test fun brokenLinesDoNotBreakTheList() = assertEquals(0, ProposalCard.of(proposal("BOULDER", lines = "{nada"), null).lines)
}
