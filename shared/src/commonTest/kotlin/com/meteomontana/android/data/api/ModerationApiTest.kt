package com.meteomontana.android.data.api

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFails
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

    @Test fun `sin red, denunciar una quedada falla`() = runTest {
        var asked = false
        val engine = MockEngine { asked = true; throw IllegalStateException("sin red") }
        val meetups = KtorMeetupApi(buildApiHttpClient("https://x/", engine) { "tok" })
        assertFails { meetups.reportMeetup("m", com.meteomontana.android.data.api.dto.ReportRequestDto(null, "SPAM", null)) }
        assertTrue(asked)
    }
}
