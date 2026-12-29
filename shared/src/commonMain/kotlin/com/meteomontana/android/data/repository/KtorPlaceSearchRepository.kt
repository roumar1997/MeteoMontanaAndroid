package com.meteomontana.android.data.repository

import com.meteomontana.android.data.api.KtorGeoApi
import com.meteomontana.android.domain.model.FoundPlace
import com.meteomontana.android.domain.repository.PlaceSearchRepository

class KtorPlaceSearchRepository(private val api: KtorGeoApi) : PlaceSearchRepository {
    @Throws(Exception::class)
    override suspend fun search(query: String): List<FoundPlace> = api.places(query).map { FoundPlace(it.name, it.lat, it.lon) }
}
