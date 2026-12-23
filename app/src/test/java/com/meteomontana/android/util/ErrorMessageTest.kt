package com.meteomontana.android.util

import com.meteomontana.android.EsTextSource
import com.meteomontana.android.core.ui.R
import com.meteomontana.android.domain.model.OfflineException
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Test

class ErrorMessageTest {
    init { EsTextSource.install() }

    @Test fun sin_red_se_dice_que_no_hay_conexion() {
        assertEquals(R.string.error_offline, UnknownHostException("api.climbingteams.com").userMessageOf())
        assertEquals(R.string.error_offline, OfflineException().userMessageOf())
    }

    @Test fun un_servidor_lento_no_es_falta_de_conexion() =
        assertEquals(R.string.error_slow, HttpRequestTimeoutException("https://api/x", 1000).userMessageOf())

    @Test fun el_texto_tecnico_no_se_ensena() =
        assertEquals(AppText.get(R.string.error_unknown), IllegalStateException("Backend tardó >15s en /me").toUserMessage())

    private fun Throwable.userMessageOf(): Int = listOf(R.string.error_offline, R.string.error_slow, R.string.error_unknown).first { AppText.get(it) == toUserMessage() }
}
