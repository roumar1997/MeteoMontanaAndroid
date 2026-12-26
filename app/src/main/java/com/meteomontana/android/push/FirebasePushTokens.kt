package com.meteomontana.android.push

import com.google.firebase.messaging.FirebaseMessaging
import com.meteomontana.android.data.push.PushTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** [PushTokens] de Firebase. Al volver a entrar, Firebase da una dirección nueva y se manda con la cuenta que entra. */
class FirebasePushTokens @Inject constructor() : PushTokens {
    override suspend fun forget() {
        try {
            withTimeoutOrNull(WAIT_MS) { FirebaseMessaging.getInstance().deleteToken().await() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sin conexión: se sale igual.
        }
    }

    private companion object { const val WAIT_MS = 2_500L }
}
