package com.meteomontana.android.profile

import com.meteomontana.android.domain.model.gym.HomeGym
import com.meteomontana.android.domain.usecase.gym.HomeGymUseCase
import com.meteomontana.android.domain.usecase.gym.MyGymPreferences
import com.meteomontana.android.ui.screens.profile.HomeGymViewModel
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** Si mi rocódromo no llega al servidor se avisa, y al conseguirlo el aviso se va. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeGymViewModelTest {
    private val server = mockk<HomeGymUseCase>()

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        coEvery { server.mine() } returns null
    }

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `un fallo al guardar se ve y se quita al lograrlo`() = runTest {
        coEvery { server.set(any()) } throws IOException()
        val prefs = MyGymPreferences(io.mockk.mockk(relaxed = true), server, mockk(), mockk())
        val vm = HomeGymViewModel(prefs, mockk { io.mockk.every { this@mockk.invoke() } returns emptyList() }, mockk(relaxed = true), mockk(relaxed = true))
        advanceUntilIdle()
        vm.set(1); advanceUntilIdle()
        assertTrue(vm.state.value.failed)
        coEvery { server.set(any()) } returns HomeGym(1, "Sala")
        vm.set(1); advanceUntilIdle()
        assertFalse(vm.state.value.failed)
    }
}
