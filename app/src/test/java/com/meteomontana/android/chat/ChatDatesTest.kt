package com.meteomontana.android.chat

import com.meteomontana.android.EsTextSource
import com.meteomontana.android.ui.meetups.MeetupDay
import com.meteomontana.android.ui.meetups.formatWeekday
import com.meteomontana.android.ui.meetups.meetupDay
import com.meteomontana.android.ui.screens.chat.chatListDate
import com.meteomontana.android.util.AppText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

class ChatDatesTest {
    private val before = Locale.getDefault()

    @Before fun setUp() { Locale.setDefault(Locale("es")); EsTextSource.install() }
    @After fun tearDown() { Locale.setDefault(before); AppText.overrideSource = null }

    private fun at(text: String) = LocalDateTime.parse(text).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun `la lista dice la hora, ayer, el dia o la fecha segun lo lejos que quede`() {
        val now = at("2026-12-23T20:00")
        fun date(text: String) = chatListDate(at(text), now, "ayer")
        assertEquals("11:42", date("2026-12-23T11:42"))
        assertEquals("ayer", date("2026-12-22T23:59"))
        assertEquals("lun", date("2026-12-21T10:00"))
        assertEquals("12 dic", date("2026-12-12T10:00"))
        assertEquals("", chatListDate(null, now, "ayer"))
    }

    @Test fun `el dia de una quedada lleva el mes solo si cae lejos`() {
        val today = LocalDate.parse("2026-12-23")
        assertEquals("Jue 24", formatWeekday("2026-12-24", today))
        assertEquals("Mié 24 feb", formatWeekday("2027-02-24", today))
        assertEquals("raro", formatWeekday("raro", today))
    }

    @Test fun `el dia de una quedada se escribe entero en cada idioma y cuenta lo que falta`() {
        val today = LocalDate.parse("2026-12-27")
        assertEquals(MeetupDay("5", "ENE", "Martes 5 de enero", 9), meetupDay("2027-01-05", today, "es"))
        assertEquals("Tuesday, 5 January", meetupDay("2027-01-05", today, "en")?.full)
        assertEquals(-1, meetupDay("2026-12-26", today, "es")?.daysLeft)
        assertEquals(null, meetupDay("roto", today, "es"))
    }
}
