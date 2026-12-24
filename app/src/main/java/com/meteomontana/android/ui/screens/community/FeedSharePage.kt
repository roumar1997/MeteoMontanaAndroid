package com.meteomontana.android.ui.screens.community

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.domain.usecase.blocks.GetBlocksUseCase
import com.meteomontana.android.domain.usecase.schools.GetTodayScoresUseCase
import com.meteomontana.android.ui.screens.FullPage
import com.meteomontana.android.ui.screens.share.SharePerson
import com.meteomontana.android.ui.screens.share.ShareSender
import com.meteomontana.android.ui.screens.share.StoneSharePage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Lo que hace falta para la imagen y la publicación no trae: la piedra entera, su sector y la nota de hoy. */
sealed interface FeedShareState {
    data object Loading : FeedShareState
    data class Ready(val postId: Long, val block: Block, val sector: String?, val score: Int?) : FeedShareState

    /** La piedra se ha quitado del mapa. */
    data object Gone : FeedShareState
    data object Failed : FeedShareState
}

@HiltViewModel
class FeedShareViewModel @Inject constructor(
    private val getBlocks: GetBlocksUseCase,
    private val getTodayScores: GetTodayScoresUseCase
) : ViewModel() {
    private val _state = MutableStateFlow<FeedShareState>(FeedShareState.Loading)
    val state: StateFlow<FeedShareState> = _state.asStateFlow()

    fun prepare(post: FeedPost) {
        _state.value = FeedShareState.Loading
        val school = post.schoolId
        if (school == null) { _state.value = FeedShareState.Gone; return }
        viewModelScope.launch {
            // Sin nota la imagen sale igual, solo que sin ella.
            val score = async { runCatching { getTodayScores(listOf(school)).firstOrNull()?.todayScore }.getOrNull() }
            _state.value = runCatching { getBlocks(school) }.fold(
                { blocks ->
                    blocks.firstOrNull { it.id == post.blockId }?.let { b ->
                        FeedShareState.Ready(post.id, b, blocks.firstOrNull { it.id == b.sectorBlockId }?.name?.trim(), score.await())
                    } ?: FeedShareState.Gone
                },
                { FeedShareState.Failed }
            )
        }
    }
}

/** Compartir una publicación: la misma imagen que desde la piedra, con el nombre de quien la ha hecho si su perfil es público. */
@Composable
internal fun FeedSharePage(post: FeedPost, onDismiss: () -> Unit) {
    val vm: FeedShareViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val gone = stringResource(R.string.fd_share_gone)
    val failed = stringResource(R.string.fd_share_failed)
    LaunchedEffect(post.id) { vm.prepare(post) }
    LaunchedEffect(state) {
        val message = when (state) { FeedShareState.Gone -> gone; FeedShareState.Failed -> failed; else -> return@LaunchedEffect }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        onDismiss()
    }
    val ready = (state as? FeedShareState.Ready)?.takeIf { it.postId == post.id }
    if (ready == null) FullPage(stringResource(R.string.fl_share_title), onDismiss) {
        Box(Modifier.fillMaxWidth().padding(60.dp), Alignment.Center) { CircularProgressIndicator() }
    }
    else StoneSharePage(
        ready.block, ready.block.lines.firstOrNull { it.id == post.lineId }, post.schoolName.orEmpty(), ready.sector, ready.score, feedShareSender(post), onDismiss
    )
}

/** Quién sale en la imagen. De una piedra o una vía nueva, nadie: no la ha hecho quien la propone. */
internal fun feedShareSender(post: FeedPost): ShareSender = when {
    post.mine -> ShareSender.Me(if (post.isAscent) setOfNotNull(post.lineId) else emptySet())
    !post.isAscent || !post.author.isPublic -> ShareSender.Other(null)
    // Con @, como en la mía: así se la puede buscar en la app.
    else -> ShareSender.Other((post.author.username?.let { "@$it" } ?: post.author.shownName)?.let { SharePerson(it, post.author.photoUrl, post.author.uid) })
}
