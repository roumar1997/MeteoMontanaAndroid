package com.meteomontana.android.util

import com.meteomontana.android.core.ui.R
import com.meteomontana.android.domain.model.FeatureDisabledException
import com.meteomontana.android.domain.model.OfflineException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import java.io.IOException
import kotlinx.coroutines.TimeoutCancellationException

/** Lo que ha fallado, dicho para quien usa la app. El texto técnico del error (en inglés, con direcciones) no se enseña nunca. */
fun Throwable.toUserMessage(): String = (this as? FeatureDisabledException)?.message ?: AppText.get(userMessageRes())

internal fun Throwable.userMessageRes(): Int = when (this) {
    is HttpRequestTimeoutException, is ConnectTimeoutException, is SocketTimeoutException, is TimeoutCancellationException -> R.string.error_slow
    is OfflineException, is IOException -> R.string.error_offline
    is ResponseException -> when (response.status.value) {
        401 -> R.string.error_session
        403 -> R.string.error_not_allowed
        404 -> R.string.error_gone
        429 -> R.string.error_too_many
        in 500..599 -> R.string.error_server
        else -> R.string.error_unknown
    }
    else -> R.string.error_unknown
}
