package com.meteomontana.android.domain.usecase.profile

import com.meteomontana.android.domain.model.WeekendAlert

/** Qué se puede elegir en el aviso del fin de semana y qué hace falta para guardarlo, igual en las dos apps. */
object WeekendAlertRules {
    enum class Missing { SCHOOL, DAY }

    const val MAX_SCHOOLS = 3
    const val DEFAULT_RADIUS = 50
    const val DEFAULT_THRESHOLD = 70
    val RADII = listOf(25, 50, 100, 200)
    val THRESHOLDS = listOf(60, 70, 80)
    private const val NEARBY = "NEARBY"
    private const val SCHOOLS = "SCHOOLS"
    private val HOURS = listOf(7, 8, 9, 10, 20, 21)

    /** Entre las mejores de alrededor, o entre las que he elegido. */
    fun isNearby(alert: WeekendAlert?): Boolean = alert?.mode.equals(NEARBY, ignoreCase = true)

    fun setNearby(alert: WeekendAlert, on: Boolean): WeekendAlert =
        if (on) alert.copy(mode = NEARBY, radiusKm = alert.radiusKm ?: DEFAULT_RADIUS) else alert.copy(mode = SCHOOLS)

    fun toggleDay(alert: WeekendAlert, day: Int): WeekendAlert =
        alert.copy(alertDays = if (day in alert.alertDays) alert.alertDays - day else (alert.alertDays + day).sorted())

    fun add(alert: WeekendAlert, id: String): WeekendAlert =
        if (alert.schoolIds.size >= MAX_SCHOOLS || id in alert.schoolIds) alert else alert.copy(schoolIds = alert.schoolIds + id)

    fun remove(alert: WeekendAlert, id: String): WeekendAlert = alert.copy(schoolIds = alert.schoolIds - id)

    /** Las horas que se ofrecen; si se guardó otra (desde el asistente), también sale. */
    fun hours(alert: WeekendAlert): List<Int> = (HOURS + alert.notifyHour).distinct().sorted()

    /** null = se puede guardar. */
    fun missing(alert: WeekendAlert): Missing? = when {
        !alert.enabled -> null
        !isNearby(alert) && alert.schoolIds.isEmpty() -> Missing.SCHOOL
        alert.alertDays.isEmpty() -> Missing.DAY
        else -> null
    }

    /**
     * Lo que se manda. Por cercanía se mide desde donde estoy al guardar ([lat], [lon]); sin GPS vale el último sitio, y sin
     * ninguno no se puede (null).
     */
    fun toSend(alert: WeekendAlert, lat: Double?, lon: Double?): WeekendAlert? {
        if (!isNearby(alert)) return alert.copy(radiusKm = null, lat = null, lon = null)
        if (lat != null && lon != null) return alert.copy(lat = lat, lon = lon)
        return alert.takeIf { it.lat != null && it.lon != null }
    }
}
