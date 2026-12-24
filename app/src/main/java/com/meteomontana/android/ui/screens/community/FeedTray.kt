@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.meteomontana.android.ui.screens.community

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.usecase.feed.FeedFilter
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.components.HelpIcon
import com.meteomontana.android.ui.components.LocalTabBarInset
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.FloatingSegment
import com.meteomontana.android.ui.components.floating.FloatingSegmented
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.screens.schools.explore.rowTitle

/** Lo que enseña la cabecera del Feed. */
internal class FeedHeaderUi(val tab: FeedTab, val onTab: (FeedTab) -> Unit, val filter: FeedFilter, val onFilter: () -> Unit)

/** La lista del Feed con su cabecera: al bajar, el título se esconde y se queda solo el selector de vistas. */
@Composable
internal fun FeedTray(
    header: FeedHeaderUi, list: LazyListState, refreshing: Boolean, onRefresh: () -> Unit, content: LazyListScope.() -> Unit
) {
    val density = LocalDensity.current
    val pull = rememberPullToRefreshState()
    var headerHeight by remember { mutableIntStateOf(0) }
    var titleHeight by remember { mutableIntStateOf(0) }
    fun hidden(): Int = if (list.firstVisibleItemIndex > 0) titleHeight else list.firstVisibleItemScrollOffset.coerceAtMost(titleHeight)
    val background = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize().clipToBounds().background(background).pullToRefresh(refreshing, pull, onRefresh = onRefresh)) {
        LazyColumn(
            Modifier.fillMaxSize(), list,
            contentPadding = PaddingValues(
                start = Floating.Side, end = Floating.Side, top = with(density) { headerHeight.toDp() } + 4.dp, bottom = Floating.Side + LocalTabBarInset.current
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content
        )
        Column(
            Modifier.fillMaxWidth().onSizeChanged { headerHeight = it.height }.drawBehind {
                // Opaco hasta la mitad del selector y, desde ahí, se deshace: las fotos pasan por detrás sin cortarse de golpe.
                val end = size.height - hidden()
                val solid = end - 26.dp.toPx()
                drawRect(background, size = Size(size.width, solid))
                drawRect(Brush.verticalGradient(listOf(background, Color.Transparent), solid, end), Offset(0f, solid), Size(size.width, end - solid))
            }
        ) {
            Row(
                Modifier.fillMaxWidth().onSizeChanged { titleHeight = it.height }
                    .graphicsLayer { translationY = -hidden().toFloat(); alpha = if (titleHeight == 0) 1f else (1f - hidden() / (titleHeight * 0.7f)).coerceAtLeast(0f) }
                    .padding(start = 16.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) { FitText(stringResource(R.string.feed_title), MaterialTheme.colorScheme.onBackground, rowTitle(20)) }
                if (header.tab != FeedTab.RANKING) FloatingPill(
                    stringResource(header.filter.label(R.string.fd_show_all)), header.onFilter, active = header.filter != FeedFilter.ALL, trailing = CumbreIcons.ChevronDown
                )
                HelpIcon("community")
            }
            FeedTabs(header, Modifier.offset { IntOffset(0, -hidden()) }.padding(start = Floating.Side, end = Floating.Side, bottom = 6.dp).guideTarget("community.tabs"))
        }
        PullToRefreshDefaults.Indicator(pull, refreshing, Modifier.align(Alignment.TopCenter).offset { IntOffset(0, headerHeight - hidden()) })
    }
}

@Composable
private fun FeedTabs(header: FeedHeaderUi, modifier: Modifier) = FloatingSegmented(
    listOf(
        FloatingSegment(FeedTab.ALL, stringResource(R.string.feed_tab_explore)),
        FloatingSegment(FeedTab.FOLLOWING, stringResource(R.string.feed_tab_following)),
        FloatingSegment(FeedTab.MINE, stringResource(R.string.feed_tab_mine)),
        FloatingSegment(FeedTab.RANKING, stringResource(R.string.feed_tab_ranking), Icons.Outlined.EmojiEvents, Modifier.guideTarget("community.ranking"))
    ),
    header.tab, header.onTab, modifier
)

private fun FeedFilter.label(all: Int): Int = when (this) {
    FeedFilter.ALL -> all
    FeedFilter.SENDS -> R.string.feed_filter_sends
    FeedFilter.NEW_BLOCKS -> R.string.feed_filter_new
}

@Composable
internal fun FilterChoices(selected: FeedFilter, onPick: (FeedFilter) -> Unit) = FlowRow(
    Modifier.padding(top = 6.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    FeedFilter.entries.forEach { f -> ChoicePill(stringResource(f.label(R.string.feed_filter_all)), f == selected, { onPick(f) }) }
}
