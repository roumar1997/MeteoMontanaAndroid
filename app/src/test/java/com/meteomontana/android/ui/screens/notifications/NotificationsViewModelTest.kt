package com.meteomontana.android.ui.screens.notifications

import com.meteomontana.android.domain.model.Inbox
import com.meteomontana.android.domain.model.Notification
import com.meteomontana.android.domain.repository.NotificationsRepository
import com.meteomontana.android.domain.usecase.notifications.GetMyNotificationsUseCase
import com.meteomontana.android.domain.usecase.notifications.InboxActions
import com.meteomontana.android.ui.screens.users.FollowActions
import com.meteomontana.android.EsTextSource
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** La bandeja: los fallos se cuentan y lo que no se borra vuelve. */
@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModelTest {
    init { EsTextSource.install() }

    private val inbox = mockk<GetMyNotificationsUseCase>()
    private val server = mockk<NotificationsRepository>(relaxed = true)
    private val follow = mockk<FollowActions>(relaxed = true)

    private fun notice(id: String, hour: Int, readAt: String? = null) =
        Notification(id, "FEED_COMMENT", "t", null, "feed_post", id, readAt, "2026-12-24T1$hour:00:00", actorUid = "u$id")

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        coEvery { inbox.invoke(any()) } returns Inbox(2, listOf(notice("b", 2), notice("a", 1), notice("c", 0, "2026-12-24T11:00:00")))
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = NotificationsViewModel(inbox, InboxActions(server, CoroutineScope(SupervisorJob() + Dispatchers.Main)), follow)

    @Test fun `sin red lo dice y reintentar carga`() = runTest {
        coEvery { inbox.invoke(any()) } throws IOException()
        val vm = vm(); advanceUntilIdle()
        assertNotNull(vm.state.value.error)
        coEvery { inbox.invoke(any()) } returns Inbox(0, listOf(notice("a", 1)))
        vm.load(); advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertEquals(1, vm.state.value.items.size)
    }

    @Test fun `abrir uno sin leer lo marca y uno leido no pregunta al servidor`() = runTest {
        val vm = vm(); advanceUntilIdle()
        vm.state.value.groups.forEach { vm.open(it) }; advanceUntilIdle()
        assertFalse(vm.state.value.anyUnread)
        coVerify(exactly = 1) { server.markNotificationRead("a") }
        coVerify(exactly = 0) { server.markNotificationRead("c") }
    }

    @Test fun `lo que el servidor no borra vuelve a su sitio y se cuenta`() = runTest {
        coEvery { server.deleteNotification("a") } throws IOException()
        val vm = vm(); advanceUntilIdle()
        vm.delete(vm.state.value.groups.first { "a" in it.memberIds })
        assertFalse(vm.state.value.items.any { it.id == "a" })
        advanceUntilIdle()
        assertEquals(listOf("b", "a", "c"), vm.state.value.items.map { it.id })
        assertNotNull(vm.state.value.failure)
    }

    @Test fun `borrar todo vacia la bandeja`() = runTest {
        val vm = vm(); advanceUntilIdle()
        vm.deleteAll(); advanceUntilIdle()
        assertTrue(vm.state.value.items.isEmpty())
        coVerify { server.deleteAllNotifications() }
    }

    @Test fun `al salir quedan leidos aunque la pantalla ya no exista`() = runTest {
        val vm = vm(); advanceUntilIdle()
        vm.viewModelScope.cancel()
        vm.readAll(); advanceUntilIdle()
        coVerify(exactly = 1) { server.markAllNotificationsRead() }
    }
}
