package com.meteomontana.android.data.repository

import com.meteomontana.android.data.api.KtorForecastApi
import com.meteomontana.android.data.cache.TodayScoresCache
import com.meteomontana.android.data.api.dto.toDomain
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.RangeScore
import com.meteomontana.android.domain.model.SchoolRainOutlook
import com.meteomontana.android.domain.model.SchoolScore
import com.meteomontana.android.domain.repository.ForecastRepository

class KtorForecastRepository(
    private val api: KtorForecastApi,
    private val scoresCache: TodayScoresCache = TodayScoresCache(),
) : ForecastRepository {

    override suspend fun getForecast(schoolId: String): Forecast =
        api.getForecast(schoolId).toDomain()

    override suspend fun getForecastByLocation(lat: Double, lon: Double, schoolId: String?): Forecast =
        api.getForecastByLocation(lat, lon, schoolId).toDomain()

    /** Solo pide a la red las notas que faltan o caducaron (30 min); el resto sale de la caché. */
    override suspend fun getTodayScores(ids: List<String>): List<SchoolScore> {
        val cached = scoresCache.fresh(ids)
        val missing = ids.filter { it !in cached }
        if (missing.isEmpty()) return ids.mapNotNull { cached[it] }
        val fetched = inBatches(missing, TODAY_BATCH) { api.getTodayScores(it) }.map { it.toDomain() }
        scoresCache.put(fetched)
        val byId = cached + fetched.associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    override fun invalidateTodayScores() = scoresCache.clear()

    override suspend fun getRainOutlook(ids: List<String>): List<SchoolRainOutlook> =
        inBatches(ids, RAIN_BATCH) { api.getRainOutlook(it) }.map { it.toDomain() }

    override suspend fun getRangeScores(ids: List<String>, dates: List<String>): List<RangeScore> =
        inBatches(ids, RANGE_BATCH) { api.getRangeScores(it, dates) }.map { it.toDomain() }

    private companion object {
        // El servidor atiende hasta aquí en cada petición y descarta el resto sin avisar.
        const val TODAY_BATCH = 50
        const val RAIN_BATCH = 50
        const val RANGE_BATCH = 60
    }
}
