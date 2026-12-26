package com.meteomontana.android.domain.usecase.notifications

import com.meteomontana.android.domain.model.Inbox
import com.meteomontana.android.domain.repository.NotificationsRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** El número de la campana no bajaba: se volvía a pedir antes de que el servidor supiera que ya se habían leído. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class InboxActionsTest {
    private val log = mutableListOf<String>()
    private var online = true
    private val repo = object : NotificationsRepository {
        override suspend fun getMyNotifications(limit: Int) = Inbox(0, emptyList())
        override suspend fun markNotificationRead(id: String) = answer("read $id")
        override suspend fun markAllNotificationsRead() = answer("all")
        override suspend fun deleteNotification(id: String) = answer("delete $id")
        override suspend fun deleteAllNotifications() = answer("delete all")
        private fun answer(what: String) { if (!online) error("sin red"); log += what }
    }

    @Test fun itTellsWhenTheServerAlreadyKnows() = runTest {
        val actions = InboxActions(repo, backgroundScope)
        backgroundScope.launch { actions.changes().collect { log += "changed" } }
        runCurrent()
        actions.readAll(); runCurrent()
        actions.read(listOf("a", "b")); runCurrent()
        actions.delete(listOf("a")); runCurrent()
        assertEquals(listOf("all", "changed", "read a", "read b", "changed", "delete a", "changed"), log)
        log.clear(); online = false
        actions.readAll(); runCurrent()
        assertEquals(emptyList(), log)
    }
}
