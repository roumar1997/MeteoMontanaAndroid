package com.meteomontana.android.data.api

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Una denuncia que no llega no puede parecer enviada. */
class ModerationApiTest {
    private fun api(engine: MockEngine) = KtorModerationApi(buildApiHttpClient("https://x/", engine) { "tok" })
    private fun answering(status: HttpStatusCode) = MockEngine { respond("", status) }

    @Test fun `denunciar algo ya denunciado cuenta como enviado`() = runTest {
        api(answering(HttpStatusCode.Conflict)).report("NOTE", "1", "SPAM")
    }

    @Test fun `si el servidor falla, la denuncia falla`() = runTest {
        assertFails { api(answering(HttpStatusCode.InternalServerError)).report("NOTE", "1", "SPAM") }
        assertFails { api(answering(HttpStatusCode.InternalServerError)).blockUser("u") }
        assertFails { api(answering(HttpStatusCode.InternalServerError)).unblockUser("u") }
    }

    @Test fun `no saber a quien tengo bloqueado no es no tener a nadie`() = runTest {
        assertFails { api(answering(HttpStatusCode.InternalServerError)).getBlocked() }
    }

    /** El panel decía «Sin denuncias pendientes» cuando en realidad no había podido leerlas (2026-12-25). */
    @Test fun `una lista del panel que no se puede leer falla, no llega vacia`() = runTest {
        val down = api(answering(HttpStatusCode.InternalServerError))
        assertFails { down.getContentReports() }
        assertFails { down.getAdminUsers() }
        assertFails { down.getAdminActiveUsers(7) }
        assertFails { down.getAdminNotes() }
        assertFails { down.getAdminSuggestions() }
        assertFails { down.getUserModeration("u") }
    }

    @Test fun `una sancion o respuesta que no llega falla`() = runTest {
        val down = api(answering(HttpStatusCode.InternalServerError))
        assertFails { down.resolveContentReport("1", "REMOVE") }
        assertFails { down.respondToSuggestion("1", true, null) }
        assertFails { down.warnUser("u", null) }
        assertFails { down.suspendUser("u", 7) }
        assertFails { down.banUser2("u") }
        assertFails { down.unbanUser2("u") }
    }

    @Test fun `una denuncia ya resuelta por otro no es un fallo`() = runTest {
        assertNull(api(answering(HttpStatusCode.Conflict)).resolveContentReport("1", "REMOVE"))
    }

    @Test fun `sin red, denunciar una quedada falla`() = runTest {
        var asked = false
        val engine = MockEngine { asked = true; throw IllegalStateException("sin red") }
        val meetups = KtorMeetupApi(buildApiHttpClient("https://x/", engine) { "tok" })
        assertFails { meetups.reportMeetup("m", com.meteomontana.android.data.api.dto.ReportRequestDto(null, "SPAM", null)) }
        assertTrue(asked)
    }
}
