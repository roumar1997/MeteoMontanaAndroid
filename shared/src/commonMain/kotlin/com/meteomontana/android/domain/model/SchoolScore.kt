package com.meteomontana.android.domain.model

import com.meteomontana.android.domain.util.nowInSpain
import com.meteomontana.android.domain.util.startingAt
import kotlin.math.roundToInt

data class SchoolScore(
    val id: String,
    val todayScore: Int,
    val hourlyScores: List<Int>,
    val dryRock: Boolean,
    val rainMm: Double = 0.0,
    val rainProb: Int = 0,
    val hourlyRain: List<Double> = emptyList(),
    val hourlyWind: List<Int> = emptyList(),
    val hourlyGusts: List<Int?> = emptyList(),
    val hourlyWindDirection: List<Int?> = emptyList()
) {
    companion object {
        /** La nota de la lista a partir del pronóstico guardado (sin red), desde la hora [now]. Null si ya no llega hasta hoy. */
        fun fromSaved(id: String, forecast: Forecast, now: String = nowInSpain()): SchoolScore? =
            forecast.startingAt(now)?.let { left -> fromForecast(id, left.copy(hours = left.hours.filter { it.time.take(HOUR_CHARS) >= now.take(HOUR_CHARS) })) }

        private const val HOUR_CHARS = 13

        private fun fromForecast(id: String, forecast: Forecast) = SchoolScore(
            id = id,
            todayScore = forecast.current.score,
            hourlyScores = forecast.hours.map { it.score },
            dryRock = forecast.current.dryRock,
            rainMm = forecast.current.precip24h,
            rainProb = forecast.current.precipitationProbability,
            hourlyRain = forecast.hours.map { it.precipitation },
            hourlyWind = forecast.hours.map { it.windSpeed.roundToInt() },
            hourlyGusts = forecast.hours.map { it.windGust?.roundToInt() },
            hourlyWindDirection = forecast.hours.map { it.windDirection }
        )
    }
}

/**
 * Lluvia y nota hora a hora de una escuela para las próximas 48 h (modo «Previsión» del Radar). [startTime] es la hora
 * local ISO de la primera posición ("2026-10-22T18:00"); las tres listas van alineadas, una posición por hora.
 */
data class SchoolRainOutlook(
    val id: String,
    val startTime: String?,
    val rainMm: List<Double>,
    val rainProb: List<Int>,
    val scores: List<Int>
)

/** Score de un tramo de días elegidos (selector de días de la lista). */
data class RangeScore(
    val id: String,
    val combinedScore: Int,        // media de días − penalización por lluvia
    val avgScore: Int,             // media simple (sin penalizar)
    val days: List<RangeDayScore>,
    val rainDays: Int,
    val maxRainMm: Double
)

data class RangeDayScore(
    val date: String,
    val score: Int,
    val rainMm: Double,
    val rainProb: Int,
    val rainy: Boolean
)
