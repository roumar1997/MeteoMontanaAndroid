package com.meteomontana.android.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MountainBulletinTest {
    private fun bulletin(storms: String?) = MountainBulletin("gua", "Guadarrama", 0, storms?.let { mapOf("tormentas" to it) }.orEmpty(), emptyList())

    @Test fun sin_tormentas_no_avisa() {
        assertNull(bulletin("No se esperan.").stormWarning)
        assertNull(bulletin("").stormWarning)
        assertNull(bulletin(null).stormWarning)
    }

    @Test fun con_tormentas_dice_lo_que_dice_aemet() = assertEquals("Probables por la tarde", bulletin("Probables por la tarde.").stormWarning)
}
