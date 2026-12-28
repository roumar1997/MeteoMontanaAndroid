package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.chat.ChatMessages
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.domain.chat.ChatLink
import com.meteomontana.android.domain.chat.ChatLinks
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.theme.Sans

/**
 * Los mensajes, el más nuevo abajo. Al llegar uno tuyo se baja siempre; al llegar uno ajeno, solo si ya estabas abajo: si no,
 * te sacaría de donde estás leyendo.
 */
@Composable
fun ChatThread(
    ui: ConversationUi,
    actions: ConversationActions,
    onTap: (ChatService.ChatMessage) -> Unit,
    card: @Composable (link: ChatLink, caption: String?, mine: Boolean) -> Unit
) {
    val list = rememberLazyListState()
    val messages = ui.messages
    val last = messages.lastOrNull()
    LaunchedEffect(last?.id) {
        if (last == null || (last.fromUid != ui.myUid && list.firstVisibleItemIndex > 1)) return@LaunchedEffect
        // Desde muy arriba se salta: animar cientos de mensajes atasca.
        if (list.firstVisibleItemIndex > 10) list.scrollToItem(0) else list.animateScrollToItem(0)
    }
    val days = remember(messages) { chatDayStarts(messages) }
    val runs = remember(messages) { ChatMessages.runs(messages.map { it.fromUid }, messages.indices.filter { messages[it].id in days }.toSet()).reversed() }
    LazyColumn(
        Modifier.fillMaxSize(), list, reverseLayout = true, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom)
    ) {
        itemsIndexed(messages.asReversed(), key = { _, m -> m.id }) { i, msg ->
            val mine = msg.fromUid == ui.myUid
            Column {
                days[msg.id]?.let { ChatDayDivider(it) }
                val link = remember(msg.text) { ChatLinks.parse(msg.text).link }
                ChatBubble(
                    msg, BubbleSpot(mine, runs[i], ui.group), ui.people[msg.fromUid], nameOf(msg.replyFromUid, ui),
                    onTap = { onTap(msg) }, onReply = { if (ui.canWrite) actions.onReply(msg) }, onOpenProfile = { actions.onOpenProfile(msg.fromUid) },
                    card = link?.let { { card(it, ChatLinks.caption(msg.text), mine) } }
                )
            }
        }
        if (ui.canLoadMore) item(key = "older") { OlderMessages(actions.onLoadOlder) }
    }
}

@Composable
private fun OlderMessages(onClick: () -> Unit) = Box(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(12.dp), contentAlignment = Alignment.Center) {
    Text(stringResource(R.string.chat_load_older), color = MaterialTheme.colorScheme.primary, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
}
