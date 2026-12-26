package com.meteomontana.android.gym

import com.meteomontana.android.data.api.KtorGymSessionApi
import com.meteomontana.android.data.repository.LocalFirstGymSessionRepository
import com.meteomontana.android.domain.model.gym.GymSummary
import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.usecase.gym.AscentOrderUseCase
import com.meteomontana.android.domain.usecase.gym.GymOrderUseCase
import com.meteomontana.android.domain.usecase.gym.HomeGymUseCase
import com.meteomontana.android.domain.usecase.gym.MyGymPreferences
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Mi rocódromo y mis órdenes: manda el servidor, y lo elegido sin conexión sube después. */
class MyGymPreferencesTest {
    private class MemStore : KeyValueStore {
        val map = HashMap<String, String>()
        override fun getString(key: String) = map[key]
        override fun putString(key: String, value: String) { map[key] = value }
    }

    private var online = true
    private val puts = mutableListOf<String>()
    private val store = MemStore()
    private val sessions = LocalFirstGymSessionRepository(KtorGymSessionApi(HttpClient(MockEngine { req ->
        if (!online) error("sin red")
        if (req.method == HttpMethod.Put) puts += req.url.encodedPath
        respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
    }) {
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        install(io.ktor.client.plugins.DefaultRequest) { headers.append(HttpHeaders.ContentType, "application/json") }
    }), store)
    private val prefs = MyGymPreferences(store, HomeGymUseCase(sessions), AscentOrderUseCase(sessions), GymOrderUseCase(sessions))

    @Test
    fun loElegidoSinConexionSubeAlVolver() = runTest {
        online = false
        assertFalse(prefs.setHomeGym(5))
        prefs.saveGymOrder("5,3")
        assertEquals(5L to "5,3", prefs.homeGymId() to prefs.gymOrder())
        online = true
        prefs.sync(GymSummary(gymOrder = "3,5"))
        assertEquals("5,3", prefs.gymOrder())
        assertEquals(2, puts.size)
        // Ya subido: ahora manda el servidor.
        prefs.sync(GymSummary(gymOrder = "3,5"))
        assertEquals("3,5", prefs.gymOrder())
    }

    @Test
    fun conConexionSeSabeQueHaLlegado() = runTest {
        assertTrue(prefs.setHomeGym(5))
        assertTrue(prefs.setHomeGym(null))
        assertEquals(null, prefs.homeGymId())
    }
}
