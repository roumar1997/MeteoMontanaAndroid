package com.meteomontana.android.domain.usecase.feed

import com.meteomontana.android.domain.model.FeedComment
import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.repository.FeedRepository
import com.meteomontana.android.domain.social.FollowStore

/** Ámbitos del feed que entiende el backend. */
object FeedScope {
    const val FOLLOWING = "following"
    const val ALL = "all"
    /** Solo mis publicaciones (chip MÍAS). */
    const val MINE = "mine"
    /** Posts de un usuario concreto (perfil público); requiere uid. */
    const val USER = "user"
}

/** Tipos de post (kind) del feed. */
object FeedKind {
    const val TICK = "TICK"
    const val PROJECT_DONE = "PROJECT_DONE"
    const val NEW_BLOCK = "NEW_BLOCK"
    const val NEW_LINE = "NEW_LINE"
}

/** Página del feed; [before] = id del último post (cursor hacia lo antiguo).
 *  [uid] solo con scope=user (posts de ese usuario; vacío si es privado).
 *  Lo de seguidos dice también quién ha aceptado mi solicitud: sin apuntarlo, el Feed lo seguía escondiendo. */
class GetFeedPageUseCase(private val repo: FeedRepository, private val follows: FollowStore? = null) {
    @Throws(Exception::class)
    suspend operator fun invoke(
        scope: String,
        before: Long? = null,
        limit: Int = 20,
        uid: String? = null
    ): List<FeedPost> {
        val since = follows?.moment() ?: 0
        val page = repo.getFeed(scope, before, limit, uid)
        if (scope == FeedScope.FOLLOWING) follows?.accepted(page.mapNotNull { it.author?.uid }.toSet(), since)
        return page
    }
}

/** Cuantas publicaciones enseña un perfil (el propio si [uid] es null); sirve para la ficha «Publicaciones». */
class GetFeedPostCountUseCase(private val repo: FeedRepository, private val store: KeyValueStore? = null) {
    /** Con red, el del servidor (y se guarda). Sin red, el último que se vio; si nunca se vio, lanza (la UI enseña «—», no 0). */
    @Throws(Exception::class)
    suspend operator fun invoke(uid: String? = null): Int {
        val key = "post_count_v1:${uid ?: "me"}"
        return try {
            repo.postCount(uid).also { n -> runCatching { store?.putString(key, n.toString()) } }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { store?.getString(key) }.getOrNull()?.toIntOrNull() ?: throw e
        }
    }
}

/** Post individual (push/campanita). Lanza si no existe (404). */
class GetFeedPostUseCase(private val repo: FeedRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(postId: Long): FeedPost = repo.getPost(postId)
}

/** Publica un ascenso (TICK / PROJECT_DONE). Ids String (UUID) tal cual;
 *  [discipline] = "BOULDER" | "ROUTE" (modalidad de la piedra), opcional;
 *  [caption] = descripción del autor (opcional, max 500). */
class PublishFeedPostUseCase(private val repo: FeedRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(
        blockId: String,
        lineId: String?,
        kind: String,
        discipline: String? = null,
        caption: String? = null
    ): Long = repo.publish(blockId, lineId, kind, discipline, caption)
}

/** Sube la foto de celebración (JPEG comprimido) de un post propio.
 *  Devuelve la URL firmada de la foto (o null si el backend no la manda). */
class UploadFeedPhotoUseCase(private val repo: FeedRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(
        postId: Long,
        bytes: ByteArray,
        contentType: String = "image/jpeg"
    ): String? = repo.uploadPhoto(postId, bytes, contentType)
}

class DeleteFeedPostUseCase(private val repo: FeedRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(postId: Long) = repo.deletePost(postId)
}

/** Da like a un post; devuelve el likeCount actualizado. */
class LikeFeedPostUseCase(private val repo: FeedRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(postId: Long): Long = repo.like(postId)
}

/** Quita el like; devuelve el likeCount actualizado. */
class UnlikeFeedPostUseCase(private val repo: FeedRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(postId: Long): Long = repo.unlike(postId)
}

class GetFeedCommentsUseCase(private val repo: FeedRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(postId: Long): List<FeedComment> = repo.getComments(postId)
}

/**
 * Con mala red el comentario puede guardarse y perderse la respuesta: aquí parece que ha fallado. Al reintentar el mismo se mira
 * antes si ya está, para no ponerlo dos veces. [known]: los que ya se veían, que no cuentan (se puede repetir «jaja» a propósito).
 */
class AddFeedCommentUseCase(private val repo: FeedRepository) {
    private var unsure: Triple<Long, String, String?>? = null

    @Throws(Exception::class)
    suspend operator fun invoke(postId: Long, text: String, parentId: String?, known: Set<String>): FeedComment {
        val attempt = Triple(postId, text, parentId)
        val arrived = if (unsure == attempt) repo.getComments(postId).lastOrNull { it.mine && it.text == text && it.id !in known } else null
        unsure = attempt
        return (arrived ?: repo.addComment(postId, text, parentId)).also { unsure = null }
    }
}

/** Da like a un comentario; devuelve el likeCount actualizado. */
class LikeFeedCommentUseCase(private val repo: FeedRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(commentId: String): Long = repo.likeComment(commentId)
}

/** Quita el like a un comentario; devuelve el likeCount actualizado. */
class UnlikeFeedCommentUseCase(private val repo: FeedRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(commentId: String): Long = repo.unlikeComment(commentId)
}

class DeleteFeedCommentUseCase(private val repo: FeedRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(commentId: String) = repo.deleteComment(commentId)
}
