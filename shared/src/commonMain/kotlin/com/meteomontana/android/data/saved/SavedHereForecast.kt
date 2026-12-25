package com.meteomontana.android.data.saved

import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.repository.HereForecastStore
import com.meteomontana.db.MeteoMontanaDb
import kotlinx.datetime.Clock

/**
 * La previsión de «Donde estás», en la misma tabla que las de las escuelas y con una clave que ninguna escuela puede tener.
 * Dice dónde ha estado la persona: se borra al cerrar sesión.
 */
class SavedHereForecast(private val db: MeteoMontanaDb) : HereForecastStore {
    override suspend fun save(forecast: Forecast) {
        db.schemaQueries.upsertForecast(KEY, ForecastJson.encode(forecast), Clock.System.now().toEpochMilliseconds())
    }

    override suspend fun load(): Forecast? =
        db.schemaQueries.findForecast(KEY).executeAsOneOrNull()?.let { ForecastJson.decode(it.forecastJson) }

    companion object { const val KEY = "@here" }
}
