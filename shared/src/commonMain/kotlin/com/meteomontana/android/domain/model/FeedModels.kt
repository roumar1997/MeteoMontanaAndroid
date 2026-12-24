package com.meteomontana.android.domain.model

/** Autor de un post/comentario del feed Comunidad. */
data class FeedAuthor(
    val uid: String,
    val username: String?,
    val displayName: String?,
    val photoUrl: String?,
    /** Perfil público. Falso también si no se sabe: solo entonces se puede poner su nombre fuera de la app. */
    val isPublic: Boolean = false
) {
    /** «Ana», «@ana» o, si no tiene ninguno de los dos, nada. */
    val shownName: String? get() = displayName?.takeIf { it.isNotBlank() } ?: username?.takeIf { it.isNotBlank() }?.let { "@$it" }
}

/**
 * Post del feed social Comunidad. La imagen NO viaja: se compone en cliente
 * con [photoPath] (foto de la cara) + [linePath] (trazo de la vía), igual que
 * el detalle de piedra.
 */
data class FeedPost(
    val id: Long,
    /** TICK | PROJECT_DONE | NEW_BLOCK | NEW_LINE */
    val kind: String,
    val createdAt: String,
    val author: FeedAuthor,
    val schoolId: String?,
    val schoolName: String?,
    val blockId: String?,
    val blockName: String?,
    val lineId: String?,
    val lineName: String?,
    val grade: String?,
    /** "BOULDER" | "ROUTE" | null (posts anteriores al campo). */
    val discipline: String?,
    /** Tipo de roca de la escuela o null. */
    val rockType: String?,
    val photoPath: String?,
    val linePath: String?,
    val likeCount: Long,
    val likedByMe: Boolean,
    val commentCount: Long,
    val mine: Boolean,
    /** "SIT" | "STAND" | "JUMP" | "TRAV" | null (tipo de inicio de la vía, en vivo). */
    val startType: String? = null,
    /** Descripción del autor (max 500) o null. */
    val caption: String? = null,
    /** URL firmada de la foto de celebración o null. */
    val photoUrl: String? = null,
    /** Solo NEW_BLOCK: vías de la cara portada (dibujarlas sobre la foto). */
    val blockLines: List<FeedLine>? = null,
    /** Vías en otras fotos de la piedra, que no caben en este trazo. */
    val otherFacesLines: Int = 0,
    /** Sector de la piedra, si tiene. */
    val sectorName: String? = null,
    /** Cómo se hizo la vía, según el diario de quien publica. */
    val onsight: Boolean = false,
    val flash: Boolean = false,
    val attempts: Int? = null
) {
    /** Alguien ha hecho una vía (y no una piedra o vía nueva del catálogo). */
    val isAscent: Boolean get() = kind == "TICK" || kind == "PROJECT_DONE"

    /** Con mi «me gusta» puesto o quitado, sin esperar al servidor. */
    fun withLike(on: Boolean): FeedPost =
        if (on == likedByMe) this else copy(likedByMe = on, likeCount = (likeCount + if (on) 1 else -1).coerceAtLeast(0))

    /** Con los «me gusta» que dice el servidor. */
    fun withLikes(mine: Boolean, count: Long): FeedPost = copy(likedByMe = mine, likeCount = count)

    fun withComments(delta: Int): FeedPost = copy(commentCount = (commentCount + delta).coerceAtLeast(0))
}

/** Vía de la cara portada de un post NEW_BLOCK. */
data class FeedLine(
    val name: String?,
    val grade: String?,
    val startType: String?,
    val linePath: String?
)

data class FeedComment(
    val id: String,
    val postId: Long,
    val uid: String?,
    val author: FeedAuthor?,
    val text: String,
    val createdAt: String,
    val mine: Boolean,
    /** Likes del comentario (V57). */
    val likeCount: Long = 0,
    val likedByMe: Boolean = false,
    /** Comentario al que responde (puede ser una respuesta); null = raíz. */
    val parentId: String? = null
) {
    fun withLike(on: Boolean): FeedComment =
        if (on == likedByMe) this else copy(likedByMe = on, likeCount = (likeCount + if (on) 1 else -1).coerceAtLeast(0))

    fun withLikes(mine: Boolean, count: Long): FeedComment = copy(likedByMe = mine, likeCount = count)
}
