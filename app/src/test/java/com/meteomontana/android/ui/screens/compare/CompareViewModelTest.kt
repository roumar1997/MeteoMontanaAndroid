package com.meteomontana.android.ui.screens.compare

import androidx.lifecycle.SavedStateHandle
import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.usecase.forecast.GetForecastUseCase
import com.meteomontana.android.domain.usecase.schools.GetSchoolByIdUseCase
import com.meteomontana.android.EsTextSource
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** Comparar escuelas: que falle una no estropea las demás. */
@OptIn(ExperimentalCoroutinesApi::class)
class CompareViewModelTest {
    init { EsTextSource.install() }

    private val forecasts = mockk<GetForecastUseCase>()
    private val schools = mockk<GetSchoolByIdUseCase>()
    private val location = mockk<LocationProvider>()

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        listOf("a", "b").forEach { id ->
            coEvery { forecasts.invoke(id) } returns Forecast(id, id.uppercase(), 40.0, -4.0, mockk<Current>(relaxed = true), emptyList(), emptyList(), null, null)
        }
        coEvery { schools.invoke(any()) } throws IOException()
        coEvery { location.current() } returns null
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(ids: String) = CompareViewModel(SavedStateHandle(mapOf("ids" to ids)), forecasts, schools, location)

    @Test fun `sin ubicacion ni tipo de roca tambien compara`() = runTest {
        val vm = vm("a,b"); advanceUntilIdle()
        assertEquals(listOf("a", "b"), vm.state.value.schools.map { it.id })
        assertEquals(0, vm.state.value.missing)
    }

    @Test fun `si falla una se comparan las otras y se dice cuantas faltan`() = runTest {
        coEvery { forecasts.invoke("x") } throws IOException()
        val vm = vm("a,x,b"); advanceUntilIdle()
        assertEquals(2, vm.state.value.schools.size)
        assertEquals(1, vm.state.value.missing)
        assertNull(vm.state.value.error)
    }

    @Test fun `si fallan todas lo dice y reintentar las trae`() = runTest {
        coEvery { forecasts.invoke("x") } throws IOException()
        val vm = vm("x"); advanceUntilIdle()
        assertTrue(!vm.state.value.error.isNullOrBlank())
        coEvery { forecasts.invoke("x") } returns Forecast("x", "X", 40.0, -4.0, mockk<Current>(relaxed = true), emptyList(), emptyList(), null, null)
        vm.load(); advanceUntilIdle()
        assertEquals(1, vm.state.value.schools.size)
        assertNull(vm.state.value.error)
    }
}
