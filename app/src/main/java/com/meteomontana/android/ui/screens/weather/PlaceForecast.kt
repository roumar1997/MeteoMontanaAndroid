package com.meteomontana.android.ui.screens.weather

import com.meteomontana.android.data.saved.SavedSchoolRepository
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.usecase.forecast.GetForecastByLocationUseCase
import com.meteomontana.android.domain.usecase.forecast.GetForecastUseCase
import com.meteomontana.android.domain.util.nowInSpain
import com.meteomontana.android.domain.util.startingAt
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/** De qué sitio se pide el tiempo. */
sealed interface ForecastTarget {
    data class School(val id: String) : ForecastTarget
    data class Spot(val lat: Double, val lon: Double) : ForecastTarget
}

/** La previsión de un sitio; sin red, la de la escuela guardada si aún le quedan días por delante. */
class PlaceForecast @Inject constructor(
    private val getForecast: GetForecastUseCase,
    private val getForecastByLocation: GetForecastByLocationUseCase,
    private val savedSchools: SavedSchoolRepository
) {
    suspend operator fun invoke(target: ForecastTarget): Forecast = when (target) {
        is ForecastTarget.Spot -> getForecastByLocation(target.lat, target.lon, null)
        is ForecastTarget.School -> try {
            getForecast(target.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            saved(target.id) ?: throw e
        }
    }

    private suspend fun saved(schoolId: String): Forecast? =
        runCatching { savedSchools.loadOffline(schoolId) }.getOrNull()?.forecast?.startingAt(nowInSpain())
}
