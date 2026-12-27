package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MeetupTitleTest {
    @Test fun `el nombre automatico no se repite, en ningun idioma`() {
        assertNull(MeetupTitle.own("Quedada en Zarzalejo", "Zarzalejo"))
        assertNull(MeetupTitle.own("Meetup at Zarzalejo", "Zarzalejo"))
        assertNull(MeetupTitle.own(" zarzalejo ", "Zarzalejo"))
        assertNull(MeetupTitle.own("", null))
    }

    @Test fun `el que puso quien organiza se respeta`() {
        assertEquals("Finde de bloque", MeetupTitle.own("Finde de bloque", "Zarzalejo"))
        assertEquals("Quedada en Zarzalejo norte", MeetupTitle.own("Quedada en Zarzalejo norte", "Zarzalejo"))
        assertEquals("Finde de bloque", MeetupTitle.own("Finde de bloque", null))
    }
}
