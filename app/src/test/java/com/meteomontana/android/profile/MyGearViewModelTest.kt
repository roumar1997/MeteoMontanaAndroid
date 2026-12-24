package com.meteomontana.android.profile

import com.meteomontana.android.domain.model.HeightGroup
import com.meteomontana.android.domain.model.PrivateProfile
import com.meteomontana.android.domain.usecase.profile.GetMyHeightUseCase
import com.meteomontana.android.domain.usecase.profile.GetMyProfileUseCase
import com.meteomontana.android.domain.usecase.profile.SetMyHeightUseCase
import com.meteomontana.android.domain.usecase.profile.UpdateMyProfileUseCase
import com.meteomontana.android.ui.meetups.buildGearJson
import com.meteomontana.android.ui.meetups.gearItemsForDiscipline
import com.meteomontana.android.ui.screens.profile.MyGearViewModel
import io.mockk.coEvery
import io.mockk.coVerify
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Mi material: se guarda una vez al dejar de tocar, y lo que no se guarda vuelve a lo de antes. */
@OptIn(ExperimentalCoroutinesApi::class)
class MyGearViewModelTest {
    private val profile = mockk<GetMyProfileUseCase>()
    private val update = mockk<UpdateMyProfileUseCase>()
    private val height = mockk<GetMyHeightUseCase>()
    private val setHeight = mockk<SetMyHeightUseCase>()
    private val key = gearItemsForDiscipline(null).first().first

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        coEvery { height() } returns HeightGroup.TALL
        coEvery { profile() } returns PrivateProfile(
            uid = "me", email = null, username = "yo", displayName = "Yo", photoUrl = null, bio = null, topGrade = null, isPublic = true, isAdmin = false,
            isPremium = false, gearJson = buildGearJson(mapOf(key to 2))
        )
    }
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = MyGearViewModel(profile, update, height, setHeight)

    @Test fun `varios toques seguidos se guardan una vez`() = runTest {
        coEvery { update(any()) } returns mockk()
        val vm = vm(); advanceUntilIdle()
        vm.change(key, 3); vm.change(key, 4)
        advanceUntilIdle()
        assertEquals(4, vm.state.value.gear?.get(key))
        coVerify(exactly = 1) { update(any()) }
    }

    @Test fun `si no se guarda vuelve a lo de antes y avisa`() = runTest {
        coEvery { update(any()) } throws java.io.IOException()
        val vm = vm(); advanceUntilIdle()
        vm.change(key, 9); advanceUntilIdle()
        assertEquals(2, vm.state.value.gear?.get(key))
        assertTrue(vm.state.value.failed)
    }

    @Test fun `sin saber lo que hay no se puede cambiar nada`() = runTest {
        coEvery { profile() } throws java.io.IOException()
        val vm = vm(); advanceUntilIdle()
        vm.change(key, 1); advanceUntilIdle()
        assertNull(vm.state.value.gear)
        coVerify(exactly = 0) { update(any()) }
    }
}
