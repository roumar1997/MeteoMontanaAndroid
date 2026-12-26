package com.meteomontana.android.profile

import androidx.lifecycle.SavedStateHandle
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.journal.DeleteJournalEntryUseCase
import com.meteomontana.android.ui.screens.profile.DiarySource
import com.meteomontana.android.ui.screens.profile.DiaryViewModel
import com.meteomontana.android.EsTextSource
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
import java.io.IOException

/** El diario no hace como que ha guardado o borrado si no ha sido así, y un fallo al refrescar no vacía lo que se ve. */
@OptIn(ExperimentalCoroutinesApi::class)
class DiaryViewModelTest {
    init { EsTextSource.install() }

    private val source = mockk<DiarySource>()
    private val delete = mockk<DeleteJournalEntryUseCase>()
    private val entry = JournalSession("a", "s1", "Zarzalejo", null, "Contrapunto", "6b+", null, "2026-12-22", "", "BOULDER", "l1", "DONE")

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        coEvery { source.entries(any()) } returns listOf(entry)
        coEvery { source.info(any()) } returns emptyMap()
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(uid: String? = null) = DiaryViewModel(SavedStateHandle(mapOf("uid" to uid)), source, mockk(relaxed = true), delete, mockk(relaxed = true))

    @Test fun `sin red el borrado queda en la cola y el ascenso deja de salir`() = runTest {
        coEvery { delete(any()) } throws IOException()
        coEvery { source.deleteLater(any()) } returns Unit
        val vm = vm(); advanceUntilIdle()
        coEvery { source.entries(any()) } throws IOException()
        var closed = false
        vm.delete(entry) { closed = true }; advanceUntilIdle()
        assertTrue(closed)
        assertTrue(vm.state.value.entries.isEmpty())
        assertNull(vm.state.value.failure)
        coVerify(exactly = 1) { source.deleteLater("a") }
    }

    @Test fun `si no se puede ni borrar ni apuntar el borrado se dice y el ascenso sigue`() = runTest {
        coEvery { delete(any()) } throws IOException()
        coEvery { source.deleteLater(any()) } throws IOException()
        val vm = vm(); advanceUntilIdle()
        var closed = false
        vm.delete(entry) { closed = true }; advanceUntilIdle()
        assertFalse(closed)
        assertNotNull(vm.state.value.failure)
        assertFalse(vm.state.value.busy)
        assertEquals(listOf(entry), vm.state.value.entries)
    }

    @Test fun `al borrar se cierra y se vuelve a pedir la lista`() = runTest {
        coEvery { delete(any()) } returns Unit
        val vm = vm(); advanceUntilIdle()
        coEvery { source.entries(any()) } returns emptyList()
        var closed = false
        vm.delete(entry) { closed = true }; advanceUntilIdle()
        assertTrue(closed)
        assertTrue(vm.state.value.entries.isEmpty())
    }

    @Test fun `sin red al refrescar se queda lo que habia`() = runTest {
        val vm = vm(); advanceUntilIdle()
        coEvery { source.entries(any()) } throws IOException()
        vm.load(); advanceUntilIdle()
        assertEquals(listOf(entry), vm.state.value.entries)
        assertNull(vm.state.value.error)
    }

    @Test fun `sin red la primera vez se dice`() = runTest {
        coEvery { source.entries(any()) } throws IOException()
        val vm = vm(); advanceUntilIdle()
        assertNotNull(vm.state.value.error)
    }

    @Test fun `el diario de otra persona no se puede tocar`() = runTest {
        val vm = vm("otra"); advanceUntilIdle()
        vm.delete(entry) {}; advanceUntilIdle()
        coVerify(exactly = 0) { delete(any()) }
    }
}
