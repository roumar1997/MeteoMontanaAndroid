package com.meteomontana.android.weather

import com.meteomontana.android.EsTextSource
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.FavoriteSchool
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.usecase.blocks.GetBlocksUseCase
import com.meteomontana.android.domain.usecase.favorites.GetMyFavoritesUseCase
import com.meteomontana.android.ui.screens.weather.ForecastTarget
import com.meteomontana.android.ui.screens.weather.PlaceForecast
import com.meteomontana.android.ui.screens.weather.ScoredSchoolsSource
import com.meteomontana.android.ui.screens.weather.WeatherPlace
import com.meteomontana.android.ui.screens.weather.WeatherProblem
import com.meteomontana.android.ui.screens.weather.WeatherViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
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

/** Pestaña Tiempo: nunca enseña el tiempo de otro sitio ni pierde lo que ya se veía. */
@OptIn(ExperimentalCoroutinesApi::class)
class WeatherViewModelTest {
    init { EsTextSource.install() }

    private val dispatcher = StandardTestDispatcher()
    private val forecasts: PlaceForecast = mockk()
    private val favorites: GetMyFavoritesUseCase = mockk()
    private val blocks: GetBlocksUseCase = mockk()
    private val schools: ScoredSchoolsSource = mockk()
    private val location: LocationProvider = mockk()

    private val zarzalejo = WeatherPlace("zarzalejo", "Zarzalejo")
    private val escorial = WeatherPlace("escorial", "El Escorial")
    private val here = ForecastTarget.Spot(41.0, 2.0)

    private fun forecast(name: String) = Forecast(
        "id", name, 40.0, -3.0, Current("t", 20.0, 40.0, 10.0, 0.0, 0, 10, null, 0.0, 0.0, true, 70, "ok", emptyList(), null), emptyList(), emptyList(), null, null
    )

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { favorites() } returns emptyList()
        coEvery { blocks(any()) } returns emptyList()
        every { blocks.cached(any()) } returns null
        every { schools.load() } returns emptyFlow()
        every { location.hasPermission() } returns true
        coEvery { location.current() } returns UserLocation(41.0, 2.0)
        coEvery { forecasts(here) } returns forecast("aquí")
        coEvery { forecasts(ForecastTarget.School("zarzalejo")) } returns forecast("Zarzalejo")
        coEvery { forecasts(ForecastTarget.School("escorial")) } returns forecast("El Escorial")
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = WeatherViewModel(forecasts, favorites, blocks, schools, location)

    @Test fun `empieza por donde esta la persona`() = runTest {
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        assertNull(vm.state.value.place)
        assertEquals("aquí", vm.state.value.forecast?.schoolName)
    }

    @Test fun `sin permiso lo dice y las favoritas siguen a mano`() = runTest {
        every { location.hasPermission() } returns false
        coEvery { favorites() } returns listOf(FavoriteSchool("s1", "Escuela 1", null, null, true))
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        assertEquals(WeatherProblem.NoPermission, vm.state.value.problem)
        assertEquals(1, vm.state.value.favorites.size)
        vm.choose(zarzalejo); advanceUntilIdle()
        assertEquals("Zarzalejo", vm.state.value.forecast?.schoolName)
    }

    @Test fun `sin saber donde esta no ensena el tiempo de Madrid`() = runTest {
        coEvery { location.current() } returns null
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        assertNull(vm.state.value.forecast)
        assertEquals(WeatherProblem.NoFix, vm.state.value.problem)
    }

    @Test fun `al volver a la pestana sigue el sitio elegido`() = runTest {
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        vm.choose(zarzalejo); advanceUntilIdle()
        vm.refresh(); advanceUntilIdle()
        assertEquals(zarzalejo, vm.state.value.place)
        assertEquals("Zarzalejo", vm.state.value.forecast?.schoolName)
    }

    @Test fun `una respuesta tardia no pisa al ultimo sitio elegido`() = runTest {
        coEvery { forecasts(ForecastTarget.School("zarzalejo")) } coAnswers { delay(5_000); forecast("Zarzalejo") }
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        vm.choose(zarzalejo); vm.choose(escorial); advanceUntilIdle()
        assertEquals("El Escorial", vm.state.value.forecast?.schoolName)
    }

    @Test fun `mientras llega otro sitio no se ve la nota del anterior`() = runTest {
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        vm.choose(zarzalejo)
        assertNull(vm.state.value.forecast)
    }

    @Test fun `si falla al refrescar se queda lo que habia`() = runTest {
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        coEvery { forecasts(here) } throws java.net.UnknownHostException()
        vm.refresh(); advanceUntilIdle()
        assertEquals("aquí", vm.state.value.forecast?.schoolName)
        assertNull(vm.state.value.problem)
    }

    @Test fun `si falla de primeras se puede reintentar`() = runTest {
        coEvery { forecasts(here) } throws java.net.UnknownHostException()
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        assertTrue(vm.state.value.problem is WeatherProblem.Failed)
        coEvery { forecasts(here) } returns forecast("aquí")
        vm.retry(); advanceUntilIdle()
        assertEquals("aquí", vm.state.value.forecast?.schoolName)
    }

    @Test fun `una escuela trae sus piedras y al dejarla desaparecen`() = runTest {
        val stone: Block = mockk()
        coEvery { blocks("zarzalejo") } returns listOf(stone)
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        vm.choose(zarzalejo); advanceUntilIdle()
        assertEquals(listOf(stone), vm.state.value.stones)
        vm.choose(null); advanceUntilIdle()
        assertTrue(vm.state.value.stones.isEmpty())
    }
}
