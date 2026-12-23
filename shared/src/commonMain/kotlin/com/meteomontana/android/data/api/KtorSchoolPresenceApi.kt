package com.meteomontana.android.data.api

import com.meteomontana.android.data.api.dto.PlaceNowDto
import com.meteomontana.android.data.api.dto.SchoolPresenceDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post

class KtorSchoolPresenceApi(private val client: HttpClient) {

    @Throws(Exception::class)
    suspend fun getActivePresence(schoolId: String): List<SchoolPresenceDto> =
        client.get("schools/$schoolId/presence").body()

    @Throws(Exception::class)
    suspend fun markPresence(schoolId: String, lat: Double? = null, lon: Double? = null): SchoolPresenceDto =
        client.post("schools/$schoolId/presence") { parameter("lat", lat); parameter("lon", lon) }.body()

    /** Escuelas y rocódromos con gente cerca, más las favoritas. */
    @Throws(Exception::class)
    suspend fun placesWithPeople(lat: Double?, lon: Double?, radiusKm: Int): List<PlaceNowDto> =
        client.get("presence/nearby") { parameter("lat", lat); parameter("lon", lon); parameter("radiusKm", radiusKm) }.body()

    @Throws(Exception::class)
    suspend fun clearPresence(schoolId: String) {
        client.delete("schools/$schoolId/presence")
    }
}
