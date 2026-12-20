package com.meteomontana.android.domain.model

data class Forecast(
    val schoolId: String,
    val schoolName: String,
    val lat: Double,
    val lon: Double,
    val current: Current,
    val hours: List<HourForecast>,
    val days: List<DayForecast>,
    val bestDay: BestDay?,
    val bestWindow: OptimalWindow?
)

data class Current(
    val time: String,
    val temperature: Double,
    val humidity: Double,
    val windSpeed: Double,
    val precipitation: Double,
    val precipitationProbability: Int,
    val cloudCover: Int,
    val dewPoint: Double?,
    val precip24h: Double,
    val precip72h: Double,
    val dryRock: Boolean,
    val score: Int,
    val scoreLabel: String,
    val factors: List<ScoreFactor>,
    /** Estimación de secado tras lluvia según tipo de roca. Null si no aplica. */
    val drying: RockDrying? = null,
    val windGust: Double? = null,
    val windDirection: Int? = null
)

data class RockDrying(val wet: Boolean, val dryingHours: Int?, val message: String?)

data class HourForecast(
    val time: String,
    val temperature: Double,
    val humidity: Double,
    val windSpeed: Double,
    val precipitation: Double,
    val precipitationProbability: Int,
    val cloudCover: Int,
    val dewPoint: Double?,
    val score: Int,
    val scoreLabel: String,
    val weatherCode: Int = 0,
    val windGust: Double? = null,
    /** Grados desde los que sopla (0 = norte). */
    val windDirection: Int? = null
)

data class DayForecast(
    val date: String,
    val tempMax: Double,
    val tempMin: Double,
    val precipitationTotal: Double,
    val avgScore: Int,
    val scoreLabel: String
)

data class BestDay(val date: String, val score: Int, val label: String, val daysFromToday: Int)

data class OptimalWindow(val start: String, val end: String, val avgScore: Int)

data class ScoreFactor(val name: String, val display: String, val passes: Boolean)
