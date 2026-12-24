package com.meteomontana.android.ui.screens.community

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.TopContributor
import com.meteomontana.android.ui.components.EmptyState
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.SkeletonPersonRow
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.onSoftTerraColor

/** Quién más aporta: de siempre o de uno de los últimos meses. */
@Composable
internal fun RankingList(header: FeedHeaderUi, list: LazyListState, onOpenUser: (String) -> Unit, viewModel: RankingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    FeedTray(header, list, refreshing = state.refreshing, onRefresh = viewModel::refresh) {
        item(key = "months") {
            LazyRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(viewModel.scopes) { s -> ChoicePill(s.label(), s == state.scope, { viewModel.select(s) }) }
            }
        }
        val people = state.people
        when {
            people == null && state.error != null -> item {
                EmptyState(Icons.Outlined.ErrorOutline, stringResource(R.string.fd_error_title), state.error.orEmpty(), actionLabel = stringResource(R.string.sb_retry), onAction = viewModel::refresh)
            }
            people == null -> items(6) { SkeletonPersonRow(trailing = true) }
            people.isEmpty() -> item { EmptyState(Icons.Outlined.EmojiEvents, stringResource(R.string.fd_ranking_empty_title), stringResource(R.string.fd_ranking_empty)) }
            else -> item(key = "people") {
                Column(Modifier.fillMaxWidth().floatingCard().padding(vertical = 4.dp)) {
                    people.forEachIndexed { i, p ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        PersonRow(i + 1, p) { onOpenUser(p.uid) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonRow(place: Int, person: TopContributor, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val handle = person.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
    val name = person.displayName?.takeIf { it.isNotBlank() } ?: handle ?: stringResource(R.string.fd_someone)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).defaultMinSize(minHeight = 56.dp).padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$place", Modifier.widthIn(min = 22.dp), color = muted, textAlign = TextAlign.Center, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
        PersonAvatar(person.photoUrl, name, person.uid, 38.dp)
        Column(Modifier.weight(1f)) {
            Text(name, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp))
            if (handle != null && handle != name) Text(handle, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Sans, fontSize = 12.sp))
        }
        val count = person.approvedCount.toInt()
        Text(pluralStringResource(R.plurals.fd_contributions, count, count), color = onSoftTerraColor(), style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp))
    }
}
