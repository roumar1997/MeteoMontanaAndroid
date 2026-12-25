package com.meteomontana.android.domain.model

/**
 * Recompensas de una persona: nivel por aportaciones aprobadas (0, 1, 5 … 50), siguiente nivel, el título que enseña
 * (el de un nivel desbloqueado), si escala sobre todo vías o bloque e insignias ("COLLABORATOR", "TRUSTED").
 */
data class UserRewards(
    val uid: String,
    val approved: Int,
    val level: Int,
    val nextLevel: Int?,
    val titleLevel: Int,
    val climberType: String?,
    val badges: List<String>,
    /** Id del logro que enseña bajo su nombre (uno de los desbloqueados), o null. */
    val featuredAchievement: String? = null,
    /** La persona no quiere enseñar ningún título. */
    val titleHidden: Boolean = false,
    /** Título especial que le ha puesto un admin (se enseña en vez del de su nivel) y su color «#RRGGBB». */
    val specialTitle: String? = null,
    val specialColor: String? = null,
    /** Efecto animado alrededor de la foto que pone un admin: «FAIRIES», «DRAGONS» o null. */
    val titleEffect: String? = null,
) {
    /** Niveles cuyo título ya puede elegir (de menor a mayor). */
    val unlockedLevels: List<Int> get() = LEVELS.filter { it <= level }

    companion object {
        val LEVELS = listOf(0, 1, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50)
        val CLIMBER_TYPES = listOf("ROUTES", "BOULDER", "BOTH")
    }
}

/**
 * Lo justo para pintar a una persona en cualquier lista: si es admin (verificado junto al nombre) y su título (la
 * aureola alrededor de la foto). titleHidden = no quiere título (sin aureola); specialTitle/specialColor = el especial.
 */
data class UserBadge(
    val uid: String,
    val verified: Boolean,
    val titleLevel: Int,
    val titleHidden: Boolean = false,
    val specialTitle: String? = null,
    val specialColor: String? = null,
    /** «FAIRIES», «DRAGONS» o null: hadas o dragones alrededor de la foto (animados en su perfil, quietos en el resto). */
    val titleEffect: String? = null,
    /** Su foto, para quien solo sabe de quién es (los comentarios de una línea). */
    val photoUrl: String? = null,
)

/** Efectos animados que un admin puede poner alrededor de la foto (Álvaro, 2026-10-19). */
object TitleEffects {
    const val FAIRIES = "FAIRIES"
    const val DRAGONS = "DRAGONS"
}
