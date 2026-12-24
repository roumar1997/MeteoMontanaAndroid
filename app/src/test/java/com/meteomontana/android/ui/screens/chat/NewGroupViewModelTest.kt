package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.data.api.KtorChatPushApi
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.port.AuthService
import com.meteomontana.android.domain.usecase.social.GetFollowersUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowingUseCase
import com.meteomontana.android.EsTextSource
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** Crear un grupo: ni la carga ni la creación fallan en silencio. */
@OptIn(ExperimentalCoroutinesApi::class)
class NewGroupViewModelTest {
    init { EsTextSource.install() }

    private val auth = mockk<AuthService>()
    private val followers = mockk<GetFollowersUseCase>()
    private val following = mockk<GetFollowingUseCase>()
    private val api = mockk<KtorChatPushApi>()

    private fun person(id: String): PublicProfile = mockk(relaxed = true) { every { uid } returns id; every { username } returns id }

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        every { auth.currentUid() } returns "me"
        coEvery { followers.invoke("me") } returns listOf(person("zoe"), person("ana"))
        coEvery { following.invoke("me") } returns listOf(person("ana"), person("leo"))
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = NewGroupViewModel(auth, followers, following, api)

    @Test fun `junta seguidores y seguidos sin repetir y en orden`() = runTest {
        val vm = vm(); advanceUntilIdle()
        assertEquals(listOf("ana", "leo", "zoe"), vm.state.value.contacts.map { it.uid })
    }

    @Test fun `si no carga la gente lo dice y se puede reintentar`() = runTest {
        coEvery { followers.invoke("me") } throws IOException()
        val vm = vm(); advanceUntilIdle()
        assertNotNull(vm.state.value.error)
        coEvery { followers.invoke("me") } returns emptyList()
        vm.load(); advanceUntilIdle()
        assertNull(vm.state.value.error)
    }

    @Test fun `si no se crea lo dice, no abre nada y deja volver a probar`() = runTest {
        coEvery { api.createGroup(any(), any()) } throws IOException()
        val vm = vm(); advanceUntilIdle()
        var opened: String? = null
        vm.create(" Los lunes ", setOf("ana")) { opened = it }; advanceUntilIdle()
        assertNotNull(vm.state.value.failure)
        assertNull(opened)
        coEvery { api.createGroup("Los lunes", listOf("ana")) } returns "g1"
        vm.create(" Los lunes ", setOf("ana")) { opened = it }; advanceUntilIdle()
        assertEquals("g1", opened)
        assertFalse(vm.state.value.creating)
    }

    @Test fun `sin nombre o sin gente no se manda nada`() = runTest {
        val vm = vm(); advanceUntilIdle()
        vm.create(" ", setOf("ana")) {}; vm.create("x", emptySet()) {}; advanceUntilIdle()
        coVerify(exactly = 0) { api.createGroup(any(), any()) }
    }
}
