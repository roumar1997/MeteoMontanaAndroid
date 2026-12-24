package com.meteomontana.android.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.data.auth.AuthManager
import com.meteomontana.android.data.local.ProfileCache
import com.meteomontana.android.domain.model.JournalStats
import com.meteomontana.android.domain.model.PrivateProfile
import com.meteomontana.android.domain.usecase.journal.GetMyJournalStatsUseCase
import com.meteomontana.android.domain.usecase.profile.GetMyProfileUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowStatusUseCase
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ProfileUiState {
    data object Loading : ProfileUiState
    data class Success(
        val profile: PrivateProfile,
        /** null = todavía no se sabe. */
        val stats: JournalStats?,
        val followers: Long? = null,
        val following: Long? = null,
        /** No hay conexión: lo que se ve es la última copia guardada. */
        val offline: Boolean = false
    ) : ProfileUiState
    data class Error(val message: String) : ProfileUiState
}

/** Mi perfil: quién soy, mis números y a quién sigo. Primero lo último guardado y, en cuanto llega, lo de ahora. */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val getMyProfile: GetMyProfileUseCase,
    private val getMyJournalStats: GetMyJournalStatsUseCase,
    private val getFollowStatus: GetFollowStatusUseCase,
    private val profileCache: ProfileCache,
    private val authManager: AuthManager
) : ViewModel() {

    private val _uiState = MutableStateFlow<ProfileUiState>(ProfileUiState.Loading)
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()
    private var job: Job? = null

    init { load() }

    /** Refresca sin vaciar lo que se ve. Termina cuando ha llegado todo (o ha fallado). */
    fun load(): Job {
        if (_uiState.value !is ProfileUiState.Success) saved()?.let { _uiState.value = it }
        job?.cancel()
        return viewModelScope.launch {
            try {
                _uiState.value = fetch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = (_uiState.value as? ProfileUiState.Success)?.copy(offline = true) ?: minimal() ?: ProfileUiState.Error(e.toUserMessage())
            }
        }.also { job = it }
    }

    private suspend fun fetch(): ProfileUiState.Success = coroutineScope {
        val profileD = async { getMyProfile() }
        val statsD = async { getMyJournalStats() }
        val profile = profileD.await()
        val stats = statsD.await()
        // Si los seguidores no llegan, se conservan los de antes y no se guardan ceros inventados.
        val follow = try { getFollowStatus(profile.uid) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        if (follow != null) runCatching { profileCache.save(profile, stats, follow.followers, follow.following) }
        val before = _uiState.value as? ProfileUiState.Success
        ProfileUiState.Success(withPhoto(profile), stats, follow?.followers ?: before?.followers, follow?.following ?: before?.following)
    }

    private fun saved(): ProfileUiState.Success? = runCatching { profileCache.load() }.getOrNull()
        ?.takeIf { it.profile.uid == authManager.currentUid() }
        ?.let { ProfileUiState.Success(withPhoto(it.profile), it.stats, it.followers, it.following) }

    /** Sin conexión y sin nada guardado: lo que se sabe de la cuenta con la que se ha entrado. */
    private fun minimal(): ProfileUiState.Success? = authManager.currentUid()?.let { uid ->
        ProfileUiState.Success(
            PrivateProfile(
                uid = uid, email = authManager.currentEmail(), username = null, displayName = authManager.currentDisplayName(),
                photoUrl = authManager.currentPhotoUrl(), bio = null, topGrade = null, isPublic = true, isAdmin = false, isPremium = false
            ), stats = null, offline = true
        )
    }

    /** Sin foto propia, la de la cuenta de Google. */
    private fun withPhoto(p: PrivateProfile): PrivateProfile = if (p.photoUrl.isNullOrBlank()) p.copy(photoUrl = authManager.currentPhotoUrl()) else p
}
