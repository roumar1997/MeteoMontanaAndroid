package com.meteomontana.android.ui.screens.detail.stone

import com.meteomontana.android.util.toUserMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.LineComment
import com.meteomontana.android.domain.usecase.blocks.AddLineCommentUseCase
import com.meteomontana.android.domain.usecase.blocks.DeleteLineCommentUseCase
import com.meteomontana.android.domain.usecase.blocks.GetLineCommentsUseCase
import com.meteomontana.android.domain.usecase.blocks.VoteLineCommentUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Comentarios de la comunidad (con votos ▲/▼) de una piedra o de una vía.
 * Un solo fetch por piedra: el VM trae TODOS los comentarios del bloque y
 * cada hilo (bloque / vía) filtra los suyos.
 */
@HiltViewModel
class LineCommentsViewModel @Inject constructor(
    private val getComments: GetLineCommentsUseCase,
    private val addComment: AddLineCommentUseCase,
    private val voteCommentUseCase: VoteLineCommentUseCase,
    private val deleteCommentUseCase: DeleteLineCommentUseCase
) : ViewModel() {

    private val _comments = MutableStateFlow<List<LineComment>>(emptyList())
    val comments: StateFlow<List<LineComment>> = _comments

    /** Votar o borrar no ha llegado al servidor. */
    private val _failed = MutableStateFlow<String?>(null)
    val failed: StateFlow<String?> = _failed
    fun failureShown() { _failed.value = null }

    fun load(blockId: String) {
        // Se recarga siempre al abrir la piedra: guardarlos entre aperturas los dejaba viejos.
        viewModelScope.launch {
            runCatching { getComments(blockId) }
                .onSuccess { _comments.value = it }
        }
    }

    /** [onDone] dice si se ha enviado: si no, lo escrito no se pierde. */
    fun add(blockId: String, lineId: String?, text: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = runCatching { addComment(blockId, lineId, text) }
            result.onSuccess { created -> _comments.value = _comments.value + created }
            onDone(result.isSuccess)
        }
    }

    /** Al momento; si no llega al servidor, vuelve a como estaba. */
    fun vote(commentId: String, value: Int) {
        val before = _comments.value.firstOrNull { it.id == commentId } ?: return
        fun show(edit: (LineComment) -> LineComment) = _comments.update { all -> all.map { if (it.id == commentId) edit(it) else it } }
        show { it.tapped(value) }
        viewModelScope.launch {
            runCatching { voteCommentUseCase(commentId, value) }
                .onSuccess { mine -> show { it.voted(mine) } }
                .onFailure { e -> show { it.voted(before.myVote) }; _failed.value = e.toUserMessage() }
        }
    }

    fun delete(commentId: String) {
        viewModelScope.launch {
            runCatching { deleteCommentUseCase(commentId) }
                .onSuccess { _comments.value = _comments.value.filter { it.id != commentId } }
                .onFailure { _failed.value = it.toUserMessage() }
        }
    }
}
