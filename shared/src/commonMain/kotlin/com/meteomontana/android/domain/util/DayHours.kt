package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.HourForecast
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** A partir de esta nota se puede escalar. La misma en toda la app. */
const val GOOD_SCORE = 55

/** Tramo seguido de horas, ambas incluidas: [from] = 13 y [to] = 17 es «de 13 a 18 h». */
data class HourRun(val from: Int, val to: Int) {
    operator fun contains(hour: Int): Boolean = hour in from..to
}

/** Hora del día (0-23) de una hora de la previsión, que viene como «2026-12-24T13:00». */
val HourForecast.hourOfDay: Int get() = time.drop(11).take(2).toIntOrNull() ?: 0

/** Una hora de un día, vista desde ahora. */
object DayHours {
    private const val NEARLY_AS_GOOD = 8

    /** Las horas del día [date] (AAAA-MM-DD). */
    fun of(hours: List<HourForecast>, date: String): List<HourForecast> = hours.filter { it.time.startsWith(date.take(10)) }

    /** ¿Ya ha pasado? [now] es la hora del sitio, con el mismo formato que las de la previsión. */
    fun isPast(hour: HourForecast, now: String): Boolean = hour.time.take(HOUR_CHARS) < now.take(HOUR_CHARS)

    /**
     * Lo mejor de un día: el tramo seguido alrededor de la hora con más nota en el que casi no baja. Se mira con luz de
     * sol en [lat], [lon] y lo que queda por delante; si ya es de noche, las horas que falten. Null si ninguna llega a [GOOD_SCORE].
     */
    fun best(hours: List<HourForecast>, now: String, lat: Double, lon: Double): HourRun? {
        val ahead = hours.filterNot { isPast(it, now) }
        val pool = ahead.filterNot { Daylight.isNight(it.time, lat, lon) }.ifEmpty { ahead }
        val top = pool.maxOfOrNull { it.score } ?: return null
        if (top < GOOD_SCORE) return null
        val floor = maxOf(top - NEARLY_AS_GOOD, GOOD_SCORE)
        val peak = pool.indexOfFirst { it.score == top }
        var from = peak
        var to = peak
        while (from > 0 && pool[from - 1].score >= floor) from--
        while (to < pool.lastIndex && pool[to + 1].score >= floor) to++
        return HourRun(pool[from].hourOfDay, pool[to].hourOfDay)
    }

    private const val HOUR_CHARS = 13
}

/** Si a una hora es de noche en un sitio: para pintar una luna y no un sol. Error de pocos minutos, de sobra para eso. */
object Daylight {
    private const val HORIZON_DEGREES = -0.83
    private const val AXIAL_TILT = 23.44

    /** Para iOS, que no ve los valores por defecto. */
    fun isNightInSpain(time: String, lat: Double, lon: Double): Boolean = isNight(time, lat, lon)

    /** [time] es hora local del sitio («2026-12-24T19:00»); [zone], la suya. */
    fun isNight(time: String, lat: Double, lon: Double, zone: TimeZone = TimeZone.of("Europe/Madrid")): Boolean {
        val at = runCatching { LocalDateTime.parse(time.take(MINUTE_CHARS)) }.getOrNull() ?: return false
        val (rise, set) = sunHours(at.date, lat, lon, zone.offsetAt(at.toInstant(zone)).totalSeconds / 3600.0) ?: return false
        // La hora «19» cuenta entera: manda su mitad.
        val middle = at.hour + 0.5
        return middle < rise || middle > set
    }

    /** Salida y puesta en horas locales; null donde el sol no sale o no se pone ese día. */
    private fun sunHours(date: LocalDate, lat: Double, lon: Double, offset: Double): Pair<Double, Double>? {
        val dayAngle = 2 * PI * (date.dayOfYear - 81) / 365.0
        val declination = asin(sin(rad(AXIAL_TILT)) * sin(dayAngle))
        val equationMinutes = 9.87 * sin(2 * dayAngle) - 7.53 * cos(dayAngle) - 1.5 * sin(dayAngle)
        val noon = 12 + offset - lon / 15 - equationMinutes / 60
        val cosine = (sin(rad(HORIZON_DEGREES)) - sin(rad(lat)) * sin(declination)) / (cos(rad(lat)) * cos(declination))
        if (cosine !in -1.0..1.0) return null
        val half = acos(cosine) * 12 / PI
        return noon - half to noon + half
    }

    private fun rad(degrees: Double) = degrees * PI / 180
    private const val MINUTE_CHARS = 16
}

/** La hora de ahora en España, escrita como las horas de la previsión. */
fun nowInSpain(): String = Clock.System.now().toLocalDateTime(TimeZone.of("Europe/Madrid")).toString()

/**
 * Una previsión guardada hace días empieza en el pasado: se queda en lo que vale desde [today] (AAAA-MM-DD, o con su hora).
 * Null si no le queda ningún día por delante. Con la hora, lo de «ahora» sale de esa hora y no de cuando se descargó.
 */
fun Forecast.startingAt(today: String): Forecast? {
    val left = days.filter { it.date.take(DATE_CHARS) >= today.take(DATE_CHARS) }
    if (left.isEmpty()) return null
    return copy(current = currentAt(today), days = left, hours = hours.filter { it.time.take(DATE_CHARS) >= today.take(DATE_CHARS) })
}

private fun Forecast.currentAt(now: String): Current {
    val hour = hours.firstOrNull { now.length >= HOUR_CHARS && it.time.take(HOUR_CHARS) == now.take(HOUR_CHARS) }
    if (hour == null || current.time.take(HOUR_CHARS) == now.take(HOUR_CHARS)) return current
    val rainSince = hours.filter { it.time.take(HOUR_CHARS) in current.time.take(HOUR_CHARS)..now.take(HOUR_CHARS) }.sumOf { it.precipitation }
    return current.copy(
        time = hour.time, temperature = hour.temperature, humidity = hour.humidity, windSpeed = hour.windSpeed,
        precipitation = hour.precipitation, precipitationProbability = hour.precipitationProbability, cloudCover = hour.cloudCover,
        dewPoint = hour.dewPoint, score = hour.score, scoreLabel = hour.scoreLabel, windGust = hour.windGust, windDirection = hour.windDirection,
        // Lo que ha debido llover desde entonces moja la roca; los motivos y el secado eran los de aquella hora.
        dryRock = current.dryRock && rainSince < WETTING_MM, factors = emptyList(), drying = null
    )
}

private const val DATE_CHARS = 10
private const val HOUR_CHARS = 13
private const val WETTING_MM = 0.2
