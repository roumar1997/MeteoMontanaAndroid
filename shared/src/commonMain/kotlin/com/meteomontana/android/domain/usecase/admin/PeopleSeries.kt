package com.meteomontana.android.domain.usecase.admin

import com.meteomontana.android.domain.model.DailyActivity
import com.meteomontana.android.domain.repository.ModerationRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** Un punto de la gráfica «Gente en la app». [hour] solo en la de hoy; si no, va de [from] a [to] (AAAA-MM-DD, iguales = un día). */
data class PeoplePoint(val from: String, val to: String, val hour: Int?, val people: Int, val opens: Long)

/** La gráfica entera. [people] = personas distintas del periodo; [previous] = las de ayer (solo en la de hoy). */
data class PeopleSeries(val points: List<PeoplePoint>, val people: Int, val previous: Int?) {
    /** El punto más alto (el último si empatan: es el más reciente). */
    val peak: Int get() = points.indices.maxWithOrNull(compareBy({ points[it].people }, { it })) ?: 0
    val average: Int get() = if (points.isEmpty()) 0 else (points.sumOf { it.people }.toDouble() / points.size + 0.5).toInt()
}

/**
 * Cuánta gente entra, para la gráfica del panel. El servidor solo cuenta día a día, así que los periodos se montan con un
 * día por petición; los días ya cerrados no cambian y se recuerdan. De hoy no guarda las horas de cada entrada: se reparte
 * por la hora de la ÚLTIMA entrada de cada persona, que es lo único que se sabe.
 */
class GetPeopleSeriesUseCase(
    private val repo: ModerationRepository,
    private val clock: Clock = Clock.System,
    private val zone: TimeZone = TimeZone.currentSystemDefault()
) {
    constructor(repo: ModerationRepository) : this(repo, Clock.System, TimeZone.currentSystemDefault())

    private val closed = mutableMapOf<LocalDate, DailyActivity>()

    /** [days]: 1 = hoy por horas; hasta 31, un punto por día; más, un punto por semana. */
    @Throws(Exception::class)
    suspend operator fun invoke(days: Int): PeopleSeries {
        // El día del servidor es el de UTC.
        val today = clock.now().toLocalDateTime(TimeZone.UTC).date
        if (days <= 1) return hours(today)
        val span = if (days <= MAX_DAILY) days else (days + 6) / 7 * 7
        val dates = (span - 1 downTo 0).map { today.minus(it, DateTimeUnit.DAY) }
        val byDate = read(dates, today)
        val points = dates.chunked(if (days <= MAX_DAILY) 1 else 7).map { group ->
            PeoplePoint(
                from = group.first().toString(), to = group.last().toString(), hour = null,
                people = distinct(group, byDate), opens = group.sumOf { byDate.getValue(it).totalOpens }
            )
        }
        return PeopleSeries(points, distinct(dates.takeLast(days), byDate), previous = null)
    }

    private suspend fun hours(today: LocalDate): PeopleSeries {
        val yesterday = today.minus(1, DateTimeUnit.DAY)
        val byDate = read(listOf(yesterday, today), today)
        val now = byDate.getValue(today)
        val byHour = now.users.mapNotNull { u -> u.lastSeen?.let(::localHour)?.let { it to u } }.groupBy({ it.first }, { it.second })
        val last = clock.now().toLocalDateTime(zone).hour
        val points = (0..last).map { h ->
            val users = byHour[h].orEmpty()
            PeoplePoint(today.toString(), today.toString(), h, users.size, users.sumOf { it.openCount.toLong() })
        }
        return PeopleSeries(points, now.users.size, previous = byDate.getValue(yesterday).users.size)
    }

    private fun localHour(serverTime: String): Int? =
        runCatching { LocalDateTime.parse(serverTime.removeSuffix("Z")).toInstant(TimeZone.UTC).toLocalDateTime(zone).hour }.getOrNull()

    private fun distinct(dates: List<LocalDate>, byDate: Map<LocalDate, DailyActivity>): Int =
        dates.flatMapTo(mutableSetOf()) { d -> byDate.getValue(d).users.map { it.uid } }.size

    /** De pocas en pocas: 3 meses son 91 peticiones y no deben atascar al servidor. */
    private suspend fun read(dates: List<LocalDate>, today: LocalDate): Map<LocalDate, DailyActivity> = coroutineScope {
        val gate = Semaphore(PARALLEL)
        val missing = dates.filter { it !in closed }
        val fresh = missing.map { d -> async { gate.withPermit { d to repo.getDailyActivity(d.toString()) } } }.awaitAll().toMap()
        closed += fresh.filterKeys { it < today }
        dates.associateWith { fresh[it] ?: closed.getValue(it) }
    }

    private companion object {
        const val MAX_DAILY = 31
        const val PARALLEL = 6
    }
}
