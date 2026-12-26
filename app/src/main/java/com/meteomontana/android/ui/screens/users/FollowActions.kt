package com.meteomontana.android.ui.screens.users

import com.meteomontana.android.domain.social.FollowMarks
import com.meteomontana.android.domain.social.FollowStore
import com.meteomontana.android.util.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Seguir, dejar de seguir y retirar la solicitud desde una lista de gente. Las marcas son las de toda la app ([FollowStore]). */
class FollowActions @Inject constructor(val store: FollowStore) {
    val me: String? = store.me
    val marks: Flow<FollowMarks> = store.observe()
    val current: FollowMarks get() = store.current

    /** Por qué no se ha podido. */
    private val _failure = MutableStateFlow<String?>(null)
    val failure: StateFlow<String?> = _failure.asStateFlow()

    suspend fun toggle(uid: String) {
        _failure.value = null
        try {
            store.toggle(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _failure.value = e.toUserMessage()
        }
    }

    fun dismissFailure() { _failure.value = null }
}
