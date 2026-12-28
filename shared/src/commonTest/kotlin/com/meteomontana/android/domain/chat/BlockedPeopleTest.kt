package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.repository.BlockedPeopleRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Alguien bloqueado seguía encendiendo el globo, subiendo el chat y saliendo en los chats de sitios y grupos (2026-12-26). */
class BlockedPeopleTest {
    private val store = object : KeyValueStore {
        val map = HashMap<String, String>()
        override fun getString(key: String) = map[key]
        override fun putString(key: String, value: String) { map[key] = value }
    }
    private val server = object : BlockedPeopleRepository {
        var online = true
        var uids = emptySet<String>()
        override suspend fun mine() = answer { uids }
        override suspend fun block(uid: String) = answer { uids = uids + uid }
        override suspend fun unblock(uid: String) = answer { uids = uids - uid }
        private fun <T> answer(work: () -> T): T = if (online) work() else error("sin red")
    }
    private var me: String? = "ana"
    private var clock = 1_000L
    private fun people() = BlockedPeople(store, server, { clock }) { me }

    @Test fun withoutNetworkWhatIsKnownStays() = runTest {
        people().block("beto")
        server.online = false
        val reopened = people()
        reopened.refresh()
        assertEquals(setOf("beto"), reopened.current.uids)
    }

    @Test fun aBlockThatDoesNotArriveIsNotABlock() = runTest {
        server.online = false
        val people = people()
        assertFails { people.block("beto") }
        assertFalse(people.current.has("beto"))
    }

    @Test fun theServerRulesAndKeepsTheOriginalDate() = runTest {
        val people = people()
        people.block("beto")
        clock = 5_000
        server.uids = setOf("beto", "carla")
        people.refresh()
        assertEquals(mapOf("beto" to 1_000L, "carla" to 5_000L), people.current.since)
        people.unblock("beto")
        assertEquals(setOf("carla"), people().current.uids)
    }

    @Test fun anotherAccountDoesNotInherit() = runTest {
        val people = people()
        people.block("beto")
        me = "zoe"
        assertTrue(people.current.uids.isEmpty())
    }

    private val list = BlockList(mapOf("beto" to 100L))
    private fun conv(from: String, at: Long, cleared: Long? = null, group: Boolean = false) =
        ChatService.Conversation("c", listOf("ana", "beto"), "hola", from, at, 3, cleared, isGroup = group)

    @Test fun whatABlockedPersonWritesNeitherCountsNorRaisesTheChat() {
        val quiet = list.quiet(conv("beto", 500))
        assertEquals(0, quiet.unreadCount)
        assertEquals(100L, quiet.lastAtMillis)
        assertNull(quiet.lastMessage)
        // Lo de antes de bloquear y lo que escribo yo siguen saliendo.
        assertEquals("hola", list.quiet(conv("beto", 50)).lastMessage)
        assertEquals(500L, list.quiet(conv("ana", 500)).lastAtMillis)
    }

    @Test fun aDeletedChatDoesNotComeBackBecauseOfABlockedPerson() {
        assertTrue(ChatRows.isHidden(list.quiet(conv("beto", 500, cleared = 80))))
        assertTrue(ChatRows.isHidden(list.quiet(conv("beto", 500, cleared = 300))))
    }

    @Test fun betweenTwoOnlyWhatTheyWroteBeforeBeingBlockedIsShown() {
        val chat = listOf(
            ChatService.ChatMessage("1", "beto", "antes", 50),
            ChatService.ChatMessage("2", "ana", "mio", 150),
            ChatService.ChatMessage("3", "beto", "despues", 200),
            ChatService.ChatMessage("4", "beto", "sin hora", null)
        )
        assertEquals(listOf("1", "2"), list.visibleWith("beto", chat).map { it.id })
        assertEquals(chat, BlockList().visibleWith("beto", chat))
    }

    @Test fun inAGroupTheirMessagesAreNotShownNorQuoted() {
        val group = list.quiet(conv("beto", 500, group = true))
        assertNull(group.lastMessage)
        assertEquals(3, group.unreadCount)
        val shown = list.visible(
            listOf(
                ChatService.ChatMessage("1", "beto", "x", 1),
                ChatService.ChatMessage("2", "carla", "y", 2, replyToId = "1", replyText = "x", replyFromUid = "beto")
            )
        )
        assertEquals(listOf("2"), shown.map { it.id })
        assertNull(shown.single().replyText)
    }
}
