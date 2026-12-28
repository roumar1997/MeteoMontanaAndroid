package com.meteomontana.android.domain.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChatLinksTest {
    private val base = "https://api.climbingteams.com"

    @Test fun whatTheAppSendsComesBackAsACardWithoutItsCaption() {
        val links = listOf(
            ChatLink.Line("zarzalejo", "0113-ab"), ChatLink.School("la-pedriza"), ChatLink.Meetup("q1"),
            ChatLink.Board("kilter", "Año & medio / 50%", "7b+", 40), ChatLink.Board("moonboard", "Far From", null)
        )
        links.forEach { assertEquals(ChatContent("", it), ChatLinks.parse(ChatLinks.compose("Pie", it, base))) }
    }

    @Test fun whatAPersonWritesNextToALinkIsKept() {
        val content = ChatLinks.parse("Mirad esta: $base/s/v/zarzalejo/l1, qué dura")
        assertEquals(ChatLink.Line("zarzalejo", "l1"), content.link)
        assertEquals("Mirad esta: , qué dura", content.text)
    }

    @Test fun stagingLinksWorkAndOtherSitesDoNot() {
        assertEquals(ChatLink.School("x"), ChatLinks.parse("https://meteomontanaapi-staging.up.railway.app/s/e/x").link)
        assertNull(ChatLinks.parse("https://evil.com/s/e/x").link)
        assertNull(ChatLinks.parse("https://climbingteams.com.evil.com/s/e/x").link)
    }

    @Test fun plainTextAndHalfLinksStayAsText() {
        assertEquals(ChatContent("Hola", null), ChatLinks.parse(" Hola "))
        assertNull(ChatLinks.parse("$base/s/v/zarzalejo").link)
        assertNull(ChatLinks.parse("$base/s/b?board=kilter").link)
    }

    @Test fun aCardThatCannotLoadIsStillNamed() {
        assertEquals("La Pedriza", ChatLinks.caption(ChatLinks.compose("La Pedriza", ChatLink.School("x"), base)))
        assertNull(ChatLinks.caption("Mirad: $base/s/e/x"))
    }

    @Test fun thePreviewIsTheCaptionAlone() {
        assertEquals("First time · 7A+", ChatLinks.preview(ChatLinks.compose("First time · 7A+", ChatLink.Line("z", "l"), base)))
        assertEquals("Hola", ChatLinks.preview("Hola"))
    }
}
