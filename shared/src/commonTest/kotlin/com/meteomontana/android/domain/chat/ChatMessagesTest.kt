package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.port.ChatService
import kotlin.test.Test
import kotlin.test.assertEquals

class ChatMessagesTest {
    private fun msg(id: String, text: String, at: Long?, from: String = "me") = ChatService.ChatMessage(id, from, text, at)

    @Test fun nameOnFirstAndPhotoOnLastOfEachRun() {
        val runs = ChatMessages.runs(listOf("a", "a", "a", "b", "a"), emptySet())
        assertEquals(listOf(true, false, false, true, true), runs.map { it.first })
        assertEquals(listOf(false, false, true, true, true), runs.map { it.last })
    }

    @Test fun placeMessagesExpireAfterTwoDaysButOneStillWithoutTimeStays() {
        val now = 10 * ChatMessages.PLACE_MEMORY_MS
        val all = listOf(msg("old", "a", now - ChatMessages.PLACE_MEMORY_MS), msg("new", "b", now - ChatMessages.PLACE_MEMORY_MS + 1), msg("sending", "c", null))
        assertEquals(listOf("new", "sending"), ChatMessages.recent(all, now).map { it.id })
    }

    /** Android vaciaba la caja al enviar y, si no salía, lo escrito se perdía. */
    @Test fun whatWasNotSentGoesBackToTheBox() {
        assertEquals("hola", ChatMessages.draftAfterFailure("", "hola"))
        assertEquals("otra cosa", ChatMessages.draftAfterFailure("otra cosa", "hola"))
        val card = ChatLinks.compose("Zarzalejo", ChatLink.School("zarzalejo"), "https://api.climbingteams.com")
        assertEquals("", ChatMessages.draftAfterFailure("", card))
        assertEquals("", ChatMessages.draftAfterFailure("", ""))
    }

    @Test fun aNewDaySplitsTheRun() =
        assertEquals(listOf(ChatRunPos(true, true), ChatRunPos(true, true)), ChatMessages.runs(listOf("a", "a"), setOf(1)))

    @Test fun whatTheServerAlreadyHasIsNoLongerPending() {
        val server = listOf(msg("1", "hola", 10))
        val pending = listOf(msg("p1", "hola", 9), msg("p2", "vamos", 11))
        val waiting = ChatMessages.stillPending(server, pending)
        assertEquals(listOf("p2"), waiting.map { it.id })
        assertEquals(listOf("1", "p2"), ChatMessages.merged(server, waiting).map { it.id })
    }

    @Test fun clearedMessagesAreHiddenButOneStillWithoutTimeIsNot() =
        assertEquals(listOf("2", "3"), ChatMessages.after(listOf(msg("1", "a", 5), msg("2", "b", 15), msg("3", "c", null)), 10).map { it.id })
}
