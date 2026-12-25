package com.meteomontana.android.domain.chat

import com.meteomontana.android.data.api.KtorChatMuteApi
import com.meteomontana.android.data.repository.KtorChatMuteRepository
import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.repository.ChatMuteRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Un chat silenciado avisaba en iPhone con la app cerrada: el silencio tiene que acabar siempre en el servidor. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ChatMutesTest {
    private class MemStore(private val legacy: Set<String> = emptySet()) : KeyValueStore {
        val map = HashMap<String, String>()
        override fun getString(key: String) = map[key]
        override fun putString(key: String, value: String) { map[key] = value }
        override fun getStringSet(key: String) = if (key == "muted_conv_ids") legacy else emptySet()
    }

    private class Server(val account: () -> String?) : ChatMuteRepository {
        var online = true
        val byUid = HashMap<String, Set<String>>()
        var writes = 0
        var hold: CompletableDeferred<Unit>? = null

        override suspend fun mine(): Set<String> = answer { it }
        override suspend fun change(mute: Set<String>, unmute: Set<String>): Set<String> { writes++; return answer { it + mute - unmute } }

        private suspend fun answer(edit: (Set<String>) -> Set<String>): Set<String> {
            if (!online) error("sin red")
            val uid = account()!!
            val result = edit(byUid[uid].orEmpty()).also { byUid[uid] = it }
            hold?.await()
            return result
        }
    }

    private var uid: String? = "ana"
    private val server = Server { uid }
    private val store = MemStore()
    private fun TestScope.mutes(from: KeyValueStore = store) = ChatMutes(from, server, backgroundScope) { uid }

    @Test fun mutingIsImmediateAndReachesTheServer() = runTest {
        val mutes = mutes()
        mutes.set("g1", true)
        assertTrue(mutes.isMuted("g1"))
        runCurrent()
        assertEquals(setOf("g1"), server.byUid["ana"])
        mutes.set("g1", false)
        assertFalse(mutes.isMuted("g1"))
        runCurrent()
        assertEquals(emptySet(), server.byUid["ana"])
    }

    @Test fun mutedOfflineIsKeptAndSentAfterReopening() = runTest {
        server.online = false
        server.byUid["ana"] = setOf("viejo")
        mutes().apply { set("g1", true); set("viejo", false) }
        runCurrent()
        val reopened = mutes()
        assertTrue(reopened.isMuted("g1"))
        reopened.sync()
        assertTrue(reopened.isMuted("g1"))
        server.online = true
        reopened.sync()
        assertEquals(setOf("g1"), server.byUid["ana"])
        assertFalse(reopened.isMuted("viejo"))
    }

    @Test fun mutesFromOlderVersionsEndUpInTheServer() = runTest {
        server.byUid["ana"] = setOf("otro-movil")
        val mutes = mutes(MemStore(legacy = setOf("g1", "zarzalejo")))
        assertTrue(mutes.isMuted("g1"))
        mutes.sync()
        assertEquals(setOf("g1", "zarzalejo", "otro-movil"), server.byUid["ana"])
        assertTrue(mutes.isMuted("otro-movil"))
    }

    @Test fun unmutingAnOldMuteBeforeTheFirstSyncIsNotUndone() = runTest {
        server.online = false
        val mutes = mutes(MemStore(legacy = setOf("g1", "g2")))
        mutes.set("g1", false)
        runCurrent()
        server.online = true
        mutes.sync()
        assertEquals(setOf("g2"), server.byUid["ana"])
    }

    @Test fun withNothingPendingTheServerWinsAndNothingIsWritten() = runTest {
        val mutes = mutes()
        mutes.set("g1", true); runCurrent()
        server.byUid["ana"] = setOf("g2")
        val before = server.writes
        mutes.sync()
        assertEquals(setOf("g2"), mutes.observe().first())
        assertEquals(before, server.writes)
    }

    @Test fun aChangeMadeWhileSyncingIsNotLost() = runTest {
        val mutes = mutes()
        val hold = CompletableDeferred<Unit>()
        server.hold = hold
        mutes.set("g1", true); runCurrent()
        mutes.set("g1", false)
        server.hold = null
        hold.complete(Unit); runCurrent()
        assertFalse(mutes.isMuted("g1"))
        assertEquals(emptySet(), server.byUid["ana"])
    }

    @Test fun anotherAccountDoesNotInheritNorUploadThem() = runTest {
        server.online = false
        val mutes = mutes()
        mutes.set("g1", true); runCurrent()
        uid = "luis"
        assertFalse(mutes.isMuted("g1"))
        server.online = true
        mutes.sync()
        assertEquals(emptySet(), server.byUid["luis"])
        uid = "ana"
        assertTrue(mutes.isMuted("g1"))
        mutes.sync()
        assertEquals(setOf("g1"), server.byUid["ana"])
    }

    @Test fun signedOutDoesNotCallTheServer() = runTest {
        uid = null
        val mutes = mutes()
        mutes.set("g1", true); runCurrent()
        assertTrue(mutes.isMuted("g1"))
        assertEquals(0, server.writes)
    }

    @Test fun observersSeeEachChangeOnce() = runTest {
        val seen = ArrayList<Set<String>>()
        val mutes = mutes()
        backgroundScope.launch { mutes.observe().collect { seen += it } }
        runCurrent()
        mutes.set("g1", true); runCurrent()
        assertEquals(listOf(emptySet(), setOf("g1")), seen)
    }

    /** Contrato con el backend (ChatMuteWebTest): rutas, cuerpo y respuesta. */
    @Test fun theApiSpeaksLikeTheBackend() = runTest {
        val calls = ArrayList<String>()
        val client = HttpClient(MockEngine { req ->
            calls += "${req.method.value} ${req.url.encodedPath} ${req.body.toByteArray().decodeToString()}".trim()
            respond("""{"convIds":["a","b"]}""", headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }) {
            install(ContentNegotiation) { json() }
            defaultRequest { url("https://x/api/"); contentType(ContentType.Application.Json) }
        }
        val repo = KtorChatMuteRepository(KtorChatMuteApi(client))
        assertEquals(setOf("a", "b"), repo.mine())
        assertEquals(setOf("a", "b"), repo.change(setOf("a"), setOf("c")))
        assertEquals(listOf("GET /api/me/chat-mutes", """PUT /api/me/chat-mutes {"mute":["a"],"unmute":["c"]}"""), calls)
    }
}
