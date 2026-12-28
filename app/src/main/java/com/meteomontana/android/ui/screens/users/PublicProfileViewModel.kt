package com.meteomontana.android.ui.screens.users

import com.meteomontana.android.domain.social.FollowMark
import com.meteomontana.android.domain.social.FollowStore
import com.meteomontana.android.util.toUserMessage
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import com.meteomontana.android.data.auth.AuthManager
import com.meteomontana.android.domain.model.FollowStatus
import com.meteomontana.android.domain.model.JournalStats
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.usecase.journal.GetUserStatsUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowStatusUseCase
import com.meteomontana.android.domain.usecase.social.GetPublicProfileUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

// Estado y ViewModel del perfil público (separados de la pantalla).

sealed interface PublicProfileUiState {
    data object Loading : PublicProfileUiState
    data class Success(
        val profile: PublicProfile,
        /** null = no se sabe (no ha llegado): se dice «—», no cero seguidores. */
        val status: FollowStatus?,
        val stats: JournalStats? = null,
        /** Soy yo, visto como me ven los demás. */
        val me: Boolean = false
    ) : PublicProfileUiState
    data class Error(val message: String) : PublicProfileUiState
}

@HiltViewModel
class PublicProfileViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getPublicProfile: GetPublicProfileUseCase,
    private val getFollowStatus: GetFollowStatusUseCase,
    private val getUserStats: GetUserStatsUseCase,
    private val follows: FollowStore,
    private val auth: AuthManager
) : ViewModel() {
    private val uid: String = checkNotNull(savedStateHandle["uid"])
    private val _state = MutableStateFlow<PublicProfileUiState>(PublicProfileUiState.Loading)
    val state: StateFlow<PublicProfileUiState> = _state.asStateFlow()

    /** Seguir o dejar de seguir no ha llegado al servidor. */
    private val _actionFailed = MutableStateFlow(false)
    val actionFailed: StateFlow<Boolean> = _actionFailed.asStateFlow()
    private var following: Job? = null

    init { load() }

    fun dismissFailure() { _actionFailed.value = false }

    /** Refresca sin vaciar: si falla, se queda lo que había. */
    fun load(): Job {
        if (_state.value is PublicProfileUiState.Error) _state.value = PublicProfileUiState.Loading
        return viewModelScope.launch {
            val before = _state.value as? PublicProfileUiState.Success
            try {
                _state.value = fetch(before)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (before == null) _state.value = PublicProfileUiState.Error(e.toUserMessage())
            }
        }
    }

    private suspend fun fetch(before: PublicProfileUiState.Success?): PublicProfileUiState.Success = coroutineScope {
        val since = follows.moment()
        val profileD = async { getPublicProfile(uid) }
        val statusD = async { attempt { getFollowStatus(uid) } }
        val profile = profileD.await()
        val stats = if (profile.locked) null else attempt { getUserStats(uid) } ?: before?.stats
        val status = statusD.await()?.also { follows.know(profile.uid, it, since) }
        PublicProfileUiState.Success(profile, status ?: before?.status, stats, me = profile.uid == auth.currentUid())
    }

    /** Seguir, dejar de seguir o retirar la solicitud, según lo que haya. */
    fun toggleFollow() {
        val cur = _state.value as? PublicProfileUiState.Success ?: return
        val status = cur.status ?: return
        if (following?.isActive == true) return
        following = viewModelScope.launch {
            try {
                // Lo que dice el botón que se ha tocado, y con el uid de verdad: «uid» puede ser su usuario (menciones).
                follows.know(cur.profile.uid, status, Long.MAX_VALUE)
                _state.value = cur.copy(status = FollowMark.afterTap(status, cur.profile.isPublic))
                follows.toggle(cur.profile.uid)
                // Ya está hecho: que no se pueda releer el perfil no es que haya fallado.
                attempt { fetch(cur) }?.let { _state.value = it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.value = cur
                _actionFailed.value = true
            }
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
