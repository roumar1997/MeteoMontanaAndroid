package com.meteomontana.android.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.data.auth.AuthManager
import com.meteomontana.android.data.local.ProfileCache
import com.meteomontana.android.domain.model.PrivateProfile
import com.meteomontana.android.domain.usecase.profile.DeleteMyAccountUseCase
import com.meteomontana.android.domain.usecase.profile.GetMyProfileUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccountState(
    val uid: String? = null,
    val name: String = "",
    val handle: String? = null,
    val photoUrl: String? = null,
    /** Perfil privado: tiene solicitudes que aceptar. */
    val isPrivate: Boolean = false,
    val deleting: Boolean = false,
    val deleteFailed: Boolean = false
)

/** La cuenta desde Ajustes: salir y borrarla. */
@HiltViewModel
class AccountViewModel @Inject constructor(
    private val getMyProfile: GetMyProfileUseCase,
    private val profileCache: ProfileCache,
    private val deleteMyAccount: DeleteMyAccountUseCase,
    private val authManager: AuthManager
) : ViewModel() {
    private val _state = MutableStateFlow(AccountState().of(runCatching { profileCache.load() }.getOrNull()?.profile?.takeIf { it.uid == authManager.currentUid() }))
    val state: StateFlow<AccountState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val profile = getMyProfile()
                _state.update { it.of(profile) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Sin conexión vale lo último que se sabía.
            }
        }
    }

    fun signOut() { viewModelScope.launch { authManager.signOut() } }

    /** Solo se sale si de verdad se ha borrado: antes un fallo cerraba la sesión y parecía que la cuenta ya no estaba. */
    fun deleteAccount() {
        if (_state.value.deleting) return
        _state.update { it.copy(deleting = true, deleteFailed = false) }
        viewModelScope.launch {
            try {
                deleteMyAccount()
                authManager.signOut()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(deleteFailed = true) }
            } finally {
                _state.update { it.copy(deleting = false) }
            }
        }
    }

    private fun AccountState.of(p: PrivateProfile?): AccountState =
        if (p == null) this else copy(uid = p.uid, name = p.displayName ?: p.username.orEmpty(), handle = p.username, photoUrl = p.photoUrl, isPrivate = !p.isPublic)

    fun dismissFailure() = _state.update { it.copy(deleteFailed = false) }
}
