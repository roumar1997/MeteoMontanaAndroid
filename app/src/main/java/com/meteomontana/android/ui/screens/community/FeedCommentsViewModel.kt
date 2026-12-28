package com.meteomontana.android.ui.screens.community

import com.meteomontana.android.domain.usecase.feed.sendAll
import com.meteomontana.android.domain.usecase.feed.LikeTaps
import com.meteomontana.android.domain.usecase.feed.LikeState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.FeedComment
import com.meteomontana.android.domain.usecase.feed.AddFeedCommentUseCase
import com.meteomontana.android.domain.usecase.feed.DeleteFeedCommentUseCase
import com.meteomontana.android.domain.usecase.feed.FeedThreads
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
    val comments: List<FeedComment> = emptyList(),
    /** Han llegado alguna vez: entonces su número es el bueno para la tarjeta. */
    val loaded: Boolean = false
) {
    val total: Int? get() = comments.size.takeIf { loaded }
}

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

    private val likes = LikeTaps()

    fun load(postId: Long) {
        _state.update { if (it.postId == postId) it.copy(loading = it.comments.isEmpty(), failed = false) else FeedCommentsState(postId) }
        viewModelScope.launch {
            val result = runCatching { getComments(postId) }
            _state.update { s ->
                if (s.postId != postId) s
                else result.fold({ s.copy(loading = false, failed = false, comments = it, loaded = true) }, { s.copy(loading = false, failed = s.comments.isEmpty()) })
            }
        }
    }

    /** [onDone] dice si se ha enviado: si no, lo escrito no se pierde. */
    fun add(text: String, parentId: String?, onDone: (Boolean) -> Unit) {
        val postId = _state.value.postId ?: return onDone(false)
        viewModelScope.launch {
            val sent = runCatching { addComment(postId, text, parentId, _state.value.comments.map { it.id }.toSet()) }
                .onSuccess { created -> _state.update { if (it.postId == postId) it.copy(comments = it.comments + created, failed = false) else it } }
                .isSuccess
            onDone(sent)
        }
    }

    /** Con el comentario caen sus respuestas. [onDone] dice si se ha podido borrar. */
    fun delete(comment: FeedComment, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            if (runCatching { deleteComment(comment.id) }.isFailure) return@launch onDone(false)
            _state.update { it.copy(comments = FeedThreads.without(it.comments, comment.id)) }
            onDone(true)
        }
    }

    /** Se ve al momento; si el servidor no lo acepta, vuelve a como estaba. */
    fun toggleLike(comment: FeedComment) {
        val now = _state.value.comments.firstOrNull { it.id == comment.id } ?: comment
        patch(comment.id) { it.withLike(!now.likedByMe) }
        if (likes.tap(comment.id, LikeState(now.likedByMe, now.likeCount), !now.likedByMe)) viewModelScope.launch {
            likes.sendAll(comment.id, { on -> if (on) likeComment(comment.id) else unlikeComment(comment.id) }) { like ->
                patch(comment.id) { it.withLikes(like.mine, like.count) }
            }
        }
    }

    private fun patch(id: String, change: (FeedComment) -> FeedComment) =
        _state.update { s -> s.copy(comments = s.comments.map { if (it.id == id) change(it) else it }) }
}

