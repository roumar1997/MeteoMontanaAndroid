package com.meteomontana.android.ui.screens.profile

import com.meteomontana.android.domain.usecase.journal.ProfileJournalState
import com.meteomontana.android.domain.model.JournalStats
import com.meteomontana.android.domain.model.UserRewards
import com.meteomontana.android.domain.model.gym.GymBreakdown

/** De quién es el perfil que se ve. */
data class ProfilePerson(
    val uid: String,
    val own: Boolean,
    val name: String,
    val handle: String,
    val photoUrl: String?,
    /** null = todavía no se sabe: se enseña «—», nunca un cero inventado. */
    val following: Long? = null,
    val followers: Long? = null,
    val premium: Boolean = false,
    val followsMe: Boolean = false,
    /** Privado y no me ha aceptado: solo se ve la cabecera. */
    val locked: Boolean = false,
    /** Le tengo bloqueado. */
    val blocked: Boolean = false,
    /** Sin conexión no se puede cambiar la foto. */
    val offline: Boolean = false
) {
    /** Como lo piden las pantallas del diario: null = lo mío. */
    val uidOrNull: String? get() = uid.takeUnless { own }
}

/** Todo lo que pinta el perfil, propio o de otra persona. */
data class ProfilePageModel(
    val person: ProfilePerson,
    /** Los del servidor, para pintar algo mientras llega el diario. */
    private val savedStats: JournalStats?,
    val journal: ProfileJournalState,
    val gym: ProfileClimbState,
    val posts: Int?,
    /** Su título, si escala vías o bloque y su logro; null = aún no se sabe. */
    val rewards: UserRewards?,
    /** Los rocódromos se pueden apagar desde el servidor. */
    val gymsOn: Boolean
) {
    val stats: JournalStats? = journal.stats ?: savedStats
    val boards: Int? = if (gym.summaryKnown) GymBreakdown.boardCount(gym.summary.items) else null
}
