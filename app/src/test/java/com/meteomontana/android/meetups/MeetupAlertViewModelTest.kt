package com.meteomontana.android.meetups

import com.meteomontana.android.EsTextSource
import com.meteomontana.android.domain.model.MeetupAlertState
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.usecase.meetups.GetMeetupAlertUseCase
import com.meteomontana.android.domain.usecase.meetups.SetMeetupAlertUseCase
import com.meteomontana.android.domain.usecase.profile.GetMyProfileUseCase
import com.meteomontana.android.ui.screens.meetups.MeetupAlertViewModel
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** Avisos de quedadas: la pantalla solo se cierra si se han guardado, y nunca se guarda algo que no avisaría como se pide. */
@OptIn(ExperimentalCoroutinesApi::class)
class MeetupAlertViewModelTest {
    init { EsTextSource.install() }

    private val get: GetMeetupAlertUseCase = mockk()
    private val set: SetMeetupAlertUseCase = mockk()
    private val profile: GetMyProfileUseCase = mockk()
    private val location: LocationProvider = mockk()

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        coEvery { get.execute() } returns MeetupAlertState(enabled = true)
        coEvery { profile() } throws RuntimeException("sin red")
        coEvery { location.current() } returns null
        coEvery { set.execute(any(), any(), any(), any(), any(), any(), any(), any()) } returns MeetupAlertState(enabled = true)
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = MeetupAlertViewModel(get, set, profile, location)

    @Test fun `si guardar falla no se cierra y lo elegido sigue ahi`() = runTest {
        coEvery { set.execute(any(), any(), any(), any(), any(), any(), any(), any()) } throws RuntimeException("500")
        val vm = vm(); advanceUntilIdle()
        vm.edit { copy(discipline = "BOULDER") }
        vm.save(); advanceUntilIdle()

        assertFalse(vm.state.value.saved)
        assertNotNull(vm.state.value.failure)
        assertEquals("BOULDER", vm.state.value.form?.discipline)
    }

    @Test fun `por distancia sin saber donde estoy no se guarda`() = runTest {
        val vm = vm(); advanceUntilIdle()
        vm.edit { copy(maxDistanceKm = 50) }
        vm.save(); advanceUntilIdle()

        assertNotNull(vm.state.value.failure)
        coVerify(exactly = 0) { set.execute(any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test fun `si no se sabe lo guardado no se ofrece nada`() = runTest {
        coEvery { get.execute() } throws RuntimeException("500")
        val vm = vm(); advanceUntilIdle()

        assertNull(vm.state.value.form)
        assertNotNull(vm.state.value.error)
    }

    @Test fun `los dias que ya han pasado se dicen`() = runTest {
        coEvery { get.execute() } returns MeetupAlertState(enabled = true, daysCsv = "2020-01-04")
        val vm = vm(); advanceUntilIdle()
        assertTrue(vm.state.value.daysExpired)

        val tomorrow = LocalDate.now().plusDays(1).toString()
        coEvery { get.execute() } returns MeetupAlertState(enabled = true, daysCsv = "2020-01-04,$tomorrow")
        vm.load(); advanceUntilIdle()
        assertFalse(vm.state.value.daysExpired)
        assertEquals(setOf(tomorrow), vm.state.value.form?.days)
    }

    @Test fun `si apagarlos falla el interruptor vuelve a encendido`() = runTest {
        coEvery { set.execute(any(), any(), any(), any(), any(), any(), any(), any()) } throws RuntimeException("500")
        val vm = vm(); advanceUntilIdle()
        vm.setEnabled(false); advanceUntilIdle()

        assertEquals(true, vm.state.value.form?.enabled)
        assertNotNull(vm.state.value.failure)
    }
}
