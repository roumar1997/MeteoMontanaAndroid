package com.meteomontana.android.profile

import com.meteomontana.android.EsTextSource
import com.meteomontana.android.data.auth.AuthManager
import com.meteomontana.android.data.local.ProfileCache
import com.meteomontana.android.domain.model.FollowStatus
import com.meteomontana.android.domain.model.JournalStats
import com.meteomontana.android.domain.model.PrivateProfile
import com.meteomontana.android.ui.screens.profile.ProfileUiState
import com.meteomontana.android.ui.screens.profile.ProfileViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * ProfileViewModel: reglas que protege:
 *  - carga en paralelo perfil+stats → Success
 *  - sin red cae a la caché local (offline=true); si no hay caché, arma un perfil
 *    mínimo desde Firebase Auth en vez de dar error (la pantalla nunca queda rota)
 *  - lo que no se sabe es null, nunca cero
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    init { EsTextSource.install() }


    private val d = StandardTestDispatcher()

    private lateinit var getMyProfile: com.meteomontana.android.domain.usecase.profile.GetMyProfileUseCase
    private lateinit var getStats: com.meteomontana.android.domain.usecase.journal.GetMyJournalStatsUseCase
    private lateinit var getFollowStatus: com.meteomontana.android.domain.usecase.social.GetFollowStatusUseCase
    private lateinit var cache: ProfileCache
    private lateinit var auth: AuthManager

    private fun profile(admin: Boolean = false, top: String? = "6b") = PrivateProfile(
        uid = "me", email = "me@x.com", username = "yo", displayName = "Yo", photoUrl = "p",
        bio = null, topGrade = top, isPublic = true, isAdmin = admin, isPremium = false)

    private val stats = JournalStats(
        blockCount = 5, schoolCount = 2, maxGrade = "6b", bySchool = emptyList(), projectCount = 3)

    @Before fun setUp() {
        Dispatchers.setMain(d)
        getMyProfile = mockk(); getStats = mockk()
        getFollowStatus = mockk()
        cache = mockk(relaxed = true)
        auth = mockk(relaxed = true) {
            every { currentPhotoUrl() } returns null
            every { currentUid() } returns "me"
        }
        coEvery { getFollowStatus(any()) } returns FollowStatus(10, 5, false, false)
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = ProfileViewModel(
        getMyProfile, getStats, getFollowStatus, cache, auth)

    @Test fun `carga produce Success con seguidores y estadisticas`() = runTest {
        coEvery { getMyProfile() } returns profile()
        coEvery { getStats() } returns stats
        val vm = vm(); advanceUntilIdle()
        val s = vm.uiState.value as ProfileUiState.Success
        assertEquals(10L, s.followers)
        assertEquals(5L, s.following)
        assertEquals(3, s.stats?.projectCount)
    }

    @Test fun `sin red cae a la cache local con offline true`() = runTest {
        coEvery { getMyProfile() } throws java.net.UnknownHostException()
        every { cache.load() } returns ProfileCache.Cached(profile(), stats, 8, 4)
        val vm = vm(); advanceUntilIdle()
        val s = vm.uiState.value as ProfileUiState.Success
        assertTrue(s.offline)
        assertEquals(8L, s.followers)
    }

    @Test fun `sin red y sin cache arma perfil minimo desde Auth`() = runTest {
        coEvery { getMyProfile() } throws java.net.UnknownHostException()
        every { cache.load() } returns null
        every { auth.currentUid() } returns "me"
        every { auth.currentEmail() } returns "me@x.com"
        every { auth.currentDisplayName() } returns "Yo"
        val vm = vm(); advanceUntilIdle()
        val s = vm.uiState.value as ProfileUiState.Success
        assertTrue(s.offline)
        assertEquals("me", s.profile.uid)  // nunca queda en Error
    }

    @Test fun `la cache se ve antes de que conteste el servidor`() = runTest {
        coEvery { getMyProfile() } coAnswers { awaitCancellation() }
        every { cache.load() } returns ProfileCache.Cached(profile(), stats, 8, 4)
        val vm = vm()
        assertEquals(8L, (vm.uiState.value as ProfileUiState.Success).followers)
    }

    @Test fun `la cache de otra cuenta no se ensena`() = runTest {
        coEvery { getMyProfile() } coAnswers { awaitCancellation() }
        every { cache.load() } returns ProfileCache.Cached(profile().copy(uid = "otra"), stats, 8, 4)
        assertTrue(vm().uiState.value is ProfileUiState.Loading)
    }

    @Test fun `sin saber los seguidores no se inventa un cero`() = runTest {
        coEvery { getMyProfile() } returns profile()
        coEvery { getStats() } returns stats
        coEvery { getFollowStatus(any()) } throws java.io.IOException()
        every { cache.load() } returns null
        val vm = vm(); advanceUntilIdle()
        assertNull((vm.uiState.value as ProfileUiState.Success).followers)
    }
}
