package com.meteomontana.android.domain.usecase.meetups

import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.util.Geo

/** Qué quedadas se ven: todas, solo de roca o solo de rocódromo. */
enum class MeetupPlaceKind { ALL, ROCK, GYM }

/** Lo que se filtra en el móvil; escuela y «seguidos» los filtra el servidor. */
data class MeetupListFilter(
    val kind: MeetupPlaceKind = MeetupPlaceKind.ALL,
    val privacy: String? = null,
    val maxDistanceKm: Int? = null,
    val days: Set<String> = emptySet(),
    val discipline: String? = null
)

/** Los días elegidos en el filtro. */
object MeetupFilterDays {
    /** Los que no han pasado; [today] y los días, en AAAA-MM-DD. */
    fun upcoming(days: Set<String>, today: String): Set<String> = days.filterTo(mutableSetOf()) { it >= today }
}

/** Coordenadas de un sitio o de quien mira. */
data class MeetupSpot(val lat: Double, val lon: Double)

/** Todas las quedadas de un mismo sitio: un solo punto en el mapa. */
data class MeetupPlace(val id: String, val name: String, val spot: MeetupSpot, val isGym: Boolean, val meetups: List<Meetup>)

/** La lista de Quedadas y sus puntos del mapa, iguales en Android y iOS. [gyms]: dónde está cada rocódromo. */
class MeetupListing(private val gyms: Map<Long, MeetupSpot>) {

    fun spotOf(m: Meetup): MeetupSpot? {
        val lat = m.schoolLat
        val lon = m.schoolLon
        return if (lat != null && lon != null) MeetupSpot(lat, lon) else m.gymId?.let { gyms[it] }
    }

    fun distanceKm(m: Meetup, from: MeetupSpot?): Double? {
        val to = spotOf(m) ?: return null
        return from?.let { Geo.haversineKm(it.lat, it.lon, to.lat, to.lon) }
    }

    /** Una quedada sin sitio conocido no se esconde por distancia, ni una sin modalidad por modalidad. */
    fun visible(all: List<Meetup>, filter: MeetupListFilter, from: MeetupSpot?): List<Meetup> = all.filter { m ->
        val max = filter.maxDistanceKm
        (filter.kind == MeetupPlaceKind.ALL || (filter.kind == MeetupPlaceKind.GYM) == m.isGymMeetup) &&
            (filter.privacy == null || m.privacy == filter.privacy) &&
            (max == null || (distanceKm(m, from) ?: 0.0) <= max) &&
            (filter.days.isEmpty() || m.days.any { it in filter.days }) &&
            (filter.discipline == null || m.discipline == null || m.discipline == "BOTH" || m.discipline == filter.discipline)
    }

    /** Un punto por sitio, en el orden de la lista. */
    fun places(meetups: List<Meetup>): List<MeetupPlace> = meetups.filter { spotOf(it) != null }.groupBy(::placeId).map { (id, list) ->
        val first = list.first()
        MeetupPlace(id, first.placeName ?: first.schoolName ?: "", spotOf(first)!!, first.isGymMeetup, list)
    }

    fun placeId(m: Meetup): String = m.gymId?.let { "gym-$it" } ?: m.schoolId
}
