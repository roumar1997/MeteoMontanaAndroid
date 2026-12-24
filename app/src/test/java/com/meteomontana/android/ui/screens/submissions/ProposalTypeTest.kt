package com.meteomontana.android.ui.screens.submissions

import com.meteomontana.android.domain.model.Contribution
import com.meteomontana.android.domain.model.Submission
import com.meteomontana.android.domain.usecase.contributions.ProposalType
import org.junit.Assert.assertEquals
import org.junit.Test

class ProposalTypeTest {
    private fun change(type: String, id: String = "c", block: String? = null, line: String? = null, at: String? = null) = Contribution(
        id = id, type = type, status = "PENDING", schoolId = "s", schoolName = "Escuela", name = null, lat = 0.0, lon = 0.0, notes = null, description = null,
        submittedByName = null, reviewReason = null, createdAt = at, reviewedAt = null, photoUrl = null, bloquesJson = null, topoLinesJson = null,
        targetBlockId = block, targetLineId = line
    )

    private fun school(id: String, at: String) = Submission(
        id = id, proposedName = "Nueva", proposedRegion = null, proposedStyle = null, proposedRockType = null, proposedLat = 0.0, proposedLon = 0.0,
        proposedLocation = null, proposedSource = null, notes = null, status = "PENDING", submittedByUid = "u", reviewedByUid = null, reviewReason = null,
        createdSchoolId = null, createdAt = at, reviewedAt = null
    )

    @Test fun una_piedra_no_se_llama_igual_que_un_cambio_en_ella() {
        assertEquals(ProposalType.Stone, ProposalType.of(change("BOULDER")))
        assertEquals(ProposalType.Lines, ProposalType.of(change("BOULDER", block = "b")))
        assertEquals(ProposalType.Line, ProposalType.of(change("BOULDER", block = "b", line = "l")))
    }

    @Test fun todo_lo_que_se_puede_proponer_tiene_su_nombre() {
        val server = listOf("PARKING", "BOULDER", "SECTOR", "POSITION_CORRECTION", "ASSIGN_SECTOR", "SCHOOL_NAME_CORRECTION", "SCHOOL_STYLE_CORRECTION", "BLOCK_NAME_CORRECTION")
        assertEquals(emptyList<String>(), server.filter { ProposalType.of(change(it)) == ProposalType.Other })
    }

    @Test fun lo_ultimo_propuesto_va_arriba_sea_lo_que_sea() {
        val state = MySubmissionsUiState.Success(
            listOf(school("s1", "2026-12-02T10:00:00Z")), listOf(change("PARKING", "c1", at = "2026-12-03T10:00:00Z"), change("SECTOR", "c2", at = "2026-12-01T10:00:00Z"))
        )
        assertEquals(listOf("2026-12-03", "2026-12-02", "2026-12-01"), state.all.map { it.createdAt!!.take(10) })
    }
}
