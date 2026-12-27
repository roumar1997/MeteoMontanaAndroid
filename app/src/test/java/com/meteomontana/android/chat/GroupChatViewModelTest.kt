package com.meteomontana.android.chat

import androidx.lifecycle.SavedStateHandle
import com.meteomontana.android.EsTextSource
import com.meteomontana.android.domain.chat.BlockedPeople
import com.meteomontana.android.domain.chat.ChatSender
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.port.AuthService
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.port.SchoolChatService
import com.meteomontana.android.domain.repository.BlockedPeopleRepository
import com.meteomontana.android.domain.usecase.social.GetPublicProfileUseCase
import com.meteomontana.android.domain.chat.ChatDirectory
import com.meteomontana.android.ui.screens.chat.GroupChatViewModel
import com.meteomontana.android.ui.screens.chat.PlaceChatViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Los chats con más gente: lo que se escribe sale siempre, y no sale lo borrado ni lo de quien está bloqueado. */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupChatViewModelTest {
    private val d = StandardTestDispatcher()
    private val messages = MutableStateFlow(listOf(msg("viejo", "ana", 100), msg("nuevo", "ana", 300)))
    private val conversations = MutableStateFlow(listOf(conv(null)))
    private val chat = mockk<ChatService>(relaxed = true)
    private val auth = mockk<AuthService> { every { currentUid() } returns "me" }
    private val getProfile = mockk<GetPublicProfileUseCase>()
    private val blocked = BlockedPeople(
        object : KeyValueStore {
            override fun getString(key: String): String? = null
            override fun putString(key: String, value: String) = Unit
        },
        mockk<BlockedPeopleRepository>(relaxed = true), { 0 }
    ) { "me" }

    private fun msg(id: String, from: String, at: Long) = ChatService.ChatMessage(id, from, id, at)
    private fun conv(cleared: Long?) = ChatService.Conversation("g", listOf("me", "ana"), "x", "ana", 300, 0, cleared, isGroup = true, name = "Finde")

    @Before fun setUp() {
        EsTextSource.install()
        Dispatchers.setMain(d)
        every { chat.observeMessages(any(), any()) } returns messages
        every { chat.observeMyConversations() } returns conversations
        coEvery { getProfile(any()) } answers { PublicProfile(firstArg(), firstArg(), null, null, null, null) }
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = GroupChatViewModel(
        SavedStateHandle(mapOf("convId" to "g")), mockk(relaxed = true), chat, auth, ChatDirectory { getProfile(it) }, mockk(relaxed = true),
        mockk { coEvery { execute(any()) } returns null }, ChatSender(chat, mockk(relaxed = true), CoroutineScope(d)), blocked,
        mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true)
    )

    private val GroupChatViewModel.shown get() = state.value.messages.map { it.text }

    @Test fun `borrado para mi no vuelve con el historial`() = runTest {
        conversations.value = listOf(conv(cleared = 200))
        val vm = vm(); advanceUntilIdle()
        assertEquals(listOf("nuevo"), vm.shown)
    }

    @Test fun `sin red, lo que llega y lo que se escribe se sigue viendo`() = runTest {
        coEvery { chat.markRead(any()) } coAnswers { awaitCancellation() }
        coEvery { getProfile(any()) } coAnswers { awaitCancellation() }
        coEvery { chat.sendGroupMessage(any(), any(), any(), any(), any()) } coAnswers { awaitCancellation() }
        val vm = vm(); advanceUntilIdle()
        messages.value += msg("otro", "ana", 400); advanceUntilIdle()
        assertEquals(listOf("viejo", "nuevo", "otro"), vm.shown)
        vm.send("hola")
        assertEquals("hola", vm.shown.last())
    }

    @Test fun `lo que no sale se retira y vuelve a la caja`() = runTest {
        coEvery { chat.sendGroupMessage(any(), any(), any(), any(), any()) } throws IllegalStateException("denegado")
        val vm = vm(); advanceUntilIdle()
        vm.send("hola"); advanceUntilIdle()
        assertEquals(listOf("viejo", "nuevo"), vm.shown)
        assertEquals("hola", vm.state.value.failedText)
    }

    @Test fun `lo de alguien bloqueado no se ve, ni en un grupo ni en un sitio`() = runTest {
        messages.value += msg("molesto", "beto", 350)
        val places = mockk<SchoolChatService> { every { observeMessages(any(), any()) } returns messages }
        val group = vm()
        val place = PlaceChatViewModel(
            SavedStateHandle(mapOf("gymId" to "7", "name" to "Roco")), mockk(relaxed = true), places, ChatDirectory { getProfile(it) }, mockk(relaxed = true), blocked,
            mockk(relaxed = true), mockk(relaxed = true), auth
        )
        advanceUntilIdle()
        assertTrue("molesto" in group.shown)
        blocked.block("beto"); advanceUntilIdle()
        assertEquals(listOf("viejo", "nuevo"), group.shown)
        assertEquals(listOf("viejo", "nuevo"), place.state.value.chat.messages.map { it.text })
    }

    @Test fun `si la lista de conversaciones se cierra, los mensajes salen igual`() = runTest {
        every { chat.observeMyConversations() } returns emptyFlow()
        val vm = vm(); advanceUntilIdle()
        assertEquals(2, vm.shown.size)
    }
}
