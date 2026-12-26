package com.meteomontana.android.ui.screens.community

import com.meteomontana.android.domain.usecase.feed.sendAll
import com.meteomontana.android.domain.usecase.feed.LikeTaps
import com.meteomontana.android.domain.usecase.feed.LikeState
import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.domain.usecase.feed.DeleteFeedPostUseCase
import com.meteomontana.android.domain.usecase.feed.FeedPages
import com.meteomontana.android.domain.usecase.feed.FeedPosts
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
    private val fetch: suspend (before: Long?) -> List<FeedPost>
) {
    private val _state = MutableStateFlow(FeedPageState())
    val state: StateFlow<FeedPageState> = _state.asStateFlow()

    private var first: Job? = null
    private var fresh = false
    private val likes = LikeTaps()

    /** Pide la primera página. [pulled]: lo ha pedido la persona tirando de la lista, y empieza de cero. Lo que se ve sigue hasta que llegue. */
    fun load(pulled: Boolean = false) {
        if (pulled) fresh = true
        if (first?.isActive == true) {
            if (pulled) _state.update { it.copy(refreshing = true) }
            return
        }
        _state.update { it.copy(loading = it.posts.isEmpty(), refreshing = pulled) }
        first = scope.launch {
            try {
                val since = likes.moment()
                val page = fetch(null)
                _state.update {
                    val all = FeedPages.refreshed(FeedPosts(it.posts, it.endReached), likes.kept(page, since), fresh)
                    FeedPageState(posts = all.posts, loading = false, loadingMore = it.loadingMore, endReached = all.endReached)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    val empty = it.posts.isEmpty()
                    val noNetwork = e.isConnectivityError()
                    // Con algo que enseñar, un fallo no borra la lista.
                    it.copy(loading = false, refreshing = false, offline = empty && noNetwork, error = if (empty && !noNetwork) e.toUserMessage() else null)
                }
            } finally {
                fresh = false
            }
        }
    }

    fun loadMore() {
        val s = _state.value
        val cursor = s.posts.lastOrNull()?.id
        if (cursor == null || s.loading || s.loadingMore || s.endReached) return
        _state.update { it.copy(loadingMore = true, moreFailed = false) }
        scope.launch {
            try {
                val since = likes.moment()
                val page = fetch(cursor)
                _state.update { now ->
                    // Si mientras tanto se ha puesto al día la lista y ya no acaba ahí, esto no sigue a lo que hay: se vuelve a pedir.
                    val all = FeedPages.appended(FeedPosts(now.posts, now.endReached), cursor, likes.kept(page, since)) ?: return@update now.copy(loadingMore = false)
                    now.copy(posts = all.posts, loadingMore = false, endReached = all.endReached)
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
        // Lo que hay ahora, no lo pintado: dos toques en el mismo instante traen la misma publicación.
        val now = _state.value.posts.firstOrNull { it.id == post.id } ?: post
        val id = post.id.toString()
        update(post.id) { it.withLike(!now.likedByMe) }
        if (likes.tap(id, LikeState(now.likedByMe, now.likeCount), !now.likedByMe)) scope.launch {
            likes.sendAll(id, { on -> actions.like(post.id, on) }) { like -> update(post.id) { it.withLikes(like.mine, like.count) } }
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

/** ¿Es que no hay red (o no se llega al servidor)? */
internal fun Throwable.isConnectivityError(): Boolean =
    this is java.net.UnknownHostException || this is java.net.ConnectException || this is java.net.SocketTimeoutException
