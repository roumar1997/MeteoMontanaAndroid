package com.meteomontana.android.domain.usecase.forecast

import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.DayForecast
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.RangeScore
import com.meteomontana.android.domain.model.SchoolRainOutlook
import com.meteomontana.android.domain.model.SchoolScore
import com.meteomontana.android.domain.repository.ForecastRepository
import com.meteomontana.android.domain.repository.HereForecastStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** «Donde estás» se quedaba sin previsión al perder la conexión, y las escuelas no (2026-12-25). */
class GetForecastByLocationUseCaseTest {
    private class NoNetwork : Exception()

    private class Server(var answer: Forecast?) : ForecastRepository {
        override suspend fun getForecast(schoolId: String): Forecast = error("no se usa")
        override suspend fun getForecastByLocation(lat: Double, lon: Double, schoolId: String?): Forecast = answer ?: throw NoNetwork()
        override suspend fun getTodayScores(ids: List<String>): List<SchoolScore> = emptyList()
        override suspend fun getRainOutlook(ids: List<String>): List<SchoolRainOutlook> = emptyList()
        override suspend fun getRangeScores(ids: List<String>, dates: List<String>): List<RangeScore> = emptyList()
        override fun invalidateTodayScores() = Unit
    }

    private class Phone(var copy: Forecast? = null, private val broken: Boolean = false) : HereForecastStore {
        override suspend fun save(forecast: Forecast) { if (broken) error("disco lleno") else copy = forecast }
        override suspend fun load(): Forecast? = if (broken) error("ilegible") else copy
    }

    private val current = Current("2026-12-25T10:00", 11.0, 50.0, 5.0, 0.0, 0, 10, 2.0, 0.0, 0.0, true, 88, "", emptyList(), null)

    private fun forecast(vararg dates: String) =
        Forecast("", "", 40.42, -3.70, current, emptyList(), dates.map { DayForecast(it, 20.0, 10.0, 0.0, 60, "") }, null, null)

    private fun load(server: Server, phone: HereForecastStore?) = GetForecastByLocationUseCase(server, phone) { "2026-12-25T10:30" }

    @Test fun sinRedSaleLaUltimaDesdeHoy() = runTest {
        val server = Server(forecast("2026-12-24", "2026-12-25", "2026-12-26"))
        val here = load(server, Phone())
        here(40.42, -3.70)
        server.answer = null
        assertEquals(listOf("2026-12-25", "2026-12-26"), here(40.43, -3.71).days.map { it.date })
    }

    @Test fun laDeOtroSitioNoVale() = runTest {
        assertFailsWith<NoNetwork> { load(Server(null), Phone(forecast("2026-12-25")))(41.65, -0.88) }
    }

    @Test fun laQueYaPasoEnteraNoVale() = runTest {
        assertFailsWith<NoNetwork> { load(Server(null), Phone(forecast("2026-12-20")))(40.42, -3.70) }
    }

    @Test fun siElMovilNoDejaGuardarSeVeLoDelServidorYSinRedElFalloEsElDeLaRed() = runTest {
        val phone = Phone(broken = true)
        assertEquals(1, load(Server(forecast("2026-12-25")), phone)(40.42, -3.70).days.size)
        assertFailsWith<NoNetwork> { load(Server(null), phone)(40.42, -3.70) }
        assertFailsWith<NoNetwork> { load(Server(null), null)(40.42, -3.70) }
    }
}
