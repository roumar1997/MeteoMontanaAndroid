package com.meteomontana.android.ui.screens.users

import com.meteomontana.android.data.auth.AuthManager
import com.meteomontana.android.domain.usecase.social.FollowUserUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowStatusUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowingUseCase
import com.meteomontana.android.domain.usecase.social.UnfollowUserUseCase
import com.meteomontana.android.util.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

enum class FollowMark { None, Following, Requested }

/** Qué tengo yo con cada persona de una lista. Quien no está en [marks] aún no se sabe: no se le pone botón. */
data class FollowMarks(val marks: Map<String, FollowMark> = emptyMap(), val busy: Set<String> = emptySet(), val failure: String? = null)

/** Seguir, dejar de seguir y retirar la solicitud desde una lista de gente. El botón solo cambia si el servidor lo confirma. */
class FollowActions @Inject constructor(
    private val getFollowing: GetFollowingUseCase,
    private val follow: FollowUserUseCase,
    private val unfollow: UnfollowUserUseCase,
    private val getStatus: GetFollowStatusUseCase,
    auth: AuthManager
) {
    val me: String? = auth.currentUid()
    private val _state = MutableStateFlow(FollowMarks())
    val state: StateFlow<FollowMarks> = _state.asStateFlow()

    /** A quién sigo, de una vez; null si no se ha podido saber. */
    suspend fun load(): Set<String>? {
        val following = me?.let { attempt { getFollowing(it) } }?.map { it.uid }?.toSet() ?: return null
        know(following)
        return following
    }

    fun know(following: Set<String>) = know(following.associateWith { FollowMark.Following })

    fun know(marks: Map<String, FollowMark>) = _state.update { it.copy(marks = it.marks + marks) }

    /** Al verse la fila de alguien a quien no sigo: puede que ya se lo haya pedido. */
    suspend fun check(uid: String) {
        if (uid == me || uid in _state.value.marks) return
        attempt { statusOf(uid) }?.let { mark -> _state.update { it.copy(marks = it.marks + (uid to mark)) } }
    }

    /** Seguir si no le sigo; si no, dejar de seguirle o retirar la solicitud. */
    suspend fun toggle(uid: String) {
        val before = _state.value.marks[uid] ?: return
        if (uid == me || uid in _state.value.busy) return
        _state.update { it.copy(busy = it.busy + uid, failure = null) }
        try {
            if (before == FollowMark.None) follow(uid) else unfollow(uid)
            // Si el perfil es privado, seguir se queda en solicitud: se pregunta cómo ha quedado.
            val after = if (before == FollowMark.None) attempt { statusOf(uid) } ?: FollowMark.Following else FollowMark.None
            _state.update { it.copy(marks = it.marks + (uid to after)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(failure = e.toUserMessage()) }
        } finally {
            _state.update { it.copy(busy = it.busy - uid) }
        }
    }

    fun dismissFailure() = _state.update { it.copy(failure = null) }

    private suspend fun statusOf(uid: String): FollowMark = getStatus(uid).let {
        when {
            it.iFollowThem -> FollowMark.Following
            it.requestPending -> FollowMark.Requested
            else -> FollowMark.None
        }
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
