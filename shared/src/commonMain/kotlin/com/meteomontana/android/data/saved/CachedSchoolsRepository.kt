package com.meteomontana.android.data.saved

import com.meteomontana.android.domain.model.School
import com.meteomontana.db.CachedSchool
import com.meteomontana.db.MeteoMontanaDb
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Caché local del catálogo completo de escuelas (stale-while-revalidate):
 * la lista se pinta desde aquí al instante y se refresca desde red después.
 */
class CachedSchoolsRepository(
    private val db: MeteoMontanaDb,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) :
    com.meteomontana.android.domain.repository.SchoolCatalogCache {
    private val q get() = db.schemaQueries

    @Throws(Exception::class)
    override suspend fun load(): List<School> = withContext(dispatcher) {
        q.cachedSchoolsAll().executeAsList().map { it.toSchool() }
    }

    @Throws(Exception::class)
    suspend fun replaceAll(schools: List<School>) = withContext(dispatcher) {
        q.transaction {
            q.cachedSchoolsDeleteAll()
            schools.forEach {
                q.cachedSchoolInsert(
                    id = it.id, name = it.name, location = it.location,
                    region = it.region, style = it.style, rockType = it.rockType,
                    lat = it.lat, lon = it.lon, source = it.source, country = it.country,
                    hasKnownProcessionary = it.hasKnownProcessionary.asLong(),
                    processionaryAlertActive = it.processionaryAlertActive.asLong(),
                    processionaryActiveNowSet = it.processionaryActiveNowSet.asLong()
                )
            }
        }
    }
}

private fun Boolean.asLong() = if (this) 1L else 0L

/** La escuela guardada, entera. */
fun CachedSchool.toSchool() = School(
    id = id, name = name, location = location, region = region, style = style, rockType = rockType,
    lat = lat, lon = lon, source = source, country = country,
    hasKnownProcessionary = hasKnownProcessionary != 0L,
    processionaryAlertActive = processionaryAlertActive != 0L,
    processionaryActiveNowSet = processionaryActiveNowSet != 0L
)
