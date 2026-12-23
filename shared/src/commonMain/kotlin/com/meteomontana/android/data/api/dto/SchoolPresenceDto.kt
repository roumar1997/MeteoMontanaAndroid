package com.meteomontana.android.data.api.dto

import com.meteomontana.android.domain.model.SchoolPresence
import com.meteomontana.android.domain.model.presence.PlaceNow
import com.meteomontana.android.domain.model.presence.PresencePlace
import kotlinx.serialization.Serializable

@Serializable
data class SchoolPresenceDto(
    val uid: String,
    val username: String? = null,
    val displayName: String? = null,
    val photoUrl: String? = null,
    val expiresAt: Long
)

fun SchoolPresenceDto.toDomain() = SchoolPresence(
    uid = uid,
    username = username,
    displayName = displayName,
    photoUrl = photoUrl,
    expiresAt = expiresAt
)

@Serializable
data class PlaceNowDto(
    val kind: String,
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val people: Int = 0,
    val km: Double? = null,
    val favorite: Boolean = false
)

/** null si es de un tipo que esta versión no conoce. */
fun PlaceNowDto.toDomain(): PlaceNow? {
    val place = when (kind.uppercase()) {
        "SCHOOL" -> PresencePlace.School(id)
        "GYM" -> id.toLongOrNull()?.let { PresencePlace.Gym(it) }
        else -> null
    } ?: return null
    return PlaceNow(place, name, lat, lon, people, km, favorite)
}
