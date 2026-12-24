package com.meteomontana.android.day

import androidx.lifecycle.SavedStateHandle
import com.meteomontana.android.EsTextSource
import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.DayForecast
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.HourForecast
import com.meteomontana.android.ui.screens.day.DayDetailUiState
import com.meteomontana.android.ui.screens.day.DayDetailViewModel
import com.meteomontana.android.ui.screens.weather.ForecastTarget
import com.meteomontana.android.ui.screens.weather.PlaceForecast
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

/** La página de un día: sus horas, y pasar a otro día sin volver a pedir nada. */
@OptIn(ExperimentalCoroutinesApi::class)
class DayDetailViewModelTest {
    init { EsTextSource.install() }

    private val dispatcher = StandardTestDispatcher()
    private val forecasts: PlaceForecast = mockk()

    private fun hour(time: String, score: Int) = HourForecast(time, 20.0, 40.0, 10.0, 0.0, 0, 10, null, score, "ok", 1)
    private fun day(date: String, score: Int) = DayForecast(date, 25.0, 12.0, 0.0, score, "ok")

    // Muy en el futuro: así ninguna hora «ha pasado» al correr la prueba.
    private val forecast = Forecast(
        schoolId = "esc", schoolName = "Zarzalejo", lat = 40.0, lon = -4.0,
        current = Current("2099-07-19T10:00", 20.0, 40.0, 10.0, 0.0, 0, 10, null, 0.0, 0.0, true, 70, "ok", emptyList(), null),
        hours = listOf(hour("2099-07-19T10:00", 70), hour("2099-07-19T11:00", 72), hour("2099-07-20T10:00", 65)),
        days = listOf(day("2099-07-19", 71), day("2099-07-20", 66)), bestDay = null, bestWindow = null
    )

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { forecasts(any()) } returns forecast
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(day: Int, args: Map<String, String> = mapOf("schoolId" to "esc")) = DayDetailViewModel(SavedStateHandle(args + ("dayIndex" to "$day")), forecasts)

    private fun DayDetailViewModel.loaded() = state.value as DayDetailUiState.Loaded

    @Test fun `trae solo las horas de ese dia y su mejor rato`() = runTest {
        val vm = vm(0); advanceUntilIdle()
        assertEquals(2, vm.loaded().view.hours.size)
        assertEquals(10..11, vm.loaded().view.best?.let { it.from..it.to })
        assertEquals("Zarzalejo", vm.loaded().place)
    }

    @Test fun `cambia de dia sin salir`() = runTest {
        val vm = vm(0); advanceUntilIdle()
        vm.choose(1)
        assertEquals(1, vm.loaded().index)
        assertEquals("2099-07-20T10:00", vm.loaded().view.hours.single().time)
    }

    @Test fun `un dia que ya no esta en la prevision abre el ultimo`() = runTest {
        val vm = vm(9); advanceUntilIdle()
        assertEquals(1, vm.loaded().index)
    }

    @Test fun `por coordenadas es donde esta la persona`() = runTest {
        coEvery { forecasts(ForecastTarget.Spot(41.0, 2.0)) } returns forecast
        val vm = vm(0, mapOf("lat" to "41.0", "lon" to "2.0")); advanceUntilIdle()
        assertNull(vm.loaded().place)
    }

    @Test fun `si falla se puede reintentar`() = runTest {
        coEvery { forecasts(any()) } throws java.net.UnknownHostException()
        val vm = vm(0); advanceUntilIdle()
        assertTrue(vm.state.value is DayDetailUiState.Error)
        coEvery { forecasts(any()) } returns forecast
        vm.load(); advanceUntilIdle()
        assertEquals(0, vm.loaded().index)
    }
}
