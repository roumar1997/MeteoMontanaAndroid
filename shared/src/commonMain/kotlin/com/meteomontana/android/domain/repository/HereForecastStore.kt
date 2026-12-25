package com.meteomontana.android.domain.repository

import com.meteomontana.android.domain.model.Forecast

/** La última previsión de donde estaba la persona, guardada en el móvil para cuando no haya conexión. */
interface HereForecastStore {
    suspend fun save(forecast: Forecast)
    suspend fun load(): Forecast?
}
