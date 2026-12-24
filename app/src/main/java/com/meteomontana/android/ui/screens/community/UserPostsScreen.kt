package com.meteomontana.android.ui.screens.community

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.domain.usecase.feed.FeedScope
import com.meteomontana.android.domain.usecase.feed.GetFeedPageUseCase
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.components.EmptyState
import com.meteomontana.android.ui.components.ModerationViewModel
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.screens.FloatingPage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

private const val PAGE = 10

/** Lo que ha publicado una persona. Sin «uid» en la ruta, lo mío. Si su perfil es privado y no se le sigue, llega vacío. */
@HiltViewModel
class UserFeedViewModel @Inject constructor(savedStateHandle: SavedStateHandle, getFeedPage: GetFeedPageUseCase, actions: FeedPostActions) : ViewModel() {
    private val uid: String? = savedStateHandle.get<String>("uid")?.takeIf { it.isNotBlank() }

    // Siempre el ámbito «user»: con «mine» venían mezcladas las piedras nuevas y una página podía quedarse vacía al quitarlas.
    val pager = FeedPager(viewModelScope, actions, PAGE) { before -> getFeedPage(FeedScope.USER, before, PAGE, uid) }
}

/** «Mis publicaciones», o las de otra persona. */
@Composable
fun UserPostsScreen(
    own: Boolean,
    onBack: () -> Unit,
    onOpenUser: (uid: String) -> Unit,
    onOpenSchool: (schoolId: String, lineId: String?, lineName: String?, blockId: String?) -> Unit,
    viewModel: UserFeedViewModel = hiltViewModel()
) {
    val pager = viewModel.pager
    val state by pager.state.collectAsStateWithLifecycle()
    val moderation: ModerationViewModel = hiltViewModel()
    val hidden by moderation.hiddenIds.collectAsStateWithLifecycle()
    var ask by remember { mutableStateOf<FeedAsk?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { pager.load() }

    val events = FeedPostEvents(
        onOpenStone = { post -> post.schoolId?.let { onOpenSchool(it, post.lineId, post.lineName, post.blockId) } },
        onOpenUser = onOpenUser, onLike = pager::toggleLike, onAsk = { ask = it }
    )
    FloatingPage(stringResource(if (own) R.string.feed_my_posts_section else R.string.feed_posts_section), onBack) {
        val shown = state.posts.shown(FeedFilter.SENDS, hidden)
        when {
            state.loading -> Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) { CircularProgressIndicator() }
            state.offline || state.error != null -> FeedProblem(state) { pager.load() }
            shown.isEmpty() && state.endReached ->
                if (own) EmptyState(CumbreIcons.Stack, stringResource(R.string.fd_empty_mine_title), stringResource(R.string.fd_empty_mine))
                else SheetNote(stringResource(R.string.feed_posts_empty), Modifier.padding(16.dp))
            else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                shown.forEach { FeedPostCard(it, events) }
                when {
                    state.loadingMore -> Box(Modifier.fillMaxWidth().padding(12.dp), Alignment.Center) { CircularProgressIndicator() }
                    !state.endReached -> ChoicePill(
                        stringResource(if (state.moreFailed) R.string.sb_retry else R.string.feed_load_more), selected = false, onClick = pager::loadMore,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
    FeedSheets(ask, FeedSheetHost(moderation, onOpenUser, { id, delta -> pager.update(id) { it.withComments(delta) } }, pager::delete)) { ask = null }
}

/** Las que pasan el filtro y no se han denunciado: lo denunciado desaparece al momento para quien lo denuncia. */
internal fun List<FeedPost>.shown(filter: FeedFilter, hidden: Set<String>): List<FeedPost> =
    filter { filter.accepts(it) && "FEED_POST:${it.id}" !in hidden }
