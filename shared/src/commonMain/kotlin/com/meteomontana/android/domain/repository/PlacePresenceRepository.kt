package com.meteomontana.android.domain.repository

import com.meteomontana.android.domain.model.SchoolPresence
import com.meteomontana.android.domain.model.presence.PlaceNow
import com.meteomontana.android.domain.model.presence.PresencePlace

/** Quién está en un sitio (escuela o rocódromo) y qué sitios tienen gente. Siempre en vivo: sin caché. */
interface PlacePresenceRepository {
    suspend fun present(place: PresencePlace): List<SchoolPresence>

    /** @throws com.meteomontana.android.domain.model.presence.TooFarFromPlaceException si [lat]/[lon] caen fuera de su radio. */
    suspend fun mark(place: PresencePlace, lat: Double, lon: Double): SchoolPresence
    suspend fun clear(place: PresencePlace)

    /** Con gente a menos de [radiusKm], más las favoritas. Sin posición, solo las favoritas. */
    suspend fun placesWithPeople(lat: Double?, lon: Double?, radiusKm: Int): List<PlaceNow>
}
