package com.meteomontana.android.chat

import com.meteomontana.android.domain.chat.ChatLink
import com.meteomontana.android.domain.chat.ChatLinks
import com.meteomontana.android.domain.chat.ChatMutes
import com.meteomontana.android.domain.chat.PlaceChatLog
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.domain.port.AuthService
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.port.SchoolChatService
import com.meteomontana.android.domain.repository.ChatMuteRepository
import com.meteomontana.android.domain.usecase.meetups.GetMeetupsUseCase
import com.meteomontana.android.domain.usecase.presence.GetPlacesWithPeopleUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowersUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowingUseCase
import com.meteomontana.android.domain.usecase.social.GetPublicProfileUseCase
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.ui.screens.chat.ChatListViewModel
import com.meteomontana.android.domain.chat.ChatDirectory
import com.meteomontana.android.domain.chat.ChatRowKind
import com.meteomontana.android.domain.chat.BlockedPeople
import com.meteomontana.android.domain.chat.ChatInbox
import com.meteomontana.android.domain.chat.ChatRows
import com.meteomontana.android.domain.repository.BlockedPeopleRepository
import com.meteomontana.android.util.AppText
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * ChatList: ChatRows.isHidden (borrada para mí sin mensajes posteriores) + carga de
 * contactos (seguidores ∪ seguidos, sin repetir, ordenados) + borrado optimista + filas de cada tipo.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatListViewModelTest {

    private val d = StandardTestDispatcher()

    private fun conv(id: String, cleared: Long?, lastAt: Long?) = ChatService.Conversation(
        id = id, participants = listOf("me", "otro"), lastMessage = "hola", lastFromUid = "otro",
        lastAtMillis = lastAt, unreadCount = 0, clearedAtMillis = cleared)

    // ── ChatRows.isHidden: función pura compartida con el badge de no-leídos ──

    @Test fun `no borrada nunca se oculta`() {
        assertFalse(ChatRows.isHidden(conv("c", cleared = null, lastAt = 100)))
    }

    @Test fun `borrada sin mensajes posteriores se oculta`() {
        assertTrue(ChatRows.isHidden(conv("c", cleared = 200, lastAt = 150)))
    }

    @Test fun `borrada pero con mensaje POSTERIOR reaparece`() {
        assertFalse(ChatRows.isHidden(conv("c", cleared = 200, lastAt = 300)))
    }

    @Test fun `borrada y sin ultimo mensaje se oculta`() {
        assertTrue(ChatRows.isHidden(conv("c", cleared = 200, lastAt = null)))
    }

    // ── loadContacts y borrado optimista ──

    @Before fun setUp() {
        Dispatchers.setMain(d)
        AppText.overrideSource = object : AppText.Source {
            override fun string(id: Int, args: List<Any?>): String = args.joinToString()
            override fun array(id: Int): List<String> = emptyList()
        }
    }

    @After fun tearDown() {
        AppText.overrideSource = null
        Dispatchers.resetMain()
    }

    private fun profile(uid: String, name: String) =
        PublicProfile(uid = uid, username = name, displayName = name, photoUrl = null,
            bio = null, topGrade = null)

    private val memory = object : KeyValueStore {
        private val m = mutableMapOf<String, String>()
        override fun getString(key: String): String? = m[key]
        override fun putString(key: String, value: String) { m[key] = value }
    }
    private val log = PlaceChatLog(memory)
    private val muteServer = mockk<ChatMuteRepository> { coEvery { mine() } returns emptySet() }
    private val mutes = ChatMutes(memory, muteServer, CoroutineScope(d)) { "me" }
    private val blockServer = mockk<BlockedPeopleRepository>(relaxed = true) { coEvery { mine() } returns emptySet() }
    private val blocked = BlockedPeople(memory, blockServer, { 200 }) { "me" }
    private val chat = mockk<ChatService>(relaxed = true)
    private val placeChats = mockk<SchoolChatService>(relaxed = true)
    private val getMeetups = mockk<GetMeetupsUseCase>()
    private val getPlaces = mockk<GetPlacesWithPeopleUseCase>()
    private val getFollowers = mockk<GetFollowersUseCase>()
    private val getFollowing = mockk<GetFollowingUseCase>()
    private val getPublic = mockk<GetPublicProfileUseCase>()

    private fun vm(conversations: List<ChatService.Conversation> = emptyList()): ChatListViewModel {
        every { chat.observeMyConversations() } returns flowOf(conversations)
        coEvery { getMeetups.execute(any(), any(), any()) } returns emptyList()
        coEvery { getPlaces.execute(any(), any()) } returns emptyList()
        coEvery { getPublic(any()) } answers { profile(firstArg(), firstArg()) }
        val auth = mockk<AuthService> { every { currentUid() } returns "me" }
        val location = mockk<LocationProvider> { coEvery { current() } returns null }
        return ChatListViewModel(
            mutes, chat, ChatInbox(chat, blocked), blocked, placeChats, log, ChatDirectory { getPublic(it) }, getMeetups, mockk(relaxed = true), getPlaces, location,
            getFollowers, getFollowing, auth
        )
    }

    @Test fun `loadContacts une seguidores y seguidos sin duplicar y ordenados`() = runTest {
        coEvery { getFollowers("me") } returns listOf(profile("u1", "Carlos"), profile("u2", "Ana"))
        coEvery { getFollowing("me") } returns listOf(profile("u2", "Ana"), profile("u3", "Zoe"))
        val vm = vm()
        vm.loadContacts(); advanceUntilIdle()
        assertEquals(listOf("Ana", "Carlos", "Zoe"), vm.contacts.value.map { it.displayName })
    }

    @Test fun `borrar una conversacion la quita al momento`() = runTest {
        val vm = vm(listOf(conv("c1", null, 100), conv("c2", null, 100)))
        advanceUntilIdle()
        assertEquals(2, vm.ui.value.rows.size)
        vm.delete(vm.ui.value.rows.first { it.key == "c1" }) {}; advanceUntilIdle()
        assertEquals(listOf("c2"), vm.ui.value.rows.map { it.key })
        coVerify { chat.deleteConversation("c1") }
    }

    @Test fun `si no se puede borrar, la conversacion vuelve y se avisa`() = runTest {
        coEvery { chat.deleteConversation("c1") } throws java.io.IOException()
        val vm = vm(listOf(conv("c1", null, 100)))
        advanceUntilIdle()
        var failed = false
        vm.delete(vm.ui.value.rows.single()) { failed = true }
        assertTrue(vm.ui.value.rows.isEmpty())
        advanceUntilIdle()
        assertTrue(failed)
        assertEquals(listOf("c1"), vm.ui.value.rows.map { it.key })
    }

    @Test fun `una conversacion ensena el nombre y el texto sin el enlace`() = runTest {
        val link = ChatLinks.compose("First time · 7A+", ChatLink.School("zarzalejo"), "https://api.climbingteams.com")
        val vm = vm(listOf(conv("c1", null, 100).copy(lastMessage = link)))
        advanceUntilIdle()
        val row = vm.ui.value.rows.single()
        assertEquals("@otro", row.title)
        assertFalse(row.last.contains("http"))
    }

    @Test fun `una quedada se distingue de un grupo por su conversacion`() = runTest {
        val group = conv("g1", null, 100).copy(isGroup = true, name = "Finde")
        val vm = vm(listOf(group, group.copy(id = "g2")))
        coEvery { getMeetups.execute(any(), any(), any()) } returns listOf(
            mockk<Meetup>(relaxed = true) { every { conversationId } returns "g2"; every { isGymMeetup } returns false }
        )
        advanceUntilIdle()
        assertEquals(mapOf("g1" to ChatRowKind.GROUP, "g2" to ChatRowKind.MEETUP), vm.ui.value.rows.associate { it.key to it.kind })
    }

    @Test fun `el chat de un sitio cuenta lo ajeno llegado despues de leerlo, y borrarlo lo olvida`() = runTest {
        val gym = PresencePlace.Gym(7)
        log.join(gym, "Roco", now = 100)
        fun msg(id: String, from: String, at: Long) = ChatService.ChatMessage(id = id, fromUid = from, text = id, createdAtMillis = at)
        every { placeChats.observeMessages("gym-7", any()) } returns flowOf(listOf(msg("viejo", "otro", 50), msg("nuevo", "otro", 150), msg("mio", "me", 160)))
        val vm = vm()
        vm.refresh(); advanceUntilIdle()
        val row = vm.ui.value.rows.single()
        assertEquals(1L, row.unread)
        assertEquals("mio", row.last)
        vm.delete(row) {}; advanceUntilIdle()
        assertTrue(vm.ui.value.rows.isEmpty())
        assertTrue(log.all().isEmpty())
    }

    @Test fun `abrir la lista trae lo silenciado en otro movil y lo pinta sin esperar otro mensaje`() = runTest {
        coEvery { muteServer.mine() } returns setOf("c1")
        val vm = vm(listOf(conv("c1", null, 100), conv("c2", null, 100)))
        advanceUntilIdle()
        assertEquals(listOf(false, false), vm.ui.value.rows.map { it.muted })
        vm.refresh(); advanceUntilIdle()
        assertEquals(listOf(true, false), vm.ui.value.rows.map { it.muted })
    }

    @Test fun `lo que escribe alguien bloqueado no sube el chat ni cuenta`() = runTest {
        coEvery { blockServer.mine() } returns setOf("otro")
        val c = conv("c1", null, 300).copy(participants = listOf("me", "otro"), lastFromUid = "otro", unreadCount = 2)
        val vm = vm(listOf(c)); advanceUntilIdle()
        val row = vm.ui.value.rows.single()
        assertEquals(0L, row.unread)
        assertEquals(200L, row.atMillis)
    }

    @Test fun `sin conexion la lista se abre igual y conserva lo silenciado`() = runTest {
        coEvery { muteServer.change(any(), any()) } throws java.io.IOException()
        mutes.set("c1", true)
        val vm = vm(listOf(conv("c1", null, 100)))
        vm.refresh(); advanceUntilIdle()
        assertTrue(vm.ui.value.rows.single().muted)
    }
}
