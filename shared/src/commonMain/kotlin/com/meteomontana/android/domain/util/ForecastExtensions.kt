package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.HourForecast

private const val HOUR_CHARS = 13

/**
 * Las próximas [count] horas, contando desde [now] (hora de España, como las de la previsión: con la del móvil, en Canarias la
 * primera era una hora ya pasada). Si la previsión se ha quedado entera en el pasado, las primeras que haya.
 */
fun Forecast.hoursFromNow(count: Int = 16, now: String = nowInSpain()): List<HourForecast> = hours.fromNow(count, now)

fun List<HourForecast>.fromNow(count: Int = 16, now: String = nowInSpain()): List<HourForecast> {
    val ahead = dropWhile { it.time.take(HOUR_CHARS) < now.take(HOUR_CHARS) }
    return ahead.ifEmpty { this }.take(count)
}
