package com.meteomontana.android.domain.usecase.contributions

import com.meteomontana.android.domain.model.Contribution

/** Qué cambia una propuesta. El servidor usa «BOULDER» para tres cosas distintas, según a qué apunte. */
enum class ProposalType(val isCorrection: Boolean = false) {
    Stone, Lines, Line(true), Parking, Sector, Position(true), Name(true), PlaceName(true), Style(true), InSector(true), Other;

    companion object {
        fun of(c: Contribution): ProposalType = of(c.type, c.targetBlockId, c.targetLineId)

        fun of(type: String, targetBlockId: String?, targetLineId: String?): ProposalType = when (type) {
            "BOULDER" -> if (!targetLineId.isNullOrBlank()) Line else if (!targetBlockId.isNullOrBlank()) Lines else Stone
            "PARKING" -> Parking
            "SECTOR" -> Sector
            "POSITION_CORRECTION" -> Position
            "SCHOOL_NAME_CORRECTION" -> Name
            "BLOCK_NAME_CORRECTION" -> PlaceName
            "SCHOOL_STYLE_CORRECTION" -> Style
            "ASSIGN_SECTOR" -> InSector
            else -> Other
        }
    }
}
