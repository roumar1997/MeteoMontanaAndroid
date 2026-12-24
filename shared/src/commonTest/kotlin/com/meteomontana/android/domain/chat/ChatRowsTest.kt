package com.meteomontana.android.domain.chat

import kotlin.test.assertEquals
import kotlin.test.Test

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

    private fun shown(filter: ChatFilter, query: String = "") = ChatRows.visible(rows, filter, query).map { it.key }

    @Test fun todosLoMasRecientePrimero() = assertEquals(listOf("Zarzalejo", "Finde", "Panda", "Lucía"), shown(ChatFilter.ALL))

    @Test fun sinLeerNoCuentaLosSilenciados() = assertEquals(listOf("Lucía"), shown(ChatFilter.UNREAD))

    @Test fun quedadasYGruposVanJuntos() = assertEquals(listOf("Finde", "Panda"), shown(ChatFilter.GROUPS))

    @Test fun sitios() = assertEquals(listOf("Zarzalejo"), shown(ChatFilter.PLACES))

    @Test fun buscaSinTildesEnElNombreYEnLoUltimoQueSeDijo() {
        assertEquals(listOf("Lucía"), shown(ChatFilter.ALL, "lucia"))
        assertEquals(listOf("Finde"), shown(ChatFilter.ALL, " CRASH "))
    }
}
