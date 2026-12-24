package com.meteomontana.android.ui.screens.detail.stone

import com.meteomontana.android.util.toUserMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.BetaLink
import com.meteomontana.android.domain.usecase.blocks.AddBetaLinkUseCase
import com.meteomontana.android.domain.usecase.blocks.DeleteBetaLinkUseCase
import com.meteomontana.android.domain.usecase.blocks.GetBetaLinksUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Enlaces de la comunidad a vídeos de beta (Instagram/YouTube) en piedras/
 * vías, con categoría opcional de altura — Álvaro, 2026-09-15: "que se pueda
 * poner igual que se vota... que se pueda tener varios, beta personas +1.70
 * y personas -1.70". Directo, sin revisión de admin — mismo patrón que
 * LineCommentsSection.kt: un fetch por piedra, cada hilo filtra los suyos.
 */
@HiltViewModel
class BetaLinksViewModel @Inject constructor(
    private val getBetaLinks: GetBetaLinksUseCase,
    private val addBetaLink: AddBetaLinkUseCase,
    private val deleteBetaLink: DeleteBetaLinkUseCase
) : ViewModel() {

    private val _links = MutableStateFlow<List<BetaLink>>(emptyList())
    val links: StateFlow<List<BetaLink>> = _links

    /** Votar o borrar no ha llegado al servidor. */
    private val _failed = MutableStateFlow<String?>(null)
    val failed: StateFlow<String?> = _failed
    fun failureShown() { _failed.value = null }

    fun load(blockId: String) {
        viewModelScope.launch {
            runCatching { getBetaLinks(blockId, null) }
                .onSuccess { _links.value = it }
        }
    }

    fun add(blockId: String, lineId: String?, url: String, heightCategory: String?, authorName: String?, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val result = runCatching { addBetaLink(blockId, lineId, url, heightCategory, authorName) }
            result.onSuccess { created -> _links.value = _links.value + created }
            onDone(result.isSuccess)
        }
    }

    fun delete(linkId: String) {
        viewModelScope.launch {
            runCatching { deleteBetaLink(linkId) }
                .onSuccess { _links.value = _links.value.filter { it.id != linkId } }
                .onFailure { _failed.value = it.toUserMessage() }
        }
    }
}
