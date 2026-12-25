package com.meteomontana.android.domain.model

data class PrivateProfile(
    val uid: String,
    val email: String?,
    val username: String?,
    val displayName: String?,
    val photoUrl: String?,
    val bio: String?,
    val topGrade: String?,
    val isPublic: Boolean,
    val isAdmin: Boolean,
    val isPremium: Boolean,
    val gender: String? = null,  // WOMAN | MAN | OTHER | UNSPECIFIED — privado, nunca en perfiles públicos
    // Material propio: JSON {"cuerda":true,"grigri":false,"cintas":12,"crashpads":2} | null.
    // Privado — se usa para autorrellenar el material al unirte a una quedada.
    val gearJson: String? = null
)

data class PublicProfile(
    val uid: String,
    val username: String?,
    val displayName: String?,
    val photoUrl: String?,
    val bio: String?,
    val topGrade: String?,
    val locked: Boolean = false,
    val isPublic: Boolean = false
)

/** Fila del ranking de mayores contribuidores (pantalla Comunidad). */
data class TopContributor(
    val uid: String,
    val username: String?,
    val displayName: String?,
    val photoUrl: String?,
    val approvedCount: Long
)

data class FollowStatus(
    val followers: Long,
    val following: Long,
    val iFollowThem: Boolean,
    val theyFollowMe: Boolean,
    val requestPending: Boolean = false
)

data class Notification(
    val id: String,
    val type: String,
    val title: String,
    val body: String?,
    val targetType: String?,
    val targetId: String?,
    val readAt: String?,
    val createdAt: String,
    /** Quien provoca el aviso (null en avisos antiguos o del equipo). */
    val actorUid: String? = null,
    val actorName: String? = null,
    val actorPhotoUrl: String? = null,
    /** Miniatura del ascenso/publicacion al que se refiere (me gusta, comentarios). */
    val thumbUrl: String? = null,
    /** Nombre de la via/piedra/quedada del aviso. */
    val subject: String? = null,
    val iFollowActor: Boolean = false,
    val followRequested: Boolean = false,
    /** Frase del post del aviso («tu vía «X» (6a) en …»); null con servidores viejos. */
    val postPhrase: String? = null
) {
    fun read(at: String): Notification = copy(readAt = at)
}

data class Inbox(val unreadCount: Long, val items: List<Notification>)
