package com.meteomontana.android.data.repository

import com.meteomontana.android.domain.util.gradeText
import com.meteomontana.android.data.api.KtorSchoolApi
import com.meteomontana.android.data.api.LineSearchHitDto
import com.meteomontana.android.data.api.dto.toDomain
import com.meteomontana.android.domain.model.LineExploreCriteria
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.SchoolCatalog
import com.meteomontana.android.domain.repository.SchoolRepository

class KtorSchoolRepository(private val api: KtorSchoolApi) : SchoolRepository {

    override suspend fun getCatalog(etag: String?): SchoolCatalog {
        val resp = api.getSchoolsCatalog(etag)
        return SchoolCatalog(
            schools = resp.schools?.map { it.toDomain() },
            etag = resp.etag
        )
    }

    override suspend fun getSchools(
        region: String?, style: String?, rockType: List<String>?,
        lat: Double?, lon: Double?, radioKm: Double?
    ): List<School> = api.getSchools(region, style, rockType, lat, lon, radioKm).map { it.toDomain() }

    override suspend fun getSchoolById(id: String): School = api.getSchoolById(id).toDomain()

    override suspend fun searchSchools(query: String, limit: Int): List<School> =
        api.searchSchools(query, limit).map { it.toDomain() }

    override suspend fun searchLines(query: String): List<LineSearchHit> =
        api.searchLines(query).map { it.toDomain() }

    override suspend fun exploreLines(criteria: LineExploreCriteria): List<LineSearchHit> =
        api.exploreLines(criteria).map { it.toDomain() }

    override suspend fun confirmProcessionary(schoolId: String) = api.confirmProcessionary(schoolId)

    override suspend fun retractProcessionary(schoolId: String) = api.retractProcessionary(schoolId)

    override suspend fun reportProcessionaryActiveNow(schoolId: String) = api.reportProcessionaryActiveNow(schoolId)

    override suspend fun clearProcessionaryActiveNow(schoolId: String) = api.clearProcessionaryActiveNow(schoolId)
}

private fun LineSearchHitDto.toDomain() = LineSearchHit(
    schoolId = schoolId, schoolName = schoolName, blockId = blockId, blockName = blockName,
    lineId = lineId, lineName = lineName, grade = gradeText(grade), sectorName = sectorName,
    photoPath = photoPath, linePath = linePath, startType = startType,
    lat = lat, lon = lon, orientation = orientation, discipline = discipline,
    rating = rating, ratingCount = ratingCount, repetitions = repetitions,
    repetitionsTall = repetitionsTall, repetitionsShort = repetitionsShort,
    betaVideos = betaVideos.orEmpty().filter { it.url.isNotBlank() }.map {
        com.meteomontana.android.domain.model.BetaVideo(it.url, it.height)
    },
    sectorBlockId = sectorBlockId, restrictionLevel = restrictionLevel
)
