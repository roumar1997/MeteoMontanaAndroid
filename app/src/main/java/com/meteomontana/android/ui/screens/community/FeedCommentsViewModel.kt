package com.meteomontana.android.ui.screens.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.FeedComment
import com.meteomontana.android.domain.usecase.feed.AddFeedCommentUseCase
import com.meteomontana.android.domain.usecase.feed.DeleteFeedCommentUseCase
import com.meteomontana.android.domain.usecase.feed.GetFeedCommentsUseCase
import com.meteomontana.android.domain.usecase.feed.LikeFeedCommentUseCase
import com.meteomontana.android.domain.usecase.feed.UnlikeFeedCommentUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FeedCommentsState(
    val postId: Long? = null,
    val loading: Boolean = true,
    /** No han llegado: no es lo mismo que no tener ninguno. */
    val failed: Boolean = false,
    val comments: List<FeedComment> = emptyList()
)

/** Los comentarios de una publicación, se miren desde el Feed, desde un perfil o desde un aviso. */
@HiltViewModel
class FeedCommentsViewModel @Inject constructor(
    private val getComments: GetFeedCommentsUseCase,
    private val addComment: AddFeedCommentUseCase,
    private val deleteComment: DeleteFeedCommentUseCase,
    private val likeComment: LikeFeedCommentUseCase,
    private val unlikeComment: UnlikeFeedCommentUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(FeedCommentsState())
    val state: StateFlow<FeedCommentsState> = _state.asStateFlow()

    fun load(postId: Long) {
        _state.update { if (it.postId == postId) it.copy(loading = it.comments.isEmpty(), failed = false) else FeedCommentsState(postId) }
        viewModelScope.launch {
            val result = runCatching { getComments(postId) }
            _state.update { s ->
                if (s.postId != postId) s
                else result.fold({ s.copy(loading = false, failed = false, comments = it) }, { s.copy(loading = false, failed = s.comments.isEmpty()) })
            }
        }
    }

    /** [onDone] dice si se ha enviado: si no, lo escrito no se pierde. */
    fun add(text: String, parentId: String?, onDone: (Boolean) -> Unit) {
        val postId = _state.value.postId ?: return onDone(false)
        viewModelScope.launch {
            val sent = runCatching { addComment(postId, text, parentId) }
                .onSuccess { created -> _state.update { if (it.postId == postId) it.copy(comments = it.comments + created, failed = false) else it } }
                .isSuccess
            onDone(sent)
        }
    }

    fun delete(comment: FeedComment, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val done = runCatching { deleteComment(comment.id) }.isSuccess
            if (done) _state.update { s -> s.copy(comments = s.comments.filter { it.id != comment.id }) }
            onDone(done)
        }
    }

    /** Se ve al momento; si el servidor no lo acepta, vuelve a como estaba. */
    fun toggleLike(comment: FeedComment) {
        val on = !comment.likedByMe
        patch(comment.id) { it.copy(likedByMe = on, likeCount = (it.likeCount + if (on) 1 else -1).coerceAtLeast(0)) }
        viewModelScope.launch {
            runCatching { if (on) likeComment(comment.id) else unlikeComment(comment.id) }
                .onSuccess { count -> patch(comment.id) { it.copy(likeCount = count) } }
                .onFailure { patch(comment.id) { it.copy(likedByMe = comment.likedByMe, likeCount = comment.likeCount) } }
        }
    }

    private fun patch(id: String, change: (FeedComment) -> FeedComment) =
        _state.update { s -> s.copy(comments = s.comments.map { if (it.id == id) change(it) else it }) }
}

/**
 * A quién se contesta: «@ana » o, si no tiene nombre de usuario, su nombre. Así, «Responder» siempre se nota en el campo.
 */
internal fun replyMention(comment: FeedComment): String =
    comment.author?.username?.let { "@$it " } ?: comment.author?.displayName?.let { "$it " }.orEmpty()

/** Cada comentario y, debajo, todas sus respuestas en orden. Las de uno que ya no se ve van al final. */
internal fun threadOrder(list: List<FeedComment>): List<FeedComment> {
    val byId = list.associateBy { it.id }
    fun rootOf(c: FeedComment): String {
        var current = c
        val seen = mutableSetOf(c.id)
        while (true) {
            val parent = current.parentId ?: return current.id
            current = byId[parent]?.takeIf { seen.add(parent) } ?: return parent
        }
    }
    val (roots, replies) = list.partition { it.parentId == null }
    val byRoot = replies.groupBy(::rootOf)
    val rootIds = roots.map { it.id }.toSet()
    return roots.flatMap { listOf(it) + byRoot[it.id].orEmpty() } + byRoot.filterKeys { it !in rootIds }.values.flatten()
}
