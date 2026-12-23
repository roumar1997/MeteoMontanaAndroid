package com.meteomontana.android.chat

import com.meteomontana.android.ui.screens.chat.ChatFilter
import com.meteomontana.android.ui.screens.chat.ChatRow
import com.meteomontana.android.ui.screens.chat.ChatRowKind
import com.meteomontana.android.ui.screens.chat.ChatTarget
import com.meteomontana.android.ui.screens.chat.visibleChats
import org.junit.Assert.assertEquals
import org.junit.Test

/** Qué chats salen con cada filtro y con la búsqueda. */
class ChatRowsTest {
    private fun row(key: String, kind: ChatRowKind, at: Long, unread: Long = 0, muted: Boolean = false, last: String = "") =
        ChatRow(key, kind, title = key, last = last, atMillis = at, unread = unread, muted = muted, target = ChatTarget.Group(key))

    private val rows = listOf(
        row("Lucía", ChatRowKind.PERSON, 1, unread = 2),
        row("Finde", ChatRowKind.MEETUP, 3, last = "Llevo el crash"),
        row("Panda", ChatRowKind.GROUP, 2, unread = 4, muted = true),
        row("Zarzalejo", ChatRowKind.SCHOOL, 4)
    )

    private fun shown(filter: ChatFilter, query: String = "") = visibleChats(rows, filter, query).map { it.key }

    @Test fun `todos, lo mas reciente primero`() = assertEquals(listOf("Zarzalejo", "Finde", "Panda", "Lucía"), shown(ChatFilter.ALL))

    @Test fun `sin leer no cuenta los silenciados`() = assertEquals(listOf("Lucía"), shown(ChatFilter.UNREAD))

    @Test fun `quedadas y grupos van juntos`() = assertEquals(listOf("Finde", "Panda"), shown(ChatFilter.GROUPS))

    @Test fun `sitios`() = assertEquals(listOf("Zarzalejo"), shown(ChatFilter.PLACES))

    @Test fun `busca sin tildes en el nombre y en lo ultimo que se dijo`() {
        assertEquals(listOf("Lucía"), shown(ChatFilter.ALL, "lucia"))
        assertEquals(listOf("Finde"), shown(ChatFilter.ALL, " CRASH "))
    }
}
