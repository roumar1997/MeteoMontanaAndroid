package com.meteomontana.android.gyms

import androidx.lifecycle.SavedStateHandle
import com.meteomontana.android.EsTextSource
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.usecase.gym.GetCachedGymsUseCase
import com.meteomontana.android.domain.usecase.gym.GetGymFavoritesUseCase
import com.meteomontana.android.domain.usecase.gym.GetGymUseCase
import com.meteomontana.android.domain.usecase.gym.RecordGymSessionUseCase
import com.meteomontana.android.domain.usecase.gym.SetGymFavoriteUseCase
import com.meteomontana.android.ui.screens.gyms.GymDetailViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** La ficha de un rocódromo: los fallos se cuentan y se pueden reintentar. */
@OptIn(ExperimentalCoroutinesApi::class)
class GymDetailViewModelTest {
    init { EsTextSource.install() }

    private val cached = mockk<GetCachedGymsUseCase>()
    private val remote = mockk<GetGymUseCase>()
    private val favorites = mockk<GetGymFavoritesUseCase>()
    private val setFavorite = mockk<SetGymFavoriteUseCase>(relaxed = true)
    private val record = mockk<RecordGymSessionUseCase>(relaxed = true)
    private val gym = mockk<Gym>(relaxed = true)

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        every { cached.invoke() } returns emptyList()
        coEvery { remote.execute(7) } returns gym
        coEvery { favorites.execute() } returns emptySet()
        every { record.hasSessionToday(7) } returns false
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = GymDetailViewModel(SavedStateHandle(mapOf("gymId" to "7")), cached, remote, favorites, setFavorite, record)

    @Test fun `sin red y sin copia lo dice y reintentar lo carga`() = runTest {
        coEvery { remote.execute(7) } throws IOException()
        val vm = vm(); advanceUntilIdle()
        assertTrue(vm.state.value.loadFailed)
        coEvery { remote.execute(7) } returns gym
        vm.load(); advanceUntilIdle()
        assertFalse(vm.state.value.loadFailed)
        assertEquals(gym, vm.state.value.gym)
    }

    @Test fun `si el favorito no se guarda vuelve a como estaba y lo cuenta`() = runTest {
        coEvery { setFavorite.execute(7, true) } throws IOException()
        val vm = vm(); advanceUntilIdle()
        vm.toggleFavorite(); advanceUntilIdle()
        assertFalse(vm.state.value.favorite)
        assertNotNull(vm.state.value.failure)
    }

    @Test fun `los favoritos que llegan tarde no deshacen lo que se acaba de tocar`() = runTest {
        val late = CompletableDeferred<Set<Long>>()
        coEvery { favorites.execute() } coAnswers { late.await() }
        val vm = vm(); advanceUntilIdle()
        vm.toggleFavorite(); late.complete(emptySet()); advanceUntilIdle()
        assertTrue(vm.state.value.favorite)
    }

    @Test fun `si no se puede quitar el entreno sigue puesto`() = runTest {
        every { record.hasSessionToday(7) } returns true
        coEvery { record.undo(7) } throws IOException()
        val vm = vm(); advanceUntilIdle()
        vm.removeTodaysSession(); advanceUntilIdle()
        assertTrue(vm.state.value.trainedToday)
        assertNotNull(vm.state.value.failure)
    }
}
