package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.chat.ChatPerson
import com.meteomontana.android.domain.chat.ChatRunPos
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.domain.chat.ChatLinks
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.personColor
import com.meteomontana.android.ui.components.floating.floatingCardColor
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.terraFillColor
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Dónde cae un mensaje: de quién es y si abre o cierra su racha. */
internal data class BubbleSpot(val mine: Boolean, val run: ChatRunPos, val group: Boolean)

private val AVATAR = 30.dp
private const val MAX_WIDTH = 0.76f
private const val TIME_SLOT = "time"
private val URL = Regex("""https?://\S+""")

/**
 * Un mensaje. En los grupos, el nombre va en el primero de la racha y la foto en el último. [card] es lo que se haya
 * mandado (un bloque, una escuela…). Tocarlo abre su menú; deslizarlo a la derecha lo responde.
 */
@Composable
internal fun ChatBubble(
    msg: ChatService.ChatMessage,
    spot: BubbleSpot,
    person: ChatPerson?,
    quoteName: String,
    onTap: () -> Unit,
    onReply: () -> Unit,
    onOpenProfile: () -> Unit,
    card: (@Composable () -> Unit)?
) {
    val text = remember(msg.text) { ChatLinks.parse(msg.text).text }
    SwipeToReply(msg.id, onReply) {
        Row(
            Modifier.fillMaxWidth().padding(top = if (spot.run.first) 7.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp, if (spot.mine) Alignment.End else Alignment.Start), verticalAlignment = Alignment.Bottom
        ) {
            if (spot.group && !spot.mine) Box(Modifier.size(AVATAR)) {
                // Sin recortar: la aureola va por fuera de la foto.
                if (spot.run.last) Box(Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = onOpenProfile)) {
                    PersonAvatar(person?.photoUrl, person?.name, msg.fromUid, AVATAR)
                }
            }
            val shape = bubbleShape(spot)
            val ink = if (spot.mine) Color.White else MaterialTheme.colorScheme.onBackground
            Column(
                Modifier.widthIn(max = (LocalConfiguration.current.screenWidthDp * MAX_WIDTH).dp).width(IntrinsicSize.Max).shadow(1.dp, shape, clip = false)
                    .clip(shape).background(if (spot.mine) terraFillColor() else floatingCardColor()).clickable(onClick = onTap)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                if (spot.group && !spot.mine && spot.run.first && person != null) Text(
                    person.name, color = personColor(msg.fromUid), fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 12.5.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (msg.replyToId != null && msg.replyText != null) Quote(quoteName, ChatLinks.preview(msg.replyText.orEmpty()), ink)
                card?.invoke()
                BubbleText(text, msg.createdAtMillis, ink)
            }
        }
    }
}

/** El texto con su hora abajo a la derecha: se le guarda el sitio al final de la última línea. */
@Composable
private fun BubbleText(text: String, millis: Long?, ink: Color) {
    val time = millis?.let { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it)) }.orEmpty()
    Box(Modifier.fillMaxWidth()) {
        if (text.isEmpty()) Spacer(Modifier.height(18.dp))
        else Text(
            remember(text, time) { linked(text, time.isNotEmpty()) }, color = ink,
            style = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 20.sp),
            inlineContent = mapOf(TIME_SLOT to InlineTextContent(Placeholder(42.sp, 12.sp, PlaceholderVerticalAlign.TextBottom)) { })
        )
        Text(time, Modifier.align(Alignment.BottomEnd), color = ink.copy(alpha = 0.65f), fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 13.sp, maxLines = 1)
    }
}

private fun linked(text: String, withTime: Boolean): AnnotatedString = buildAnnotatedString {
    val style = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))
    var from = 0
    URL.findAll(text).forEach { m ->
        append(text.substring(from, m.range.first))
        withLink(LinkAnnotation.Url(m.value, style)) { append(m.value) }
        from = m.range.last + 1
    }
    append(text.substring(from))
    if (withTime) appendInlineContent(TIME_SLOT, " ")
}

@Composable
private fun Quote(name: String, text: String, ink: Color) = Row(
    Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 5.dp).height(IntrinsicSize.Min).clip(RoundedCornerShape(8.dp)).background(ink.copy(alpha = 0.09f))
) {
    Box(Modifier.width(3.dp).fillMaxHeight().background(ink))
    Column(Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) {
        if (name.isNotBlank()) Text(name, color = ink, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(text, color = ink, fontFamily = Sans, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

private fun bubbleShape(spot: BubbleSpot): RoundedCornerShape {
    val tail = if (spot.run.last) 5.dp else 18.dp
    return if (spot.mine) RoundedCornerShape(18.dp, 18.dp, tail, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, tail)
}

@Composable
private fun SwipeToReply(id: String, onReply: () -> Unit, content: @Composable () -> Unit) {
    val offset = remember(id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.fillMaxWidth().pointerInput(id) {
            val threshold = 56.dp.toPx()
            detectHorizontalDragGestures(
                onDragEnd = { if (offset.value >= threshold) onReply(); scope.launch { offset.animateTo(0f) } },
                onDragCancel = { scope.launch { offset.animateTo(0f) } }
            ) { _, drag -> scope.launch { offset.snapTo((offset.value + drag).coerceIn(0f, threshold * 1.4f)) } }
        }
    ) {
        if (offset.value > 0f) Icon(
            CumbreIcons.Reply, contentDescription = stringResource(R.string.chat_reply), tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp).size(22.dp).alpha((offset.value / 150f).coerceIn(0f, 1f))
        )
        Box(Modifier.fillMaxWidth().offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}
