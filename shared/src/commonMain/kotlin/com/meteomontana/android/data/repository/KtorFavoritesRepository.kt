package com.meteomontana.android.data.repository

import com.meteomontana.android.data.api.KtorFavoritesApi
import com.meteomontana.android.data.api.dto.FavoriteSchoolDto
import com.meteomontana.android.data.cache.ServerPageCache
import kotlinx.serialization.builtins.ListSerializer
import com.meteomontana.android.data.api.dto.toDomain
import com.meteomontana.android.domain.model.FavoriteSchool
import com.meteomontana.android.domain.model.FavoritesGrid
import com.meteomontana.android.domain.repository.FavoritesRepository

/** Las favoritas se guardan en el móvil: sin conexión, las estrellas siguen puestas. */
class KtorFavoritesRepository(
    private val api: KtorFavoritesApi,
    private val cache: ServerPageCache = ServerPageCache(null)
) : FavoritesRepository {
    private val serializer = ListSerializer(FavoriteSchoolDto.serializer())

    override suspend fun getMyFavorites(): List<FavoriteSchool> =
        cache.load(KEY, serializer) { api.getMyFavorites() }.map { it.toDomain() }

    override suspend fun getFavoritesGrid(): FavoritesGrid =
        api.getFavoritesGrid().toDomain()

    override suspend fun addFavorite(schoolId: String) {
        api.addFavorite(schoolId)
        // Con sus datos, por si lo siguiente es quedarse sin conexión.
        runCatching { getMyFavorites() }
    }

    override suspend fun removeFavorite(schoolId: String) {
        api.removeFavorite(schoolId)
        cache.get(KEY, serializer)?.let { saved -> cache.put(KEY, serializer, saved.filter { it.id != schoolId }) }
    }

    private companion object { const val KEY = "me/favorites" }
}
