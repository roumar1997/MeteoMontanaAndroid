package com.meteomontana.android.weather

import com.meteomontana.android.data.saved.OfflineSnapshot
import com.meteomontana.android.data.saved.SavedSchoolRepository
import com.meteomontana.android.domain.model.DayForecast
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.usecase.forecast.GetForecastByLocationUseCase
import com.meteomontana.android.domain.usecase.forecast.GetForecastUseCase
import com.meteomontana.android.domain.util.nowInSpain
import com.meteomontana.android.ui.screens.weather.ForecastTarget
import com.meteomontana.android.ui.screens.weather.PlaceForecast
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownHostException

/** Sin red vale la previsión guardada, pero solo lo que le quede por delante: «hoy» no puede ser la semana pasada. */
class PlaceForecastTest {
    private val byId: GetForecastUseCase = mockk()
    private val byPlace: GetForecastByLocationUseCase = mockk()
    private val saved: SavedSchoolRepository = mockk()
    private val load = PlaceForecast(byId, byPlace, saved)
    private val today = nowInSpain().take(10)

    private fun snapshot(vararg dates: String) = OfflineSnapshot(
        school = mockk(relaxed = true), blocks = emptyList(), lines = emptyList(), faces = emptyList(), forecastFetchedAt = 0L,
        forecast = Forecast("esc", "Zarzalejo", 40.0, -4.0, mockk(), emptyList(), dates.map { DayForecast(it, 20.0, 10.0, 0.0, 60, "") }, null, null)
    )

    @Test fun `sin red usa la guardada desde hoy`() = runTest {
        coEvery { byId("esc") } throws UnknownHostException()
        coEvery { saved.loadOffline("esc") } returns snapshot("2020-01-01", today, "2099-01-01")
        assertEquals(listOf(today, "2099-01-01"), load(ForecastTarget.School("esc")).days.map { it.date })
    }

    @Test fun `una guardada que ya paso entera no vale`() = runTest {
        coEvery { byId("esc") } throws UnknownHostException()
        coEvery { saved.loadOffline("esc") } returns snapshot("2020-01-01")
        assertTrue(runCatching { load(ForecastTarget.School("esc")) }.exceptionOrNull() is UnknownHostException)
    }
}
