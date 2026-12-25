package com.meteomontana.android.domain.usecase.forecast

import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.repository.ForecastRepository
import com.meteomontana.android.domain.repository.HereForecastStore
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.domain.util.nowInSpain
import com.meteomontana.android.domain.util.startingAt
import kotlinx.coroutines.CancellationException

/**
 * La previsión de donde está la persona. Guarda la última y, sin red, la devuelve si es de por aquí y aún le quedan días por
 * delante, igual que las escuelas guardadas.
 */
class GetForecastByLocationUseCase(
    private val repository: ForecastRepository,
    private val saved: HereForecastStore? = null,
    private val now: () -> String = ::nowInSpain
) {
    @Throws(Exception::class)
    suspend operator fun invoke(lat: Double, lon: Double, schoolId: String? = null): Forecast = try {
        repository.getForecastByLocation(lat, lon, schoolId).also { fresh -> attempt { saved?.save(fresh) } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        attempt { saved?.load() }?.takeIf { Geo.haversineKm(lat, lon, it.lat, it.lon) <= NEAR_KM }?.startingAt(now()) ?: throw e
    }

    /** La copia es una ayuda: si el móvil no deja guardarla o leerla, como si no la hubiera. */
    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private companion object {
        /** Más lejos ya es el tiempo de otro sitio, y la tarjeta dice «Donde estás». */
        const val NEAR_KM = 15.0
    }
}
