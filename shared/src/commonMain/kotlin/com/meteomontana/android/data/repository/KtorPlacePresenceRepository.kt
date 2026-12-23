package com.meteomontana.android.data.repository

import com.meteomontana.android.data.api.KtorGymPresenceApi
import com.meteomontana.android.data.api.KtorSchoolPresenceApi
import com.meteomontana.android.data.api.dto.toDomain
import com.meteomontana.android.domain.model.SchoolPresence
import com.meteomontana.android.domain.model.presence.PlaceNow
import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.domain.model.presence.TooFarFromPlaceException
import com.meteomontana.android.domain.repository.PlacePresenceRepository
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpStatusCode

class KtorPlacePresenceRepository(
    private val schools: KtorSchoolPresenceApi,
    private val gyms: KtorGymPresenceApi,
) : PlacePresenceRepository {

    override suspend fun present(place: PresencePlace): List<SchoolPresence> = when (place) {
        is PresencePlace.School -> schools.getActivePresence(place.id)
        is PresencePlace.Gym -> gyms.getActivePresence(place.id)
    }.map { it.toDomain() }

    override suspend fun mark(place: PresencePlace, lat: Double, lon: Double): SchoolPresence = try {
        when (place) {
            is PresencePlace.School -> schools.markPresence(place.id, lat, lon)
            is PresencePlace.Gym -> gyms.markPresence(place.id, lat, lon)
        }.toDomain()
    } catch (e: ClientRequestException) {
        throw if (e.response.status == HttpStatusCode.Forbidden) TooFarFromPlaceException(place) else e
    }

    override suspend fun clear(place: PresencePlace) = when (place) {
        is PresencePlace.School -> schools.clearPresence(place.id)
        is PresencePlace.Gym -> gyms.clearPresence(place.id)
    }

    override suspend fun placesWithPeople(lat: Double?, lon: Double?, radiusKm: Int): List<PlaceNow> =
        schools.placesWithPeople(lat, lon, radiusKm).mapNotNull { it.toDomain() }
}
