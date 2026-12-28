package com.meteomontana.android.ui.screens.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.chat.ChatCard
import com.meteomontana.android.domain.chat.ChatLink
import com.meteomontana.android.domain.chat.ResolveChatCardUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Las tarjetas de lo que se ha mandado en un chat: cada una se busca una vez, cuando su mensaje aparece. */
@HiltViewModel
class ChatCardsViewModel @Inject constructor(private val resolve: ResolveChatCardUseCase) : ViewModel() {
    private val _cards = MutableStateFlow<Map<ChatLink, ChatCard?>>(emptyMap())

    /** Sin entrada: aún se está buscando. Con null: ya no existe o no se ha podido cargar, y se enseña su texto. */
    val cards: StateFlow<Map<ChatLink, ChatCard?>> = _cards.asStateFlow()

    private val asked = mutableSetOf<ChatLink>()

    fun want(link: ChatLink) {
        if (!asked.add(link)) return
        viewModelScope.launch {
            resolve.watch(link).collect { card -> _cards.update { it + (link to card) } }
            // Pudo fallar por la red: se vuelve a probar la próxima vez que se vea.
            if (_cards.value[link] == null) asked.remove(link)
        }
    }
}
