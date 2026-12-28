package com.meteomontana.android.ui.screens.community

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.FeedComment
import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.domain.usecase.feed.FeedThreads
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.components.MentionSuggestions
import com.meteomontana.android.ui.components.MentionText
import com.meteomontana.android.ui.components.ModerationViewModel
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.ReportDialog
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetField
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.relativeTime
import com.meteomontana.android.ui.components.rememberJustAdded
import com.meteomontana.android.ui.components.revealIf
import com.meteomontana.android.ui.theme.Sans

/** Lo que se está escribiendo y a quién se contesta. */
@Stable
internal class CommentDraft(val vm: FeedCommentsViewModel) {
    var replyTo by mutableStateOf<FeedComment?>(null)
        private set
    var mentionFor by mutableStateOf<String?>(null)

    fun reply(to: FeedComment) { replyTo = to; mentionFor = FeedThreads.mention(to) }
    fun clear() { replyTo = null }
}

/** Pide los comentarios de [postId] y los mantiene mientras se ven. */
@Composable
internal fun rememberCommentDraft(postId: Long): CommentDraft {
    val vm: FeedCommentsViewModel = hiltViewModel()
    LaunchedEffect(postId) { vm.load(postId) }
    return remember(postId) { CommentDraft(vm) }
}

/** Los comentarios de una publicación en una hoja, con el campo para escribir siempre a la vista. */
@Composable
internal fun FeedCommentsSheet(post: FeedPost, onOpenUser: (String) -> Unit, onCount: (Int) -> Unit, onDismiss: () -> Unit) {
    val draft = rememberCommentDraft(post.id)
    FloatingSheet(feedPostTitle(post), onDismiss, footer = { FeedCommentField(draft) }) {
        FeedCommentList(post.id, draft, { onDismiss(); onOpenUser(it) }, onCount)
    }
}

/** La lista, en hilos: cada respuesta va debajo de aquello a lo que contesta. [onCount] dice cuántos hay de verdad, para la tarjeta. */
@Composable
internal fun FeedCommentList(postId: Long, draft: CommentDraft, onOpenUser: (String) -> Unit, onCount: (Int) -> Unit) {
    val state by draft.vm.state.collectAsStateWithLifecycle()
    val moderation: ModerationViewModel = hiltViewModel()
    val hidden by moderation.hiddenIds.collectAsStateWithLifecycle()
    val total = state.total.takeIf { state.postId == postId }
    LaunchedEffect(postId, total) { total?.let(onCount) }
    val context = LocalContext.current
    val deleteFailed = stringResource(R.string.fd_delete_failed)
    var reporting by remember { mutableStateOf<FeedComment?>(null) }
    var deleting by remember { mutableStateOf<FeedComment?>(null) }
    val thread = remember(state.comments, hidden) { FeedThreads.order(state.comments.filter { "FEED_COMMENT:${it.id}" !in hidden }) }
    when {
        state.postId != postId || (state.loading && thread.isEmpty()) -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(26.dp)) }
        state.failed -> Column(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
            SheetNote(stringResource(R.string.fd_comments_failed))
            ChoicePill(stringResource(R.string.sb_retry), selected = false, onClick = { draft.vm.load(postId) })
        }
        thread.isEmpty() -> SheetNote(stringResource(R.string.fd_no_comments), Modifier.padding(vertical = 12.dp))
        else -> {
            val added = rememberJustAdded(thread.map { it.id })
            thread.forEach { c ->
                CommentRow(c, draft, onOpenUser, Modifier.revealIf(added == c.id)) {
                    if (c.mine) deleting = c else reporting = c
                }
            }
        }
    }
    deleting?.let { c ->
        ConfirmSheet(stringResource(R.string.line_comment_delete_title), c.text, stringResource(R.string.line_comments_section_v2_borrar), {
            draft.vm.delete(c) { done -> if (!done) Toast.makeText(context, deleteFailed, Toast.LENGTH_LONG).show() }
        }) { deleting = null }
    }
    reporting?.let { c ->
        ReportDialog(
            title = stringResource(R.string.feed_report_comment), authorLabel = c.author?.shownName,
            onReport = { reason, alsoBlock, details ->
                moderation.report("FEED_COMMENT", c.id, reason, details = details, alsoBlockUid = if (alsoBlock) (c.author?.uid ?: c.uid) else null)
            },
            onDismiss = { reporting = null }
        )
    }
}

/** [onEnd]: borrar el mío o denunciar el de otra persona. */
@Composable
private fun CommentRow(c: FeedComment, draft: CommentDraft, onOpenUser: (String) -> Unit, modifier: Modifier, onEnd: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val name = c.author?.shownName ?: stringResource(R.string.fd_someone)
    val uid = c.author?.uid ?: c.uid
    val open = Modifier.clickable(enabled = uid != null) { uid?.let(onOpenUser) }
    Row(
        modifier.fillMaxWidth().padding(start = if (c.parentId != null) 34.dp else 0.dp).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(open) { PersonAvatar(c.author?.photoUrl, name, uid, 34.dp) }
        Column(Modifier.weight(1f)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(name) }
                    withStyle(SpanStyle(color = muted, fontSize = 12.sp)) { append("  " + relativeTime(c.createdAt)) }
                },
                open, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontSize = 14.5.sp)
            )
            MentionText(c.text, style = TextStyle(fontFamily = Sans, fontSize = 14.5.sp, lineHeight = 20.sp), color = MaterialTheme.colorScheme.onBackground, onOpenUser = onOpenUser)
            Row(Modifier.offset(x = (-8).dp), verticalAlignment = Alignment.CenterVertically) {
                val tint = if (c.likedByMe) MaterialTheme.colorScheme.primary else muted
                CommentAction({ draft.vm.toggleLike(c) }) {
                    Icon(if (c.likedByMe) Icons.Filled.Favorite else CumbreIcons.Heart, stringResource(R.string.feed_comment_like), Modifier.size(16.dp), tint = tint)
                    if (c.likeCount > 0) ActionText("${c.likeCount}", tint)
                }
                CommentAction({ draft.reply(c) }) { ActionText(stringResource(R.string.fd_reply), muted) }
            }
        }
        IconButton(onEnd) {
            Icon(
                if (c.mine) CumbreIcons.Trash else CumbreIcons.Flag, stringResource(if (c.mine) R.string.common_delete else R.string.feed_report),
                Modifier.size(18.dp), tint = muted.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun CommentAction(onClick: () -> Unit, content: @Composable () -> Unit) = Row(
    Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 36.dp).padding(horizontal = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically
) { content() }

@Composable
private fun ActionText(text: String, color: androidx.compose.ui.graphics.Color) =
    Text(text, color = color, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp))

/** Escribir un comentario. Si no se puede enviar, lo escrito se queda. */
@Composable
internal fun FeedCommentField(draft: CommentDraft) {
    val context = LocalContext.current
    val failed = stringResource(R.string.fl_comment_failed)
    var text by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val ready = text.isNotBlank() && !sending
    LaunchedEffect(draft.mentionFor) {
        val mention = draft.mentionFor ?: return@LaunchedEffect
        if (!text.startsWith(mention)) text = mention + text
        draft.mentionFor = null
        focus.requestFocus()
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        draft.replyTo?.let { target ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.fd_replying_to, target.author?.shownName ?: stringResource(R.string.fd_someone)), Modifier.weight(1f).padding(start = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp)
                )
                IconButton(draft::clear) { Icon(CumbreIcons.Close, stringResource(R.string.fd_cancel_reply), Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        MentionSuggestions(text, onReplace = { text = it })
        SheetField(text, { text = it }, stringResource(R.string.fl_write_comment), Modifier.focusRequester(focus), maxLines = 4) {
            IconButton(enabled = ready, onClick = {
                sending = true
                draft.vm.add(text.trim(), draft.replyTo?.id) { sent ->
                    sending = false
                    if (sent) { text = ""; draft.clear() } else Toast.makeText(context, failed, Toast.LENGTH_LONG).show()
                }
            }) { Icon(CumbreIcons.Send, stringResource(R.string.line_comments_section_v2_enviar), Modifier.size(21.dp), tint = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
