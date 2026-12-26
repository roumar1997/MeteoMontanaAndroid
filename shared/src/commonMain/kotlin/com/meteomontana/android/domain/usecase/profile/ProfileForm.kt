package com.meteomontana.android.domain.usecase.profile

import kotlinx.serialization.Serializable
import com.meteomontana.android.data.api.dto.UpdateProfileRequest
import com.meteomontana.android.domain.model.PrivateProfile

/** Privado: solo sirve para las quedadas de mujeres y no binarias. */
enum class Gender { WOMAN, MAN, OTHER, UNSPECIFIED }

/** Lo que se puede cambiar de mi perfil, igual en las dos apps. */
@Serializable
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
