package com.meteomontana.android.ui.screens.users

import com.meteomontana.android.util.toUserMessage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.FollowStatus
import com.meteomontana.android.domain.model.JournalStats
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.usecase.journal.GetUserStatsUseCase
import com.meteomontana.android.domain.usecase.social.FollowUserUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowStatusUseCase
import com.meteomontana.android.domain.usecase.social.GetPublicProfileUseCase
import com.meteomontana.android.domain.usecase.social.UnfollowUserUseCase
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
        val status: FollowStatus,
        val stats: JournalStats? = null
    ) : PublicProfileUiState
    data class Error(val message: String) : PublicProfileUiState
}

@HiltViewModel
class PublicProfileViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getPublicProfile: GetPublicProfileUseCase,
    private val getFollowStatus: GetFollowStatusUseCase,
    private val getUserStats: GetUserStatsUseCase,
    private val followUser: FollowUserUseCase,
    private val unfollowUser: UnfollowUserUseCase
) : ViewModel() {
    private val uid: String = checkNotNull(savedStateHandle["uid"])
    private val _state = MutableStateFlow<PublicProfileUiState>(PublicProfileUiState.Loading)
    val state: StateFlow<PublicProfileUiState> = _state.asStateFlow()


    init { load() }

    fun load() {
        // Si ya había un perfil en pantalla y la recarga falla, se conserva lo que había (estadísticas, seguidores) en vez de enseñarlo a medias.
        val prev = _state.value as? PublicProfileUiState.Success
        if (prev == null) _state.value = PublicProfileUiState.Loading
        viewModelScope.launch {
            _state.value = try {
                // Perfil y follow status en paralelo (ambos solo necesitan uid).
                coroutineScope {
                    val profileD = async { getPublicProfile(uid) }
                    val statusD = async {
                        runCatching { getFollowStatus(uid) }
                            .getOrDefault(prev?.status ?: FollowStatus(0, 0, false, false, false))
                    }
                    val profile = profileD.await()
                    val stats = if (profile.locked) null
                                else runCatching { getUserStats(uid) }.getOrNull() ?: prev?.stats
                    PublicProfileUiState.Success(profile, statusD.await(), stats)
                }
            } catch (t: Throwable) {
                // Si ya había un perfil en pantalla, un fallo de la recarga no lo tira: se queda lo que había.
                prev ?: PublicProfileUiState.Error(t.toUserMessage())
            }
        }
    }

    fun toggleFollow() {
        val cur = _state.value as? PublicProfileUiState.Success ?: return
        viewModelScope.launch {
            try {
                if (cur.status.iFollowThem) unfollowUser(uid) else followUser(uid)
                val newStatus = getFollowStatus(uid)
                val newProfile = runCatching { getPublicProfile(uid) }.getOrDefault(cur.profile)
                val newStats = if (newProfile.locked) null
                               else runCatching { getUserStats(uid) }.getOrNull() ?: cur.stats
                _state.value = PublicProfileUiState.Success(newProfile, newStatus, newStats)
            } catch (_: Throwable) {}
        }
    }
}
