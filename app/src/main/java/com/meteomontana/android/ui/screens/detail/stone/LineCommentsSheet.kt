package com.meteomontana.android.ui.screens.detail.stone

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.meteomontana.android.ui.components.ReportDialog
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.floatingCardColor
import com.meteomontana.android.ui.components.relativeTime
import com.meteomontana.android.ui.theme.Sans

/** Los comentarios de una línea, los más votados primero, y el campo para escribir siempre a la vista. */
@Composable
internal fun LineCommentsSheet(line: BlockLine, blockId: String, comments: List<LineComment>, myUid: String?, vm: LineCommentsViewModel, moderation: ModerationViewModel, onDismiss: () -> Unit) {
    var reporting by remember { mutableStateOf<LineComment?>(null) }
    FloatingSheet(line.name.ifBlank { stringResource(R.string.fl_unnamed) }, onDismiss, footer = { CommentField(blockId, line.id, vm) }) {
        if (comments.isEmpty()) SheetNote(stringResource(R.string.fl_no_comments), Modifier.padding(vertical = 12.dp))
        comments.forEach { c -> CommentRow(c, mine = c.uid == myUid, vm) { reporting = c } }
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
private fun CommentRow(c: LineComment, mine: Boolean, vm: LineCommentsViewModel, onReport: () -> Unit) {
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PersonAvatar(null, c.author, c.uid, 34.dp)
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
                Vote("▲", stringResource(R.string.fl_useful), c.upvotesCount, c.myVote == 1) { vm.vote(c.id, 1) }
                Vote("▼", stringResource(R.string.fl_not_useful), c.downvotesCount, c.myVote == -1) { vm.vote(c.id, -1) }
            }
        }
        IconButton(onClick = { if (mine) vm.delete(c.id) else onReport() }) {
            Icon(
                if (mine) Icons.Outlined.DeleteOutline else Icons.Outlined.Flag, stringResource(if (mine) R.string.line_comments_section_v2_borrar else R.string.line_comments_section_v2_denunciar),
                Modifier.size(18.dp), tint = soft.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun Vote(arrow: String, label: String, count: Int, mine: Boolean, onClick: () -> Unit) = Text(
    "$arrow $count",
    Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
    color = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    style = TextStyle(fontFamily = Sans, fontWeight = if (mine) FontWeight.Bold else FontWeight.Medium, fontSize = 12.5.sp)
)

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
        }) { Icon(Icons.AutoMirrored.Outlined.Send, stringResource(R.string.line_comments_section_v2_enviar), Modifier.size(21.dp), tint = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Campo de texto en píldora, como todos los de las hojas. */
@Composable
internal fun SheetField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, maxLines: Int = 1, onCard: Boolean = false,
    leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val style = TextStyle(fontFamily = Sans, fontSize = 15.sp, color = ink)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (onCard) floatingCardColor() else MaterialTheme.colorScheme.surface)
            .defaultMinSize(minHeight = 46.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        leading?.invoke()
        BasicTextField(
            value, onChange, Modifier.weight(1f).padding(vertical = 10.dp), textStyle = style, singleLine = maxLines == 1, maxLines = maxLines, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
        ) { field ->
            Box { if (value.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = style.copy(color = Color.Unspecified)); field() }
        }
        trailing?.invoke()
    }
}
