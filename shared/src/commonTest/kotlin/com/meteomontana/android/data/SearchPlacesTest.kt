package com.meteomontana.android.data

import com.meteomontana.android.data.api.KtorGeoApi
import com.meteomontana.android.data.api.buildApiHttpClient
import com.meteomontana.android.data.repository.KtorPlaceSearchRepository
import com.meteomontana.android.domain.usecase.geo.SearchPlacesUseCase
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchPlacesTest {
    private val asked = mutableListOf<String>()

    private fun search(json: String): SearchPlacesUseCase {
        val engine = MockEngine { request ->
            asked += request.url.encodedPath.substringAfterLast('/') + "?" + request.url.parameters["q"]
            respond(json, headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
        }
        return SearchPlacesUseCase(KtorPlaceSearchRepository(KtorGeoApi(buildApiHttpClient("https://x/", engine) { null })))
    }

    @Test
    fun `pregunta al servidor y quita el codigo postal y los repetidos`() = runTest {
        val found = search(
            """[{"name":"La Pedriza, Manzanares el Real, 28410, España","lat":40.7,"lon":-3.8},
               {"name":"La Pedriza, Manzanares el Real, España","lat":40.8,"lon":-3.9},
               {"name":"La Pedriza, Soria, España","lat":41.6,"lon":-1.9,"nuevo":1}]"""
        )("  La Pedriza ")
        assertEquals(listOf("geocode?La Pedriza"), asked)
        assertEquals(listOf("La Pedriza, Manzanares el Real, España", "La Pedriza, Soria, España"), found.map { it.name })
        assertEquals(40.7, found.first().lat)
    }

    @Test
    fun `sin escribir nada no se pregunta`() = runTest {
        assertTrue(search("[]")("   ").isEmpty())
        assertTrue(asked.isEmpty())
    }
}
