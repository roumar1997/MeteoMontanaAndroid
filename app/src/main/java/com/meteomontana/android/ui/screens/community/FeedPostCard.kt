package com.meteomontana.android.ui.screens.community

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.domain.model.gym.Attempts
import com.meteomontana.android.domain.usecase.feed.FeedKind
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.MentionText
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.VerifiedCheck
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.relativeTime
import com.meteomontana.android.ui.components.startTypeLabel
import com.meteomontana.android.ui.components.stoneName
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.util.CatalogLabels

/** Lo que se puede hacer desde una publicación. */
internal class FeedPostEvents(
    val onOpenStone: (FeedPost) -> Unit,
    val onOpenUser: (String) -> Unit,
    val onLike: (FeedPost) -> Unit,
    val onAsk: (FeedAsk) -> Unit
)

/** Una publicación: quién, la foto con sus líneas, qué es y qué se puede hacer. [full]: con el texto entero (en su propia página). */
@Composable
internal fun FeedPostCard(post: FeedPost, events: FeedPostEvents, modifier: Modifier = Modifier, full: Boolean = false) =
    Column(modifier.fillMaxWidth().floatingCard()) {
        PostAuthor(post, events)
        FeedPostPhoto(post) { events.onOpenStone(post) }
        Row(Modifier.fillMaxWidth().padding(start = 13.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            PostTitle(post, Modifier.weight(1f).clickable(enabled = post.schoolId != null) { events.onOpenStone(post) })
            PostButtons(post, events)
        }
        post.caption?.takeIf { it.isNotBlank() }?.let { caption ->
            MentionText(
                caption, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), style = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 20.sp),
                color = MaterialTheme.colorScheme.onBackground, maxLines = if (full) Int.MAX_VALUE else SHORT_CAPTION, overflow = TextOverflow.Ellipsis, onOpenUser = events.onOpenUser
            )
        }
    }

private const val SHORT_CAPTION = 3

@Composable
private fun PostAuthor(post: FeedPost, events: FeedPostEvents) {
    val name = post.author.shownName ?: stringResource(R.string.fd_someone)
    Row(
        Modifier.fillMaxWidth().clickable { events.onOpenUser(post.author.uid) }.padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        PersonAvatar(post.author.photoUrl, name, post.author.uid, 38.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    name, Modifier.weight(1f, fill = false), color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                )
                VerifiedCheck(post.author.uid, 14.dp)
            }
            Text(
                stringResource(kindLabel(post)), color = onSoftTerraColor(),
                style = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.6.sp)
            )
        }
        Text(relativeTime(post.createdAt), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.sp))
    }
}

private fun kindLabel(post: FeedPost): Int = when (post.kind) {
    FeedKind.PROJECT_DONE -> R.string.fd_kind_project
    FeedKind.NEW_BLOCK -> R.string.fd_kind_stone
    FeedKind.NEW_LINE -> if (post.isRoute) R.string.fd_kind_route else R.string.fd_kind_boulder
    else -> R.string.fd_kind_ascent
}

internal val FeedPost.isRoute: Boolean get() = discipline.equals("ROUTE", ignoreCase = true)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostTitle(post: FeedPost, modifier: Modifier) = Column(modifier.padding(vertical = 4.dp)) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Text(feedPostTitle(post), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp))
        if (post.lineName != null) GradePill(post.grade, small = true)
    }
    val place = postPlace(post)
    if (place.isNotBlank()) Text(place, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 17.sp))
}

/** «El mundo al revés» o, si va de la piedra entera, «Piedra 6». */
@Composable
internal fun feedPostTitle(post: FeedPost): String =
    if (post.lineId == null && post.lineName == null) stoneName(post.blockName.orEmpty())
    else post.lineName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.fl_unnamed)

/** Escuela · sector · cómo empieza · cómo se hizo; en una piedra nueva, su roca. */
@Composable
private fun postPlace(post: FeedPost): String = listOfNotNull(
    post.schoolName, post.sectorName?.trim(),
    startTypeLabel(post.startType)?.lowercase(),
    if (post.isAscent) howText(post) else null,
    post.rockType?.takeIf { it.isNotBlank() && !post.isAscent }?.let { CatalogLabels.rock(it) }
).filter { it.isNotBlank() }.joinToString(" · ")

@Composable
private fun howText(post: FeedPost): String? = when {
    post.onsight -> stringResource(R.string.fd_onsight)
    post.flash || Attempts.isFlash(post.attempts) -> stringResource(R.string.fd_flash)
    else -> post.attempts?.takeIf { Attempts.showsCount(it) }?.let { pluralStringResource(R.plurals.fl_attempts, it, it) }
}

@Composable
private fun PostButtons(post: FeedPost, events: FeedPostEvents) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    PostButton(
        if (post.likedByMe) Icons.Filled.Favorite else CumbreIcons.Heart, R.string.feed_like, post.likeCount,
        if (post.likedByMe) MaterialTheme.colorScheme.primary else muted
    ) { events.onLike(post) }
    PostButton(CumbreIcons.Bubble, R.string.feed_comments_title, post.commentCount, muted) { events.onAsk(FeedAsk.Comments(post)) }
    if (post.schoolId != null && post.blockId != null) PostButton(CumbreIcons.Share, R.string.feed_share, 0, muted) { events.onAsk(FeedAsk.Share(post)) }
    if (post.mine) PostButton(CumbreIcons.Trash, R.string.feed_delete_post, 0, muted) { events.onAsk(FeedAsk.Delete(post)) }
    else PostButton(CumbreIcons.Flag, R.string.feed_report, 0, muted) { events.onAsk(FeedAsk.Report(post)) }
}

@Composable
private fun PostButton(icon: ImageVector, label: Int, count: Long, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) = Row(
    Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).defaultMinSize(minWidth = 38.dp, minHeight = 44.dp).padding(horizontal = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically
) {
    Icon(icon, stringResource(label), Modifier.size(21.dp), tint = tint)
    if (count > 0) Text("$count", color = tint, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, platformStyle = NoFontPadding))
}
