package com.meteomontana.android.domain.repository

import com.meteomontana.android.domain.model.FoundPlace

/** Pueblos, sierras y parajes por su nombre. */
interface PlaceSearchRepository {
    @Throws(Exception::class)
    suspend fun search(query: String): List<FoundPlace>
}
