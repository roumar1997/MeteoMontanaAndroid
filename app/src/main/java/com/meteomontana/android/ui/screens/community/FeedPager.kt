package com.meteomontana.android.ui.screens.community

import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.domain.usecase.feed.DeleteFeedPostUseCase
import com.meteomontana.android.domain.usecase.feed.LikeFeedPostUseCase
import com.meteomontana.android.domain.usecase.feed.UnlikeFeedPostUseCase
import com.meteomontana.android.util.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Lo que se ve de una lista de publicaciones. */
data class FeedPageState(
    val posts: List<FeedPost> = emptyList(),
    /** Primera carga, con la lista vacía. */
    val loading: Boolean = true,
    /** Se ha tirado de la lista para recargar. */
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    /** La página siguiente no ha llegado: se ofrece reintentar en vez de girar para siempre. */
    val moreFailed: Boolean = false,
    val endReached: Boolean = false,
    /** No hay nada que enseñar porque no hay conexión. */
    val offline: Boolean = false,
    val error: String? = null
)

/** Lo que se le puede hacer a una publicación. */
class FeedPostActions @Inject constructor(
    private val likePost: LikeFeedPostUseCase,
    private val unlikePost: UnlikeFeedPostUseCase,
    private val deletePost: DeleteFeedPostUseCase
) {
    /** Devuelve cuántos «me gusta» tiene. */
    suspend fun like(id: Long, on: Boolean): Long = if (on) likePost(id) else unlikePost(id)

    suspend fun delete(id: Long) = deletePost(id)
}

/**
 * Una lista de publicaciones que se va cargando por páginas (el cursor es el id de la última). Cada pestaña del Feed y cada
 * perfil tienen la suya: así lo que llega tarde de una no se cuela en otra.
 */
class FeedPager(
    private val scope: CoroutineScope,
    private val actions: FeedPostActions,
    private val pageSize: Int,
    private val fetch: suspend (before: Long?) -> List<FeedPost>
) {
    private val _state = MutableStateFlow(FeedPageState())
    val state: StateFlow<FeedPageState> = _state.asStateFlow()

    private var first: Job? = null

    /** Pide la primera página. [pulled]: lo ha pedido la persona tirando de la lista. */
    fun load(pulled: Boolean = false) {
        if (first?.isActive == true) {
            if (pulled) _state.update { it.copy(refreshing = true) }
            return
        }
        _state.update { it.copy(loading = it.posts.isEmpty(), refreshing = pulled) }
        first = scope.launch {
            try {
                val page = fetch(null)
                _state.update { it.withFirstPage(page) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    val empty = it.posts.isEmpty()
                    val noNetwork = e.isConnectivityError()
                    // Con algo que enseñar, un fallo no borra la lista.
                    it.copy(loading = false, refreshing = false, offline = empty && noNetwork, error = if (empty && !noNetwork) e.toUserMessage() else null)
                }
            }
        }
    }

    /** Lo más nuevo delante y lo que ya se había cargado detrás: al volver al Feed no se pierde por dónde ibas. */
    private fun FeedPageState.withFirstPage(page: List<FeedPost>): FeedPageState {
        val last = page.lastOrNull()?.id
        val short = page.size < pageSize
        // Si entre medias ha entrado más de una página, lo de antes no enlaza con esto: se vuelve a pedir al bajar.
        val joins = page.any { new -> posts.any { it.id == new.id } }
        val older = if (short || last == null || !joins) emptyList() else posts.filter { it.id < last }
        return copy(
            posts = page + older, loading = false, refreshing = false, moreFailed = false, offline = false, error = null,
            endReached = short || (older.isNotEmpty() && endReached)
        )
    }

    fun loadMore() {
        val s = _state.value
        val cursor = s.posts.lastOrNull()?.id
        if (cursor == null || s.loading || s.loadingMore || s.endReached) return
        _state.update { it.copy(loadingMore = true, moreFailed = false) }
        scope.launch {
            try {
                val page = fetch(cursor)
                _state.update { now ->
                    // Si mientras tanto se ha puesto al día la lista y ya no acaba ahí, esto no sigue a lo que hay: se vuelve a pedir.
                    if (now.posts.lastOrNull()?.id != cursor) return@update now.copy(loadingMore = false)
                    val known = now.posts.map { it.id }.toSet()
                    now.copy(posts = now.posts + page.filter { it.id !in known }, loadingMore = false, endReached = page.size < pageSize)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(loadingMore = false, moreFailed = true) }
            }
        }
    }

    /** Se ve al momento; si el servidor no lo acepta, vuelve a como estaba. */
    fun toggleLike(post: FeedPost) {
        update(post.id) { it.withLike(!post.likedByMe) }
        scope.launch {
            runCatching { actions.like(post.id, !post.likedByMe) }
                .onSuccess { count -> update(post.id) { it.copy(likeCount = count) } }
                .onFailure { update(post.id) { it.copy(likedByMe = post.likedByMe, likeCount = post.likeCount) } }
        }
    }

    /** [onDone] dice si se ha borrado de verdad: hasta entonces sigue en la lista. */
    fun delete(post: FeedPost, onDone: (Boolean) -> Unit) {
        scope.launch {
            val done = runCatching { actions.delete(post.id) }.isSuccess
            if (done) _state.update { s -> s.copy(posts = s.posts.filter { it.id != post.id }) }
            onDone(done)
        }
    }

    fun update(id: Long, change: (FeedPost) -> FeedPost) =
        _state.update { s -> s.copy(posts = s.posts.map { if (it.id == id) change(it) else it }) }
}

internal fun FeedPost.withLike(on: Boolean): FeedPost =
    if (on == likedByMe) this else copy(likedByMe = on, likeCount = (likeCount + if (on) 1 else -1).coerceAtLeast(0))

internal fun FeedPost.withComments(delta: Int): FeedPost = copy(commentCount = (commentCount + delta).coerceAtLeast(0))

/** ¿Es que no hay red (o no se llega al servidor)? */
internal fun Throwable.isConnectivityError(): Boolean =
    this is java.net.UnknownHostException || this is java.net.ConnectException || this is java.net.SocketTimeoutException
