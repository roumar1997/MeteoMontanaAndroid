package com.meteomontana.android.gyms

import com.meteomontana.android.domain.model.gym.BoardKind
import com.meteomontana.android.domain.model.gym.GymAscent
import com.meteomontana.android.domain.model.gym.GymSession
import com.meteomontana.android.domain.usecase.gym.GymTrainingUseCase
import com.meteomontana.android.domain.usecase.gym.RecordGymSessionUseCase
import com.meteomontana.android.ui.screens.gyms.BoardInput
import com.meteomontana.android.ui.screens.gyms.DayLoad
import com.meteomontana.android.ui.screens.gyms.WorkoutViewModel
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
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** Apuntar un entreno: nada se pierde al cambiar de día ni al fallar, y lo que se estaba poniendo también se guarda. */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutViewModelTest {
    init { EsTextSource.install() }

    private val today = LocalDate(2026, 12, 24)
    private val yesterday = LocalDate(2026, 12, 23)
    private val training = mockk<GymTrainingUseCase>(relaxed = true)
    private val record = mockk<RecordGymSessionUseCase>(relaxed = true)
    private val sent = mutableListOf<List<GymAscent>>()

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        every { training.today() } returns today
        every { training.session(any(), any()) } returns null
        coEvery { training.loadDay(any(), any()) } returns true
        coEvery { training.saveAscents(any(), any(), capture(sent), any()) } returns mockk(relaxed = true)
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = WorkoutViewModel(training, record, mockk(relaxed = true), mockk(relaxed = true))

    @Test fun `si falla no se cierra y sigue lo escrito`() = runTest {
        coEvery { training.saveAscents(any(), any(), any(), any()) } throws IOException()
        val vm = vm().apply { open(1, today); adjust("verde", 2) }
        var closed = false
        vm.save(null, null) { closed = true }; advanceUntilIdle()
        assertFalse(closed)
        assertNotNull(vm.state.value.failure)
        assertEquals(2, vm.state.value.total)
        assertFalse(vm.state.value.saving)
    }

    @Test fun `la via y el bloque a medio poner tambien se guardan`() = runTest {
        val vm = vm().apply { open(1, yesterday); adjust("verde", 1) }
        var closed = false
        vm.save("6b", BoardInput(BoardKind.KILTER, "6c", 45, "", 1, null)) { closed = true }; advanceUntilIdle()
        assertTrue(closed)
        assertEquals(3, sent.single().sumOf { it.count })
    }

    @Test fun `cambiar de dia se lleva lo escrito`() = runTest {
        val vm = vm().apply { open(1, today); adjust("verde", 2); open(1, yesterday) }
        assertEquals(2, vm.state.value.total)
    }

    @Test fun `solo hoy da de alta la visita y sin rocodromo nunca`() = runTest {
        vm().apply { open(1, yesterday); adjust("verde", 1); save(null, null) {} }; advanceUntilIdle()
        vm().apply { open(GymSession.NO_GYM, today); adjust("verde", 1); save(null, null) {} }; advanceUntilIdle()
        coVerify(exactly = 0) { record.execute(any(), any()) }
        vm().apply { open(1, today); adjust("verde", 1); save(null, null) {} }; advanceUntilIdle()
        coVerify(exactly = 1) { record.execute(1, any()) }
    }

    @Test fun `no se guarda encima de un dia que no se ha podido traer`() = runTest {
        coEvery { training.loadDay(any(), any()) } returns false
        val vm = vm().apply { open(1, yesterday); adjust("verde", 2) }; advanceUntilIdle()
        assertEquals(DayLoad.MISSING, vm.state.value.load)
        var closed = false
        vm.save(null, null) { closed = true }; advanceUntilIdle()
        assertFalse(closed)
        assertTrue(sent.isEmpty())
        assertEquals(2, vm.state.value.total)
        // Con conexión llega lo que había, y se suma lo escrito.
        coEvery { training.loadDay(any(), any()) } coAnswers {
            every { training.session(any(), any()) } returns com.meteomontana.android.domain.model.gym.GymSession(1, yesterday, ascents = listOf(GymAscent("rojo", 5)))
            true
        }
        vm.save(null, null) { closed = true }; advanceUntilIdle()
        assertTrue(closed)
        assertEquals(7, sent.single().sumOf { it.count })
    }

    @Test fun `guardar sin nada no crea un entreno vacio`() = runTest {
        vm().apply { open(1, today); save(null, null) {} }; advanceUntilIdle()
        assertTrue(sent.isEmpty())
    }
}
