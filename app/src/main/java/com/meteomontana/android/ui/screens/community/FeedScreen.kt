package com.meteomontana.android.ui.screens.community

import com.meteomontana.android.domain.model.FeedPost
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.usecase.feed.FeedFilter
import com.meteomontana.android.domain.usecase.feed.FeedPages
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.components.EmptyState
import com.meteomontana.android.ui.components.ModerationViewModel
import com.meteomontana.android.ui.components.SkeletonFeedCard
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.guide.GuideHost
import com.meteomontana.android.ui.guide.guideTarget

/** Pestaña Feed: lo que hace todo el mundo, la gente que sigues, lo tuyo y la clasificación de quien más aporta. */
@Composable
fun FeedScreen(
    onOpenSchool: (schoolId: String, lineId: String?, lineName: String?, blockId: String?) -> Unit,
    onOpenUser: (uid: String) -> Unit,
    onSearchUsers: () -> Unit,
    /** Si se está viendo: al cambiar de pestaña no hay ON_RESUME, y lo recién publicado no saldría. */
    visible: Boolean = true,
    /** Sube cada vez que se toca la pestaña estando ya en ella: vuelve arriba del todo. */
    volverArribaSignal: Int = 0,
    viewModel: FeedViewModel = hiltViewModel()
) {
    val tab by viewModel.tab.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val moderation: ModerationViewModel = hiltViewModel()
    val hidden by moderation.hiddenIds.collectAsStateWithLifecycle()
    val blocked by moderation.blocked.collectAsStateWithLifecycle()
    val notFollowed by viewModel.notFollowed.collectAsStateWithLifecycle()
    val gone = if (tab == FeedTab.FOLLOWING) blocked + notFollowed else blocked
    var ask by remember { mutableStateOf<FeedAsk?>(null) }
    var filtering by remember { mutableStateOf(false) }
    // Cada vista recuerda por dónde ibas.
    val lists = FeedTab.entries.associateWith { rememberLazyListState() }
    val list = lists.getValue(tab)
    val pager = viewModel.pager(tab)

    LaunchedEffect(visible) { if (visible) viewModel.refreshSilent() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (visible) viewModel.refreshSilent() }
    LaunchedEffect(volverArribaSignal) { if (volverArribaSignal > 0) list.animateScrollToItem(0) }

    GuideHost("community") {
        val header = FeedHeaderUi(tab, viewModel::selectTab, filter) { filtering = true }
        if (pager == null) RankingList(header, list, onOpenUser)
        else {
            val state by pager.state.collectAsStateWithLifecycle()
            val events = remember(pager, onOpenSchool, onOpenUser) {
                FeedPostEvents(
                    onOpenStone = { post -> post.schoolId?.let { onOpenSchool(it, post.lineId, post.lineName, post.blockId) } },
                    onOpenUser = onOpenUser, onLike = pager::toggleLike, onAsk = { ask = it }
                )
            }
            FeedTray(header, list, refreshing = state.refreshing, onRefresh = { pager.load(pulled = true) }) {
                feedPosts(tab, filter, state, { FeedPages.shown(it, filter, hidden, gone) }, events, pager, onSearchUsers)
            }
            FeedSheets(ask, FeedSheetHost(moderation, onOpenUser, { id, total -> pager.update(id) { it.withCommentCount(total) } }, pager::delete)) { ask = null }
        }
    }
    if (filtering) FilterSheet(filter, viewModel::selectFilter) { filtering = false }
}

private fun LazyListScope.feedPosts(
    tab: FeedTab, filter: FeedFilter, state: FeedPageState, visible: (List<FeedPost>) -> List<FeedPost>, events: FeedPostEvents, pager: FeedPager, onSearchUsers: () -> Unit
) {
    if (state.loading) { items(3) { SkeletonFeedCard() }; return }
    if (state.offline || state.error != null) { item { FeedProblem(state) { pager.load() } }; return }
    if (state.posts.isEmpty()) { item { EmptyFeed(tab, onSearchUsers) }; return }
    val shown = visible(state.posts)
    items(shown, key = { it.id }, contentType = { "post" }) { post ->
        FeedPostCard(post, events, Modifier.guideTarget("community.post", enabled = post.id == shown.first().id))
    }
    if (state.endReached) {
        if (shown.isEmpty()) item { if (filter == FeedFilter.ALL) EmptyFeed(tab, onSearchUsers) else EmptyState(CumbreIcons.Sliders, stringResource(R.string.fd_empty_filter_title), stringResource(R.string.fd_empty_filter)) }
        return
    }
    item(key = "more") {
        if (state.moreFailed) MoreFailed(pager::loadMore)
        else {
            // Al llegar aquí se pide la página siguiente; si con ella sigue a la vista (venía corta, o no se enseña nada de ella), otra más.
            LaunchedEffect(state.posts.last().id, state.loadingMore) { pager.loadMore() }
            Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun MoreFailed(onRetry: () -> Unit) =
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        SheetNote(stringResource(R.string.fd_more_failed))
        ChoicePill(stringResource(R.string.sb_retry), selected = true, onClick = onRetry)
    }

/** Sin conexión, o el servidor no responde, y no hay nada guardado que enseñar. */
@Composable
internal fun FeedProblem(state: FeedPageState, onRetry: () -> Unit) = EmptyState(
    if (state.offline) Icons.Outlined.CloudOff else Icons.Outlined.ErrorOutline,
    stringResource(if (state.offline) R.string.fd_offline_title else R.string.fd_error_title),
    if (state.offline) stringResource(R.string.fd_offline) else state.error.orEmpty(),
    actionLabel = stringResource(R.string.sb_retry), onAction = onRetry
)

@Composable
private fun EmptyFeed(tab: FeedTab, onSearchUsers: () -> Unit) = when (tab) {
    FeedTab.FOLLOWING -> EmptyState(
        CumbreIcons.People, stringResource(R.string.fd_empty_following_title), stringResource(R.string.fd_empty_following),
        actionLabel = stringResource(R.string.feed_empty_following_cta), onAction = onSearchUsers
    )
    FeedTab.MINE -> EmptyState(CumbreIcons.Stack, stringResource(R.string.fd_empty_mine_title), stringResource(R.string.fd_empty_mine))
    else -> EmptyState(CumbreIcons.Stack, stringResource(R.string.fd_empty_all_title), stringResource(R.string.fd_empty_all))
}

@Composable
private fun FilterSheet(selected: FeedFilter, onPick: (FeedFilter) -> Unit, onDismiss: () -> Unit) =
    FloatingSheet(stringResource(R.string.fd_show), onDismiss) {
        FilterChoices(selected) { onPick(it); onDismiss() }
    }
