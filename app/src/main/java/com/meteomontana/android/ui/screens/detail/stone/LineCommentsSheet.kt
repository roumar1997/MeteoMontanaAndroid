package com.meteomontana.android.ui.screens.detail.stone

import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.SheetField
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.LineComment
import com.meteomontana.android.ui.components.ModerationViewModel
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.rememberUserBadge
import com.meteomontana.android.ui.components.ReportDialog
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.relativeTime
import com.meteomontana.android.ui.components.rememberJustAdded
import com.meteomontana.android.ui.components.revealIf
import com.meteomontana.android.ui.theme.Sans

/** Los comentarios de una línea, los más votados primero, y el campo para escribir siempre a la vista. */
@Composable
internal fun LineCommentsSheet(line: BlockLine, title: String, blockId: String, comments: List<LineComment>, myUid: String?, vm: LineCommentsViewModel, moderation: ModerationViewModel, onDismiss: () -> Unit) {
    var reporting by remember { mutableStateOf<LineComment?>(null) }
    var deleting by remember { mutableStateOf<LineComment?>(null) }
    FloatingSheet(title, onDismiss, footer = { CommentField(blockId, line.id, vm) }) {
        if (comments.isEmpty()) SheetNote(stringResource(R.string.fl_no_comments), Modifier.padding(vertical = 12.dp))
        val added = rememberJustAdded(comments.map { it.id })
        comments.forEach { c -> CommentRow(c, mine = c.uid == myUid, vm, Modifier.revealIf(added == c.id), onDelete = { deleting = c }) { reporting = c } }
    }
    deleting?.let { c ->
        ConfirmSheet(stringResource(R.string.line_comment_delete_title), c.text, stringResource(R.string.line_comments_section_v2_borrar), { vm.delete(c.id) }) { deleting = null }
    }
    reporting?.let { c ->
        ReportDialog(
            title = stringResource(R.string.line_comments_section_v2_denunciar_comentario), authorLabel = c.author,
            onReport = { reason, alsoBlock, details -> moderation.report("COMMENT", c.id, reason, details = details, alsoBlockUid = if (alsoBlock) c.uid else null) },
            onDismiss = { reporting = null }
        )
    }
}

@Composable
private fun CommentRow(c: LineComment, mine: Boolean, vm: LineCommentsViewModel, modifier: Modifier, onDelete: () -> Unit, onReport: () -> Unit) {
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // El comentario solo sabe de quién es: la foto llega con su aureola.
        PersonAvatar(rememberUserBadge(c.uid)?.photoUrl, c.author, c.uid, 34.dp)
        Column(Modifier.weight(1f)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(c.author) }
                    withStyle(SpanStyle(color = soft, fontSize = 12.sp)) { append("  " + c.createdAt?.let { relativeTime(it) }.orEmpty()) }
                },
                color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontSize = 14.5.sp)
            )
            Text(c.text, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontSize = 14.5.sp, lineHeight = 20.sp))
            Row(Modifier.offset(x = (-8).dp), verticalAlignment = Alignment.CenterVertically) {
                Like(c.upvotesCount, c.myVote == 1) { vm.vote(c.id, 1) }
            }
        }
        IconButton(onClick = { if (mine) onDelete() else onReport() }) {
            Icon(
                if (mine) CumbreIcons.Trash else CumbreIcons.Flag, stringResource(if (mine) R.string.line_comments_section_v2_borrar else R.string.line_comments_section_v2_denunciar),
                Modifier.size(18.dp), tint = soft.copy(alpha = 0.7f)
            )
        }
    }
}

/** El mismo corazón que en los comentarios del feed. */
@Composable
private fun Like(count: Int, mine: Boolean, onClick: () -> Unit) {
    val tint = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 36.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(if (mine) Icons.Filled.Favorite else CumbreIcons.Heart, stringResource(R.string.feed_comment_like), Modifier.size(16.dp), tint = tint)
        if (count > 0) Text("$count", color = tint, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp))
    }
}

@Composable
private fun CommentField(blockId: String, lineId: String, vm: LineCommentsViewModel) {
    val context = LocalContext.current
    val failed = stringResource(R.string.fl_comment_failed)
    var draft by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val ready = draft.isNotBlank() && !sending
    SheetField(draft, { draft = it }, stringResource(R.string.fl_write_comment), maxLines = 4) {
        IconButton(enabled = ready, onClick = {
            sending = true
            vm.add(blockId, lineId, draft.trim()) { ok ->
                sending = false
                if (ok) draft = "" else android.widget.Toast.makeText(context, failed, android.widget.Toast.LENGTH_LONG).show()
            }
        }) { Icon(CumbreIcons.Send, stringResource(R.string.line_comments_section_v2_enviar), Modifier.size(21.dp), tint = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
