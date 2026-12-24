package com.meteomontana.android.domain.usecase.contributions

import com.meteomontana.android.domain.model.Contribution

/** Qué cambia una propuesta. El servidor usa «BOULDER» para tres cosas distintas, según a qué apunte. */
enum class ProposalType(val isCorrection: Boolean = false) {
    Stone, Lines, Line(true), Parking, Sector, Position(true), Name(true), PlaceName(true), Style(true), InSector(true), Other;

    companion object {
        fun of(c: Contribution): ProposalType = when (c.type) {
            "BOULDER" -> if (!c.targetLineId.isNullOrBlank()) Line else if (!c.targetBlockId.isNullOrBlank()) Lines else Stone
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
