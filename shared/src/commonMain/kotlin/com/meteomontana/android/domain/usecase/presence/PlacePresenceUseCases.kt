package com.meteomontana.android.domain.usecase.presence

import com.meteomontana.android.domain.model.SchoolPresence
import com.meteomontana.android.domain.model.presence.PlaceNow
import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.domain.repository.PlacePresenceRepository

class GetPlacePresenceUseCase(private val repo: PlacePresenceRepository) {
    @Throws(Exception::class)
    suspend fun execute(place: PresencePlace): List<SchoolPresence> = repo.present(place)
}

class MarkPlacePresenceUseCase(private val repo: PlacePresenceRepository) {
    @Throws(Exception::class)
    suspend fun execute(place: PresencePlace, lat: Double, lon: Double): SchoolPresence = repo.mark(place, lat, lon)
}

class ClearPlacePresenceUseCase(private val repo: PlacePresenceRepository) {
    @Throws(Exception::class)
    suspend fun execute(place: PresencePlace) = repo.clear(place)
}

/** «Con gente ahora»: primero donde hay gente (lo más cercano antes) y luego las favoritas vacías. */
class GetPlacesWithPeopleUseCase(private val repo: PlacePresenceRepository) {
    @Throws(Exception::class)
    suspend fun execute(lat: Double?, lon: Double?): List<PlaceNow> =
        repo.placesWithPeople(lat, lon, RADIUS_KM).sortedWith(compareBy({ it.people == 0 }, { it.km ?: Double.MAX_VALUE }, { it.name }))

    companion object {
        const val RADIUS_KM = 50
    }
}
