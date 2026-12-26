package com.meteomontana.android.ui.screens.community

import com.meteomontana.android.domain.usecase.feed.sendAll
import com.meteomontana.android.domain.usecase.feed.LikeTaps
import com.meteomontana.android.domain.usecase.feed.LikeState
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.domain.usecase.feed.GetFeedPostUseCase
import com.meteomontana.android.ui.components.ModerationViewModel
import com.meteomontana.android.ui.components.SkeletonFeedCard
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import io.ktor.client.plugins.ClientRequestException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FeedPostDetailUiState(
    val post: FeedPost? = null,
    /** Ya no existe, o no se puede ver. */
    val gone: Boolean = false,
    val offline: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class FeedPostDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getFeedPost: GetFeedPostUseCase,
    private val actions: FeedPostActions
) : ViewModel() {

    // Un aviso puede traer algo que no es un número: entonces no hay publicación que enseñar.
    private val postId: Long? = savedStateHandle.get<String>("postId")?.toLongOrNull()

    private val _state = MutableStateFlow(FeedPostDetailUiState())
    val state: StateFlow<FeedPostDetailUiState> = _state.asStateFlow()

    private val likes = LikeTaps()

    init { load() }

    fun load() {
        val id = postId
        _state.value = FeedPostDetailUiState(gone = id == null)
        if (id != null) viewModelScope.launch {
            _state.value = runCatching { getFeedPost(id) }.fold(
                { FeedPostDetailUiState(post = it) },
                { e ->
                    if ((e as? ClientRequestException)?.response?.status?.value == 404) FeedPostDetailUiState(gone = true)
                    else FeedPostDetailUiState(offline = e.isConnectivityError(), error = e.toUserMessage())
                }
            )
        }
    }

    fun toggleLike(post: FeedPost) {
        val now = _state.value.post ?: post
        val id = post.id.toString()
        change { it.withLike(!now.likedByMe) }
        if (likes.tap(id, LikeState(now.likedByMe, now.likeCount), !now.likedByMe)) viewModelScope.launch {
            likes.sendAll(id, { on -> actions.like(post.id, on) }) { like -> change { it.withLikes(like.mine, like.count) } }
        }
    }

    fun delete(post: FeedPost, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(runCatching { actions.delete(post.id) }.isSuccess) }
    }

    fun change(edit: (FeedPost) -> FeedPost) = _state.update { s -> s.copy(post = s.post?.let(edit)) }
}

/** Una publicación sola, con sus comentarios: a donde llevan los avisos. */
@Composable
fun FeedPostDetailScreen(
    onBack: () -> Unit,
    onOpenUser: (uid: String) -> Unit,
    onOpenSchool: (schoolId: String, lineId: String?, lineName: String?, blockId: String?) -> Unit,
    viewModel: FeedPostDetailViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val moderation: ModerationViewModel = hiltViewModel()
    val hidden by moderation.hiddenIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val goneText = stringResource(R.string.feed_post_gone)
    var ask by remember { mutableStateOf<FeedAsk?>(null) }
    val post = state.post

    LaunchedEffect(state.gone) {
        if (state.gone) { Toast.makeText(context, goneText, Toast.LENGTH_SHORT).show(); onBack() }
    }
    if (post == null) {
        FloatingPage(stringResource(R.string.feed_post_title), onBack) { if (state.error != null) FeedProblem(FeedPageState(offline = state.offline, error = state.error), viewModel::load) else SkeletonFeedCard() }
        return
    }
    val draft = rememberCommentDraft(post.id)
    val count: (Int) -> Unit = { delta -> viewModel.change { it.withComments(delta) } }
    val events = FeedPostEvents(
        onOpenStone = { p -> p.schoolId?.let { onOpenSchool(it, p.lineId, p.lineName, p.blockId) } },
        onOpenUser = onOpenUser, onLike = viewModel::toggleLike,
        // Los comentarios ya están debajo: no hace falta abrirlos en una hoja.
        onAsk = { if (it !is FeedAsk.Comments) ask = it }
    )
    FloatingPage(stringResource(R.string.feed_post_title), onBack, footer = { FeedCommentField(draft, count) }) {
        FeedPostCard(post, events, full = true)
        PageCard(stringResource(R.string.feed_comments_title)) { FeedCommentList(post.id, draft, onOpenUser, count) }
    }
    val host = FeedSheetHost(moderation, onOpenUser, { _, delta -> count(delta) }, { p, done -> viewModel.delete(p) { ok -> done(ok); if (ok) onBack() } })
    FeedSheets(ask, host) {
        val reported = "FEED_POST:${post.id}" in hidden
        ask = null
        if (reported) onBack()
    }
}
