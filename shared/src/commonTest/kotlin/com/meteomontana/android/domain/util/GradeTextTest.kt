package com.meteomontana.android.domain.util

import com.meteomontana.android.data.api.dto.BlockLineDto
import com.meteomontana.android.data.api.dto.toDomain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GradeTextTest {
    @Test fun elMismoGradoSeEscribeIgualVengaComoVenga() {
        assertEquals("6B+", gradeText(" 6b+ "))
        assertEquals("6B+", gradeText("6B+"))
        assertNull(gradeText(""))
        assertNull(gradeText(null))
    }

    @Test fun lasViasDelServidorEntranConElGradoUnificado() =
        assertEquals("7A", BlockLineDto(id = "l", name = "Vía", grade = "7a", sortOrder = 0).toDomain().grade)
}
