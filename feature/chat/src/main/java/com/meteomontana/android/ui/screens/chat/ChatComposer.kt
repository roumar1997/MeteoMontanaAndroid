package com.meteomontana.android.ui.screens.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.components.floating.floatingCardColor
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.terraFillColor

/** A quién se responde y qué dijo. */
data class ReplyDraft(val name: String, val text: String)

/** Donde se escribe: «+» para mandar algo de la app, el texto y enviar. Encima, a quién se responde. */
@Composable
fun ChatComposer(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onAdd: () -> Unit,
    reply: ReplyDraft?,
    onCancelReply: () -> Unit
) = Column(Modifier.fillMaxWidth()) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
        if (reply != null) ReplyBar(reply, onCancelReply)
        Row(
            Modifier.fillMaxWidth().shadow(2.dp, RoundedCornerShape(26.dp), clip = false).clip(RoundedCornerShape(26.dp)).background(floatingCardColor()).padding(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            RoundIcon(CumbreIcons.Plus, stringResource(R.string.chat_add), MaterialTheme.colorScheme.onSurfaceVariant, Color.Transparent, onClick = onAdd)
            val style = TextStyle(fontFamily = Sans, fontSize = 16.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onBackground)
            BasicTextField(
                text, onTextChange, Modifier.weight(1f).padding(vertical = 11.dp), textStyle = style, maxLines = 5,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                decorationBox = { field ->
                    Box {
                        if (text.isEmpty()) Text(
                            stringResource(R.string.chat_write), style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        field()
                    }
                }
            )
            val ready = text.isNotBlank()
            RoundIcon(CumbreIcons.Send, stringResource(R.string.common_send), Color.White, terraFillColor().copy(alpha = if (ready) 1f else 0.45f), ready, onSend)
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String, tint: Color, background: Color, enabled: Boolean = true, onClick: () -> Unit) = Box(
    Modifier.size(43.dp).clip(CircleShape).background(background).clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
    contentAlignment = Alignment.Center
) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(23.dp)) }

@Composable
private fun ReplyBar(reply: ReplyDraft, onCancel: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(bottom = 7.dp).height(IntrinsicSize.Min).clip(RoundedCornerShape(12.dp)).background(floatingCardColor()),
    verticalAlignment = Alignment.CenterVertically
) {
    Box(Modifier.width(3.dp).fillMaxHeight().background(terraFillColor()))
    Column(Modifier.weight(1f).padding(start = 9.dp, top = 5.dp, bottom = 5.dp)) {
        Text(
            stringResource(R.string.chat_replying_to, reply.name), color = MaterialTheme.colorScheme.primary, fontFamily = Sans, fontWeight = FontWeight.Bold,
            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text(reply.text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    RoundIcon(CumbreIcons.Close, stringResource(R.string.chat_screen_v2_cancelar_respuesta), MaterialTheme.colorScheme.onSurfaceVariant, Color.Transparent, onClick = onCancel)
}

/** En lugar de la caja de escribir cuando no se puede. */
@Composable
internal fun ChatClosedBar(text: String) = Column {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Text(
        text, Modifier.fillMaxWidth().padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, fontFamily = Sans, fontSize = 13.5.sp
    )
}
