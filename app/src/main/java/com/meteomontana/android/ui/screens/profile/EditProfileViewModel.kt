package com.meteomontana.android.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.data.api.dto.UpdateProfileRequest
import com.meteomontana.android.domain.model.PrivateProfile
import com.meteomontana.android.domain.usecase.profile.GetMyProfileUseCase
import com.meteomontana.android.domain.usecase.profile.UpdateMyProfileUseCase
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Privado: solo sirve para las quedadas de mujeres y no binarias. */
enum class Gender { WOMAN, MAN, OTHER, UNSPECIFIED }

data class ProfileForm(
    val name: String = "",
    val username: String = "",
    val bio: String = "",
    val isPrivate: Boolean = false,
    val gender: Gender = Gender.UNSPECIFIED
) {
    fun request() = UpdateProfileRequest(
        username = username.takeIf { it.isNotBlank() }, displayName = name.trim().takeIf { it.isNotBlank() },
        // Vacía también se manda: es como se borra.
        bio = bio.trim(), isPublic = !isPrivate, gender = gender.name
    )

    companion object {
        const val MAX_BIO = 150

        fun of(p: PrivateProfile) = ProfileForm(
            p.displayName.orEmpty(), p.username.orEmpty(), p.bio.orEmpty(), !p.isPublic,
            Gender.entries.firstOrNull { it.name == p.gender } ?: Gender.UNSPECIFIED
        )

        /** Los usuarios van en minúsculas y sin espacios. */
        fun cleanUsername(typed: String) = typed.lowercase().replace(' ', '_')
    }
}

data class EditProfileState(
    val loading: Boolean = true,
    /** No se ha podido traer el perfil. */
    val error: String? = null,
    val profile: PrivateProfile? = null,
    val form: ProfileForm = ProfileForm(),
    val saving: Boolean = false,
    val saved: Boolean = false,
    /** No se ha podido guardar: lo escrito sigue ahí. */
    val failure: String? = null
)

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    private val getMyProfile: GetMyProfileUseCase,
    private val updateMyProfile: UpdateMyProfileUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(EditProfileState())
    val state: StateFlow<EditProfileState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val profile = getMyProfile()
                _state.update { it.copy(loading = false, profile = profile, form = ProfileForm.of(profile)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.toUserMessage()) }
            }
        }
    }

    fun edit(change: ProfileForm.() -> ProfileForm) = _state.update { it.copy(form = it.form.change()) }

    fun save() {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, failure = null) }
        viewModelScope.launch {
            try {
                updateMyProfile(_state.value.form.request())
                _state.update { it.copy(saving = false, saved = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, failure = e.toUserMessage()) }
            }
        }
    }

    /** La foto se guarda aparte: solo se vuelve a leer su dirección, sin tocar lo que se esté escribiendo. */
    fun photoChanged() {
        viewModelScope.launch {
            try {
                val profile = getMyProfile()
                _state.update { it.copy(profile = profile) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // La foto ya está subida; al volver a entrar se verá.
            }
        }
    }

    fun dismissFailure() = _state.update { it.copy(failure = null) }
}
