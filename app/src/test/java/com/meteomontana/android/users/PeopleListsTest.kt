package com.meteomontana.android.users

import androidx.lifecycle.SavedStateHandle
import com.meteomontana.android.EsTextSource
import com.meteomontana.android.data.auth.AuthManager
import com.meteomontana.android.domain.model.FollowStatus
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.usecase.social.AcceptFollowRequestUseCase
import com.meteomontana.android.domain.usecase.social.FollowUserUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowStatusUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowersUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowingUseCase
import com.meteomontana.android.domain.usecase.social.GetMyFollowRequestsUseCase
import com.meteomontana.android.domain.usecase.social.RejectFollowRequestUseCase
import com.meteomontana.android.domain.usecase.social.RemoveFollowerUseCase
import com.meteomontana.android.domain.usecase.social.SearchUsersUseCase
import com.meteomontana.android.domain.usecase.social.UnfollowUserUseCase
import com.meteomontana.android.ui.screens.users.FollowActions
import com.meteomontana.android.ui.screens.users.FollowListViewModel
import com.meteomontana.android.ui.screens.users.FollowMark
import com.meteomontana.android.ui.screens.users.FollowRequestsViewModel
import com.meteomontana.android.ui.screens.users.RecentUsersStore
import com.meteomontana.android.ui.screens.users.RequestAnswer
import com.meteomontana.android.ui.screens.users.SearchUsersViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Listas de gente: una fila solo cambia o desaparece si el servidor lo ha hecho de verdad. */
@OptIn(ExperimentalCoroutinesApi::class)
class PeopleListsTest {
    init { EsTextSource.install() }

    private val getFollowing: GetFollowingUseCase = mockk()
    private val getFollowers: GetFollowersUseCase = mockk()
    private val follow: FollowUserUseCase = mockk(relaxed = true)
    private val unfollow: UnfollowUserUseCase = mockk(relaxed = true)
    private val getStatus: GetFollowStatusUseCase = mockk()
    private val auth: AuthManager = mockk { every { currentUid() } returns "me" }

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        coEvery { getFollowing("me") } returns listOf(person("ana"))
        coEvery { getFollowers("me") } returns listOf(person("ana"), person("leo"))
        coEvery { getStatus(any()) } returns status()
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun person(uid: String) = PublicProfile(uid, uid, uid, null, null, null)
    private fun status(follows: Boolean = false, pending: Boolean = false) = FollowStatus(iFollowThem = follows, theyFollowMe = false, requestPending = pending, followers = 0, following = 0)
    private fun actions() = FollowActions(getFollowing, follow, unfollow, getStatus, auth)

    @Test fun `si no se sabe a quien sigo no sale ningun boton`() = runTest {
        coEvery { getFollowing("me") } throws RuntimeException("sin red")
        val a = actions()
        assertNull(a.load())
        assertTrue(a.state.value.marks.isEmpty())
    }

    @Test fun `seguir a alguien privado se queda en solicitado y se puede retirar`() = runTest {
        val a = actions(); a.load(); a.check("leo")
        assertEquals(FollowMark.None, a.state.value.marks["leo"])
        coEvery { getStatus("leo") } returns status(pending = true)
        a.toggle("leo")
        assertEquals(FollowMark.Requested, a.state.value.marks["leo"])
        a.toggle("leo")
        assertEquals(FollowMark.None, a.state.value.marks["leo"])
        coVerify(exactly = 1) { unfollow("leo") }
    }

    @Test fun `si seguir falla el boton no cambia y se dice`() = runTest {
        coEvery { unfollow("ana") } throws RuntimeException("500")
        val a = actions(); a.load()
        a.toggle("ana")
        assertEquals(FollowMark.Following, a.state.value.marks["ana"])
        assertNotNull(a.state.value.failure)
        assertTrue(a.state.value.busy.isEmpty())
    }

    @Test fun `quitar un seguidor solo borra la fila si se ha quitado`() = runTest {
        val remove: RemoveFollowerUseCase = mockk()
        coEvery { remove("leo") } throws RuntimeException("500")
        val vm = FollowListViewModel(SavedStateHandle(mapOf("uid" to "me", "mode" to "followers")), getFollowers, getFollowing, remove, actions())
        advanceUntilIdle()
        assertTrue(vm.canRemove)
        vm.remove("leo"); advanceUntilIdle()
        assertEquals(listOf("ana", "leo"), vm.state.value.people.map { it.uid })
        assertNotNull(vm.state.value.failure)
        coEvery { remove("leo") } returns Unit
        vm.remove("leo"); advanceUntilIdle()
        assertEquals(listOf("ana"), vm.state.value.people.map { it.uid })
    }

    @Test fun `una solicitud que no se ha podido aceptar sigue en la lista`() = runTest {
        val requests: GetMyFollowRequestsUseCase = mockk { coEvery { this@mockk() } returns listOf(person("leo")) }
        val accept: AcceptFollowRequestUseCase = mockk()
        val reject: RejectFollowRequestUseCase = mockk(relaxed = true)
        coEvery { accept("leo") } throws RuntimeException("500")
        val vm = FollowRequestsViewModel(requests, accept, reject, follow); advanceUntilIdle()
        vm.answer("leo", RequestAnswer.Accept); advanceUntilIdle()
        assertEquals(1, vm.state.value.people.size)
        assertNotNull(vm.state.value.failure)
        // Aceptada pero sin poder seguirle: la solicitud sí desaparece y se explica.
        coEvery { accept("leo") } returns Unit
        coEvery { follow("leo") } throws RuntimeException("500")
        vm.answer("leo", RequestAnswer.AcceptAndFollow); advanceUntilIdle()
        assertTrue(vm.state.value.people.isEmpty())
        assertNotNull(vm.state.value.failure)
    }

    @Test fun `buscar - una respuesta lenta no pisa a la nueva y un fallo no es sin resultados`() = runTest {
        val search: SearchUsersUseCase = mockk()
        coEvery { search("an") } coAnswers { delay(5_000); listOf(person("vieja")) }
        coEvery { search("ana") } returns listOf(person("ana"))
        val store: RecentUsersStore = mockk { every { load() } returns emptyList() }
        val vm = SearchUsersViewModel(search, getFollowers, store, actions())
        vm.setQuery("an"); advanceTimeBy(1_000)
        vm.setQuery("ana"); advanceUntilIdle()
        assertEquals(listOf("ana"), vm.state.value.results?.map { it.uid })
        assertEquals(listOf("leo"), vm.state.value.suggested.map { it.uid })
        coEvery { search("ana") } throws RuntimeException("sin red")
        vm.retry(); advanceUntilIdle()
        assertNull(vm.state.value.results)
        assertNotNull(vm.state.value.error)
    }
}
