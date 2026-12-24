package com.meteomontana.android.ui.components

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.usecase.social.SearchUsersUseCase
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.onSoftTerraColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Username en curso al FINAL del texto (lo que va tras el último `@` sin
 * espacios). null si no se está escribiendo una mención ahí. Simplificación:
 * solo autocompleta la mención del final (el caso normal al escribir).
 */
fun activeMentionQuery(text: String): String? {
    val at = text.lastIndexOf('@')
    if (at < 0) return null
    if (at > 0 && !text[at - 1].isWhitespace()) return null   // @ pegado a una palabra → no es mención
    val after = text.substring(at + 1)
    if (after.length > 20 || after.any { it.isWhitespace() }) return null
    return after
}

/** Reemplaza la mención en curso (del último `@`) por `@username ` completo. */
fun applyMention(text: String, username: String): String {
    val at = text.lastIndexOf('@')
    val base = if (at < 0) text else text.substring(0, at)
    return base + "@" + username + " "
}

@HiltViewModel
class MentionSearchViewModel @Inject constructor(
    private val searchUsers: SearchUsersUseCase
) : ViewModel() {
    private val _results = MutableStateFlow<List<PublicProfile>>(emptyList())
    val results: StateFlow<List<PublicProfile>> = _results
    private var searching: Job? = null

    /** Solo cuenta la última búsqueda: si una anterior llega tarde, no pisa a la de ahora. */
    fun search(q: String) {
        searching?.cancel()
        searching = viewModelScope.launch {
            val found = runCatching { searchUsers(q, 6) }.getOrDefault(emptyList())
            ensureActive()
            _results.value = found
        }
    }

    fun clear() { searching?.cancel(); _results.value = emptyList() }
}

/**
 * Lista de sugerencias de usuarios mientras escribes `@`. Se coloca encima del
 * campo de texto; al tocar un usuario llama [onReplace] con el texto ya con la
 * mención insertada. No muestra nada si no hay mención en curso.
 */
@Composable
fun MentionSuggestions(
    text: String,
    onReplace: (String) -> Unit,
    viewModel: MentionSearchViewModel = hiltViewModel()
) {
    val query = activeMentionQuery(text)
    val results by viewModel.results.collectAsStateWithLifecycle()

    LaunchedEffect(query) {
        val q = query
        if (q == null || q.length < 1) { viewModel.clear(); return@LaunchedEffect }
        delay(220)   // debounce
        viewModel.search(q)
    }

    if (query == null || results.isEmpty()) return
    Column(Modifier.fillMaxWidth().floatingCard().padding(vertical = 4.dp)) {
        results.forEach { p ->
            val username = p.username ?: return@forEach
            Row(
                Modifier.fillMaxWidth().clickable { onReplace(applyMention(text, username)) }.defaultMinSize(minHeight = 46.dp).padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PersonAvatar(p.photoUrl, p.displayName ?: username, p.uid, 30.dp)
                Text("@$username", color = onSoftTerraColor(), maxLines = 1, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp))
                p.displayName?.let {
                    Text(it, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Sans, fontSize = 13.sp))
                }
            }
        }
    }
}
